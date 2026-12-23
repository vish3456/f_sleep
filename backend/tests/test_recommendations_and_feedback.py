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
from app.services.ai.factory import get_ai_provider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.content.curated_seed import (
    CURATED_CATALOG_VERSION,
    build_curated_items,
    build_curated_sources,
)
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint4-rec-secret-key-at-least-32-chars"


def _setup(monkeypatch):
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
        json={"email": "rec@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}
    client.post(
        "/api/v1/profile/interests",
        headers=headers,
        json={"interests": ["space_and_astronomy"]},
    )
    return client, headers, fake_db


def test_recommendation_and_feedback_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.post("/api/v1/recommendations", json={}).status_code == 401
    assert client.get("/api/v1/recommendations/next").status_code == 401
    assert client.post("/api/v1/feedback", json={"feedback_type": "like"}).status_code == 401
    assert client.get("/api/v1/feedback").status_code == 401


def test_curated_seed_preserves_verification_and_attribution():
    sources = build_curated_sources()
    items = build_curated_items()
    source_ids = {s["_id"] for s in sources}
    assert len(sources) >= 3
    assert all(s["is_verified_reusable"] is True for s in sources)
    assert len(items) >= 16
    en_items = [i for i in items if i["language_code"] == "en"]
    hi_items = [i for i in items if i["language_code"] == "hi"]
    assert len(en_items) >= 8
    assert len(hi_items) >= 8
    for item in items:
        assert item["source_type"] == "external_curated"
        assert item["source_id"] in source_ids
        assert item["source_url"] and item["source_url"].startswith("https://")
        assert item["attribution"]
        assert item["generation_metadata"]["catalog_version"] == CURATED_CATALOG_VERSION
        chunks = [c for c in item["content_text"].split("\n\n") if c.strip()]
        assert len(chunks) >= 6
        assert len(item["content_text"].split()) >= 300
    for item in hi_items:
        assert any("\u0900" <= ch <= "\u097f" for ch in item["title"])


def test_curated_catalog_upgrades_legacy_short_item_in_place():
    import asyncio

    fake_db = InMemoryMongoDatabase()
    repo = ContentRepository(fake_db)
    template = build_curated_items()[0]
    legacy_doc = {
        **template,
        "content_text": "Too short legacy text.",
        "duration_seconds": 120,
        "generation_metadata": {"public_domain": True},
    }
    asyncio.run(fake_db["content_items"].insert_one(legacy_doc))

    summary = asyncio.run(repo.ensure_curated_catalog_seeded())
    assert summary["items_updated"] == 1
    upgraded = asyncio.run(fake_db["content_items"].find_one({"_id": template["_id"]}))
    assert upgraded is not None
    assert upgraded["duration_seconds"] >= 360
    assert upgraded["generation_metadata"]["catalog_version"] == CURATED_CATALOG_VERSION
    assert len(upgraded["content_text"].split()) >= 300


def test_hindi_user_receives_hindi_curated_and_hybrid_recommendations(monkeypatch):
    client, headers, _ = _setup(monkeypatch)
    try:
        prof = client.patch(
            "/api/v1/profile",
            headers=headers,
            json={"language_code": "hi", "narration_style": "whispered"},
        )
        assert prof.status_code == 200
        assert prof.json()["language_code"] == "hi"

        curated_res = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "curated", "limit": 5},
        )
        assert curated_res.status_code == 200
        body = curated_res.json()
        assert body["total"] == 5
        assert all(item["content"]["language_code"] == "hi" for item in body["items"])
        assert all(item["content"]["source_type"] == "external_curated" for item in body["items"])
        assert any("\u0900" <= ch <= "\u097f" for ch in body["items"][0]["content"]["title"])

        hybrid_res = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "hybrid", "limit": 5},
        )
        assert hybrid_res.status_code == 200
        assert all(item["content"]["language_code"] == "hi" for item in hybrid_res.json()["items"])
    finally:
        app.dependency_overrides.clear()


def test_interest_ranking_modes_and_score_breakdown(monkeypatch):
    client, headers, _ = _setup(monkeypatch)
    try:
        # Curated mode ranks space_and_astronomy pick #1 for user interested in space
        curated_res = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "curated", "limit": 5},
        )
        assert curated_res.status_code == 200
        body = curated_res.json()
        assert body["total"] == 5
        assert all(item["content"]["source_type"] == "external_curated" for item in body["items"])
        top = body["items"][0]
        assert top["content"]["category"] == "space_and_astronomy"
        assert len(top["chunks"]) >= 3
        assert top["reason"]
        bd = top["breakdown"]
        expected = round(
            0.28 * bd["interest_similarity"]
            + 0.15 * bd["semantic_similarity"]
            + 0.17 * bd["duration_fit"]
            + 0.18 * bd["feedback_score"]
            + 0.12 * bd["novelty"]
            + 0.10 * bd["stage_and_style_fit"]
            - bd["avoided_penalty"],
            4,
        )
        assert abs(top["score"] - expected) < 0.001

        # Hybrid mode blends curated + AI generated content cleanly
        hybrid_res = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "hybrid", "limit": 5},
        )
        assert hybrid_res.status_code == 200
        assert hybrid_res.json()["total"] == 5

        # AI-only mode returns strictly ai_generated items
        ai_res = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "ai_generated", "limit": 1},
        )
        assert ai_res.status_code == 200
        assert ai_res.json()["items"][0]["content"]["source_type"] == "ai_generated"

        # /next respects exclude_content_ids
        excluded_id = top["content"]["content_id"]
        next_res = client.get(
            f"/api/v1/recommendations/next?content_mode=curated&exclude_content_ids={excluded_id}",
            headers=headers,
        )
        assert next_res.status_code == 200
        assert next_res.json()["content"]["content_id"] != excluded_id
        assert len(next_res.json()["chunks"]) >= 1
    finally:
        app.dependency_overrides.clear()


def test_feedback_evolves_interest_scores_and_reranks(monkeypatch):
    client, headers, _ = _setup(monkeypatch)
    try:
        queue = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "curated", "limit": 5},
        ).json()
        top_item = queue["items"][0]["content"]
        top_id = top_item["content_id"]

        # Rating without value fails 422
        bad = client.post(
            "/api/v1/feedback",
            headers=headers,
            json={"content_id": top_id, "feedback_type": "rating"},
        )
        assert bad.status_code == 422

        # Like boosts space_and_astronomy preference score (0.70 -> 0.78)
        like_res = client.post(
            "/api/v1/feedback",
            headers=headers,
            json={"content_id": top_id, "feedback_type": "like"},
        )
        assert like_res.status_code == 201
        assert like_res.json()["updated_interest_key"] == "space_and_astronomy"
        assert like_res.json()["updated_preference_score"] == 0.78

        # Dislike lowers score (0.78 -> 0.66) and drops item from top rank
        dislike_res = client.post(
            "/api/v1/feedback",
            headers=headers,
            json={"content_id": top_id, "feedback_type": "dislike"},
        )
        assert dislike_res.status_code == 201
        assert dislike_res.json()["updated_preference_score"] == 0.66

        updated_queue = client.post(
            "/api/v1/recommendations",
            headers=headers,
            json={"content_mode": "curated", "limit": 5},
        ).json()
        assert updated_queue["items"][0]["content"]["content_id"] != top_id

        history = client.get("/api/v1/feedback", headers=headers)
        assert history.status_code == 200
        assert history.json()["total"] == 2
    finally:
        app.dependency_overrides.clear()
