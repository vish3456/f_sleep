from fastapi.testclient import TestClient

from app.core.config import settings
from app.database.schema import EMBEDDING_DIMENSIONS
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.feedback_repository import FeedbackRepository, get_feedback_repository
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.services.ai.factory import get_ai_provider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.intelligence.embeddings import (
    DeterministicHashEmbeddingProvider,
    cosine_similarity,
)
from app.services.recommendation.evaluator import (
    catalog_coverage,
    category_diversity,
    evaluate_temporal_split,
    ndcg_at_k,
    novelty_rate,
    precision_at_k,
    recall_at_k,
)
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-phase4-intel-secret-key-at-least-32-chars"


def _setup(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    feedback_repo = FeedbackRepository(fake_db)
    intel_repo = IntelligenceRepository(fake_db)
    provider = LocalCalmAIProvider()

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_feedback_repository] = lambda: feedback_repo
    app.dependency_overrides[get_intelligence_repository] = lambda: intel_repo
    app.dependency_overrides[get_ai_provider] = lambda: provider

    client = TestClient(app)
    reg = client.post(
        "/api/v1/auth/register",
        json={"email": "intel@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}
    client.post(
        "/api/v1/profile/interests",
        headers=headers,
        json={"interests": ["space_and_astronomy", "history"]},
    )
    return client, headers, fake_db


def test_intelligence_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.post("/api/v1/intelligence/analyze", json={"title": "Stars"}).status_code == 401
    assert client.get("/api/v1/intelligence/interests").status_code == 401
    assert client.patch("/api/v1/intelligence/interests/space", json={"is_avoided": True}).status_code == 401
    assert client.post("/api/v1/intelligence/feedback", json={"topic": "space", "signal_type": "explicit_like"}).status_code == 401
    assert client.delete("/api/v1/intelligence/interests").status_code == 401


def test_bilingual_768_dim_embeddings_capture_semantic_similarity():
    provider = DeterministicHashEmbeddingProvider()
    vec_space_en = provider.embed_sync("deep space astronomy stars voyager")
    vec_space_hi = provider.embed_sync("अंतरिक्ष और तारे शांत नेपच्यून")
    vec_history = provider.embed_sync("ancient harbor mapmakers civilization")

    assert len(vec_space_en) == EMBEDDING_DIMENSIONS
    assert len(vec_space_hi) == EMBEDDING_DIMENSIONS
    sim_space = cosine_similarity(vec_space_en, vec_space_hi)
    sim_cross = cosine_similarity(vec_space_en, vec_history)
    assert sim_space > sim_cross


def test_intelligence_lifecycle_embeddings_avoid_penalty_and_reset(monkeypatch):
    client, headers, fake_db = _setup(monkeypatch)
    try:
        # Analyze returns classification + 768-dim embedding info
        analyzed = client.post(
            "/api/v1/intelligence/analyze",
            headers=headers,
            json={"title": "Calm voyage through galaxies", "description": "Astronomy before sleep"},
        )
        assert analyzed.status_code == 200
        assert analyzed.json()["category"] == "space_and_astronomy"
        assert analyzed.json()["embedding_dimensions"] == EMBEDDING_DIMENSIONS

        # Auto-hydrates onboarding interests into user_interest_profiles
        profile = client.get("/api/v1/intelligence/interests", headers=headers)
        assert profile.status_code == 200
        assert profile.json()["total_topics"] == 2
        assert {t["topic"] for t in profile.json()["long_term"]} == {"space_and_astronomy", "history"}

        # Positive signals evolve a new topic from emerging -> long_term after 3 signals
        for _ in range(2):
            fb = client.post(
                "/api/v1/intelligence/feedback",
                headers=headers,
                json={"topic": "forest rain", "category": "nature_and_wildlife", "signal_type": "shared_content", "signal_strength": 0.6},
            )
            assert fb.status_code == 201
            assert fb.json()["horizon"] == "emerging"
        third = client.post(
            "/api/v1/intelligence/feedback",
            headers=headers,
            json={"topic": "forest rain", "category": "nature_and_wildlife", "signal_type": "explicit_like", "signal_strength": 0.8},
        )
        assert third.status_code == 201
        assert third.json()["horizon"] == "long_term"

        # Recommendations populate 768-dim content_embeddings and GET /recommendations works
        rec_before = client.get("/api/v1/recommendations?content_mode=curated&limit=5", headers=headers)
        assert rec_before.status_code == 200
        assert rec_before.json()["items"][0]["content"]["category"] == "space_and_astronomy"
        assert len(fake_db["content_embeddings"]._docs) >= 5
        assert len(fake_db["content_embeddings"]._docs[0]["embedding"]) == EMBEDDING_DIMENSIONS

        # Mark space_and_astronomy avoided -> recommendations demote it from top rank
        avoid_res = client.patch(
            "/api/v1/intelligence/interests/space_and_astronomy",
            headers=headers,
            json={"is_avoided": True},
        )
        assert avoid_res.status_code == 200
        assert avoid_res.json()["is_avoided"] is True

        rec_after = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "curated", "limit": 5},
        )
        assert rec_after.status_code == 200
        assert rec_after.json()["items"][0]["content"]["category"] != "space_and_astronomy"

        # Reset wipes inferred profiles and signals
        reset_res = client.delete("/api/v1/intelligence/interests", headers=headers)
        assert reset_res.status_code == 200
        assert reset_res.json()["removed_profiles"] >= 3
        assert reset_res.json()["removed_signals"] == 3
    finally:
        app.dependency_overrides.clear()


def test_offline_recommendation_evaluator_metrics():
    recs = ["a", "b", "c", "d"]
    relevant = {"b", "d", "z"}
    assert precision_at_k(recs, relevant, 2) == 0.5
    assert recall_at_k(recs, relevant, 4) == round(2 / 3, 4)
    assert 0.0 < ndcg_at_k(recs, relevant, 4) <= 1.0
    assert catalog_coverage([recs], {"a", "b", "c", "d", "e"}) == 0.8
    assert category_diversity(["space", "history", "space", "nature"]) == 0.75
    assert novelty_rate(recs, {"a"}) == 0.75

    report = evaluate_temporal_split(
        [
            {"content_id": "a", "event_type": "completed", "timestamp": "2026-12-01T22:00:00Z"},
            {"content_id": "x", "event_type": "skip", "timestamp": "2026-12-02T22:00:00Z"},
            {"content_id": "b", "event_type": "like", "timestamp": "2026-12-03T22:00:00Z"},
            {"content_id": "d", "event_type": "completed", "timestamp": "2026-12-04T22:00:00Z"},
        ],
        recommended_ids=recs,
        recommended_categories=["space", "history", "nature", "mythology"],
        catalog_ids={"a", "b", "c", "d", "x"},
        k=4,
    )
    assert report.train_events >= 1 and report.test_events >= 1
    assert report.ndcg_at_k > 0.0
    assert report.diversity == 1.0
