from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.feedback_repository import FeedbackRepository, get_feedback_repository
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.recommendation import BanditContext
from app.services.ai.factory import get_ai_provider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.intelligence.bedtime_reasoner import reason_bedtime_night
from app.services.recommendation.contextual_bandit import run_contextual_bandit
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-cognitive-logic-test-secret-key-32-chars"


def _setup_client(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    feedback_repo = FeedbackRepository(fake_db)
    intel_repo = IntelligenceRepository(fake_db)

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_feedback_repository] = lambda: feedback_repo
    app.dependency_overrides[get_intelligence_repository] = lambda: intel_repo
    app.dependency_overrides[get_ai_provider] = lambda: LocalCalmAIProvider()

    client = TestClient(app)
    reg = client.post(
        "/api/v1/auth/register",
        json={"email": "logic@sleepflow.app", "password": "calm-password-1", "display_name": "Turing"},
    )
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}
    client.post(
        "/api/v1/profile/interests",
        headers=headers,
        json={"interest_keys": ["space_and_astronomy", "nature_and_wildlife"]},
    )
    return client, headers


def test_contextual_bandit_posterior_updates_and_avoids_excluded():
    selected, mode, arms, explanation = run_contextual_bandit(
        interest_scores={"space_and_astronomy": 0.95, "mystery": 0.90},
        feedback_docs=[
            {"category": "space_and_astronomy", "feedback_type": "like"},
            {"category": "space_and_astronomy", "feedback_type": "like"},
            {"category": "mystery", "feedback_type": "dislike"},
        ],
        content_category_map={},
        avoided_topics={"mystery"},
        context=BanditContext.LATE_NIGHT,
        exploration_temperature=0.0,
        seed=42,
    )
    assert selected == "space_and_astronomy"
    assert mode == "exploit"
    assert "space" in explanation.lower()
    mystery_arm = next(a for a in arms if a.category == "mystery")
    assert mystery_arm.decision_mode == "avoided"
    assert mystery_arm.thompson_sample == 0.0
    assert mystery_arm.ucb_score == 0.0


def test_contextual_bandit_seeded_exploration_determinism():
    _, _, arms1, _ = run_contextual_bandit(
        interest_scores={"history": 0.5, "philosophy": 0.5},
        feedback_docs=[],
        content_category_map={},
        exploration_temperature=1.0,
        seed=12345,
    )
    _, _, arms2, _ = run_contextual_bandit(
        interest_scores={"history": 0.5, "philosophy": 0.5},
        feedback_docs=[],
        content_category_map={},
        exploration_temperature=1.0,
        seed=12345,
    )
    assert [a.thompson_sample for a in arms1] == [a.thompson_sample for a in arms2]


def test_bedtime_reasoner_resolves_avoided_and_arousal_conflicts():
    res = reason_bedtime_night(
        mood="exhausted",
        energy_level=1,
        available_minutes=15,
        hour_of_day=23,
        requested_topic="mystery thriller in old house",
        user_interests=["space_and_astronomy", "nature_and_wildlife"],
        avoided_topics={"mystery"},
        recent_skip_rate=0.60,
    )
    rule_ids = {r.rule_id for r in res.fired_rules}
    conflict_types = {c.conflict_type for c in res.resolved_conflicts}

    assert {"R1", "R4", "R5", "R6", "R7", "R8"}.issubset(rule_ids)
    assert "avoided_topic_collision" in conflict_types
    assert "arousal_mismatch" in conflict_types
    assert res.blueprint.narration_style == "whispered"
    assert res.blueprint.narration_speed <= 0.85
    assert res.blueprint.enable_night_dim is True
    assert res.blueprint.exploration_temperature >= 0.65
    assert "not medical" in res.disclaimer.lower()


def test_cognitive_logic_routes_require_auth_and_work_end_to_end(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.post("/api/v1/recommendations/bandit-pick", json={}).status_code == 401
    assert client.get("/api/v1/recommendations/bandit-state").status_code == 401
    assert client.post("/api/v1/intelligence/reason-night", json={}).status_code == 401

    client, headers = _setup_client(monkeypatch)
    try:
        b_res = client.post(
            "/api/v1/recommendations/bandit-pick",
            headers=headers,
            json={"context": "exhausted", "exploration_temperature": 0.4, "seed": 7},
        )
        assert b_res.status_code == 200
        b_body = b_res.json()
        assert len(b_body["arms"]) == 11
        assert b_body["decision_mode"] in {"exploit", "explore"}

        state_res = client.get("/api/v1/recommendations/bandit-state", headers=headers)
        assert state_res.status_code == 200
        assert len(state_res.json()["arms"]) == 11

        r_res = client.post(
            "/api/v1/intelligence/reason-night",
            headers=headers,
            json={
                "mood": "overthinking",
                "energy_level": 2,
                "available_minutes": 45,
                "hour_of_day": 23,
                "requested_topic": "quiet stars",
            },
        )
        assert r_res.status_code == 200
        r_body = r_res.json()
        assert r_body["blueprint"]["breathing_pattern"] == "4-7-8 Deep Rest"
        assert r_body["blueprint"]["enable_night_dim"] is True
        assert len(r_body["fired_rules"]) >= 3
        assert "not medical" in r_body["disclaimer"].lower()
    finally:
        app.dependency_overrides.clear()
