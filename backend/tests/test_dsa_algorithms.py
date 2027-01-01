from uuid import uuid4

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
from app.schemas.content import ContentItemResponse
from app.schemas.recommendation import CalmSlope, RecommendedItemResponse, ScoreBreakdown
from app.services.ai.factory import get_ai_provider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.intelligence.interest_graph import (
    DisjointSetUnion,
    _build_base_graph,
    compute_personalized_pagerank,
    dijkstra_semantic_bridge,
)
from app.services.recommendation.sleep_arc_optimizer import optimize_sleep_arc
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-dsa-algorithms-test-secret-key-32-chars"


def _make_item(title: str, category: str, duration_seconds: int, intensity: str, score: float) -> RecommendedItemResponse:
    return RecommendedItemResponse(
        content=ContentItemResponse(
            content_id=uuid4(),
            title=title,
            description=f"{title} calm bedtime story",
            category=category,
            content_type="story",
            source_type="ai_generated",
            duration_seconds=duration_seconds,
            language_code="en",
            narration_style="calm",
            intensity_level=intensity,
            safety_status="approved",
            created_at="2027-01-01T00:00:00Z",
        ),
        chunks=[],
        score=score,
        breakdown=ScoreBreakdown(
            interest_similarity=score,
            duration_fit=0.8,
            feedback_score=0.6,
            novelty=1.0,
            stage_and_style_fit=0.8,
            total_score=score,
        ),
        reason="Test candidate",
    )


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
        json={"email": "dsa@sleepflow.app", "password": "calm-password-1", "display_name": "Ada"},
    )
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}
    client.post(
        "/api/v1/profile/interests",
        headers=headers,
        json={"interest_keys": ["space_and_astronomy", "nature_and_wildlife"]},
    )
    return client, headers


def test_disjoint_set_union_clusters():
    dsu = DisjointSetUnion(["a", "b", "c", "d"])
    dsu.union("a", "b")
    dsu.union("b", "c")
    assert dsu.find("a") == dsu.find("c")
    assert dsu.find("a") != dsu.find("d")


def test_personalized_pagerank_converges_and_clamps_avoided():
    _, adj = _build_base_graph()
    scores, iters, delta = compute_personalized_pagerank(
        adj,
        seed_weights={"space_and_astronomy": 1.0},
        avoided_nodes={"mystery"},
        alpha=0.85,
        max_iter=60,
        tol=1e-6,
    )
    assert iters > 0
    assert delta < 1e-4
    assert scores["mystery"] == 0.0
    assert scores["space_and_astronomy"] > scores["nature_and_wildlife"]
    # Direct neighbor should outrank distant unrelated node
    assert scores["physics_wonder"] > scores["stoic_calm"]


def test_dijkstra_semantic_bridge_skips_avoided_intermediate():
    _, adj = _build_base_graph()
    direct_path, _, coherence = dijkstra_semantic_bridge(adj, "space_and_astronomy", "history")
    assert direct_path[0] == "space_and_astronomy"
    assert direct_path[-1] == "history"
    assert "ancient_observatories" in direct_path
    assert 0.0 < coherence <= 1.0

    rerouted, _, _ = dijkstra_semantic_bridge(
        adj,
        "space_and_astronomy",
        "history",
        avoided_nodes={"ancient_observatories"},
    )
    assert rerouted[0] == "space_and_astronomy"
    assert rerouted[-1] == "history"
    assert "ancient_observatories" not in rerouted


def test_knapsack_dp_sleep_arc_packs_optimally_and_descends_calmly():
    candidates = [
        _make_item("Deep Sleep Forest Rain", "nature_and_wildlife", 12 * 60, "very_low", 0.90),
        _make_item("Quiet Lantern Mystery", "mystery", 14 * 60, "low", 0.88),
        _make_item("Cosmic Wonder Prelude", "space_and_astronomy", 15 * 60, "moderate", 0.86),
        _make_item("Long Unfitting Lecture", "educational_podcasts", 38 * 60, "moderate", 0.92),
        _make_item("Soft Ocean Drift", "nature_and_wildlife", 4 * 60, "very_low", 0.84),
    ]
    arc = optimize_sleep_arc(
        candidates,
        target_duration_minutes=45,
        calmness_slope=CalmSlope.BALANCED,
    )
    assert len(arc.slots) >= 3
    assert arc.telemetry.dp_states_evaluated > 0
    assert arc.telemetry.utilization_ratio >= 0.85
    # Monotonic calm-descent: item energy must be non-increasing
    energies = [slot.item_energy for slot in arc.slots]
    assert energies == sorted(energies, reverse=True)
    # Timeline windows must be strictly contiguous
    for prev, curr in zip(arc.slots, arc.slots[1:]):
        assert prev.end_minute == curr.start_minute


def test_dsa_routes_require_auth_and_return_telemetry(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.get("/api/v1/intelligence/constellation").status_code == 401
    assert client.post("/api/v1/recommendations/sleep-arc", json={"target_duration_minutes": 45}).status_code == 401

    client, headers = _setup_client(monkeypatch)
    try:
        const_res = client.get(
            "/api/v1/intelligence/constellation",
            headers=headers,
            params={"source_topic": "space_and_astronomy", "target_topic": "rainy_forest"},
        )
        assert const_res.status_code == 200
        body = const_res.json()
        assert len(body["nodes"]) >= 18
        assert len(body["edges"]) >= 20
        assert body["highlighted_path"][0] == "space_and_astronomy"
        assert body["highlighted_path"][-1] == "rainy_forest"
        assert body["telemetry"]["ppr_iterations"] > 0
        assert body["telemetry"]["cluster_count"] >= 1

        arc_res = client.post(
            "/api/v1/recommendations/sleep-arc",
            headers=headers,
            json={"target_duration_minutes": 45, "calmness_slope": "deep_drop"},
        )
        assert arc_res.status_code == 200
        arc_body = arc_res.json()
        assert len(arc_body["slots"]) >= 1
        assert arc_body["telemetry"]["dp_states_evaluated"] > 0
        assert arc_body["telemetry"]["complexity"] == "O(N * W)"
    finally:
        app.dependency_overrides.clear()
