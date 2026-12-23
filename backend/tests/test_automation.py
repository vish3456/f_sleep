"""Tests for Universal Phase 6: Exhausted Mode & Automation Engine (Auto-YouTube)."""

from cryptography.fernet import Fernet
from fastapi.testclient import TestClient

from app.core.config import settings
from app.integrations.base_provider import NormalizedExternalItem
from app.integrations.registry import ProviderRegistry, get_provider_registry
from app.integrations.sleepflow_provider import SleepFlowNativeProvider
from app.integrations.youtube.provider import YouTubeProvider, parse_iso8601_duration
from app.main import app
from app.repositories.automation_repository import (
    AutomationRepository,
    get_automation_repository,
)
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.integration_repository import (
    IntegrationRepository,
    get_integration_repository,
)
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.saved_content_repository import (
    SavedContentRepository,
    get_saved_content_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-phase6-automation-secret-key-32-chars"


def _setup(monkeypatch, *, search_results=None, youtube_api_key=""):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    monkeypatch.setattr(settings, "token_encryption_key", Fernet.generate_key().decode("utf-8"))
    monkeypatch.setattr(settings, "youtube_api_key", youtube_api_key)

    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    automation_repo = AutomationRepository(fake_db)
    integration_repo = IntegrationRepository(fake_db)
    intelligence_repo = IntelligenceRepository(fake_db)
    saved_repo = SavedContentRepository(fake_db)

    async def fake_search_fetcher(query: str, access_token: str | None, limit: int, lang: str):
        return list(search_results or [])

    yt_provider = YouTubeProvider(
        search_fetcher=fake_search_fetcher if search_results is not None else None
    )
    registry = ProviderRegistry([SleepFlowNativeProvider(), yt_provider])

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_automation_repository] = lambda: automation_repo
    app.dependency_overrides[get_integration_repository] = lambda: integration_repo
    app.dependency_overrides[get_intelligence_repository] = lambda: intelligence_repo
    app.dependency_overrides[get_saved_content_repository] = lambda: saved_repo
    app.dependency_overrides[get_provider_registry] = lambda: registry
    return TestClient(app), fake_db


def _teardown():
    app.dependency_overrides.clear()


def _register_and_headers(client: TestClient, email: str) -> dict[str, str]:
    resp = client.post(
        "/api/v1/auth/register",
        json={"email": email, "password": "StrongPassword123!", "display_name": "Sleepy"},
    )
    assert resp.status_code == 201, resp.text
    return {"Authorization": f"Bearer {resp.json()['access_token']}"}


def test_parse_iso8601_duration():
    assert parse_iso8601_duration("PT1H2M15S") == 3735
    assert parse_iso8601_duration("PT28M") == 1680
    assert parse_iso8601_duration("PT45S") == 45
    assert parse_iso8601_duration("invalid") is None
    assert parse_iso8601_duration(None) is None


def test_automation_routes_require_auth(monkeypatch):
    client, _ = _setup(monkeypatch)
    try:
        assert client.get("/api/v1/automation/status").status_code == 401
        assert client.patch("/api/v1/automation/preferences", json={}).status_code == 401
        assert client.post("/api/v1/automation/plan", json={}).status_code == 401
        assert client.post("/api/v1/automation/execute", json={}).status_code == 401
        assert client.post("/api/v1/automation/stop").status_code == 401
        assert client.get("/api/v1/automation/events").status_code == 401
    finally:
        _teardown()


def test_exhausted_mode_live_youtube_ranking_shorts_filter_avoid_and_modes(monkeypatch):
    candidates = [
        NormalizedExternalItem(
            provider="youtube",
            provider_content_id="vid-short",
            title="Space fact in 45 seconds!",
            description="Quick astronomy short",
            duration_seconds=45,
            creator="FastClips",
            external_url="https://www.youtube.com/watch?v=vid-short",
        ),
        NormalizedExternalItem(
            provider="youtube",
            provider_content_id="vid-horror",
            title="Terrifying horror debate screaming nightmare",
            description="Avoided horror topic",
            duration_seconds=1800,
            creator="LoudChannel",
            external_url="https://www.youtube.com/watch?v=vid-horror",
        ),
        NormalizedExternalItem(
            provider="youtube",
            provider_content_id="vid-space-calm",
            title="Calm Astronomy Documentary: Drifting Past Saturn Rings",
            description="Gentle relaxing bedtime journey through deep space and stars",
            duration_seconds=2100,
            creator="Quiet Cosmos",
            external_url="https://www.youtube.com/watch?v=vid-space-calm",
        ),
        NormalizedExternalItem(
            provider="youtube",
            provider_content_id="vid-space-alt",
            title="Peaceful Moon History for Sleep",
            description="Slow soothing space history narration",
            duration_seconds=2400,
            creator="Night Sky",
            external_url="https://www.youtube.com/watch?v=vid-space-alt",
        ),
    ]
    client, _ = _setup(monkeypatch, search_results=candidates)
    try:
        headers = _register_and_headers(client, "exhausted@sleepflow.dev")
        # Seed user interest in space_and_astronomy & avoid horror
        client.post(
            "/api/v1/profile/interests",
            headers=headers,
            json={"interest_keys": ["space_and_astronomy"]},
        )
        client.patch(
            "/api/v1/intelligence/interests/horror",
            headers=headers,
            json={"is_avoided": True},
        )

        # Turn Exhausted Mode ON in Smart Hybrid mode
        patch = client.patch(
            "/api/v1/automation/preferences",
            headers=headers,
            json={"exhausted_mode_enabled": True, "automation_mode": "smart_hybrid"},
        )
        assert patch.status_code == 200
        assert patch.json()["exhausted_mode_enabled"] is True

        # Execute auto-pick -> picks calm astronomy documentary, filters Short, avoids horror
        exec1 = client.post("/api/v1/automation/execute", headers=headers, json={})
        assert exec1.status_code == 200, exec1.text
        data1 = exec1.json()
        assert data1["status"] == "handed_off"
        assert data1["should_auto_open_handoff"] is True
        assert data1["requires_confirmation"] is False
        assert data1["selected_pick"]["content_id"] == "vid-space-calm"
        assert data1["selected_pick"]["source_origin"] == "youtube_live_api"
        assert all(a["content_id"] != "vid-short" for a in data1["alternatives"])

        # Pick another excluding previous -> picks vid-space-alt
        exec2 = client.post(
            "/api/v1/automation/execute",
            headers=headers,
            json={"exclude_content_ids": ["vid-space-calm"]},
        )
        assert exec2.status_code == 200
        assert exec2.json()["selected_pick"]["content_id"] == "vid-space-alt"

        # Switch to Assisted mode -> waits for confirmation
        client.patch(
            "/api/v1/automation/preferences",
            headers=headers,
            json={"automation_mode": "assisted"},
        )
        exec3 = client.post("/api/v1/automation/execute", headers=headers, json={})
        assert exec3.status_code == 200
        assert exec3.json()["requires_confirmation"] is True
        assert exec3.json()["should_auto_open_handoff"] is False

        # Confirming handoff opens it
        exec4 = client.post(
            "/api/v1/automation/execute",
            headers=headers,
            json={"confirm_handoff": True},
        )
        assert exec4.status_code == 200
        assert exec4.json()["should_auto_open_handoff"] is True

        # Stop disables exhausted mode and records stopped event
        stop = client.post("/api/v1/automation/stop", headers=headers)
        assert stop.status_code == 200
        assert stop.json()["exhausted_mode_enabled"] is False
        events = client.get("/api/v1/automation/events", headers=headers).json()
        assert events["items"][0]["status"] == "stopped"
    finally:
        _teardown()


def test_zero_key_fallback_smart_search_and_saved_youtube(monkeypatch):
    client, _ = _setup(monkeypatch, search_results=None, youtube_api_key="")
    try:
        headers = _register_and_headers(client, "nokey@sleepflow.dev")
        # With empty saved library -> graceful smart YouTube search URL fallback
        exec1 = client.post("/api/v1/automation/execute", headers=headers, json={})
        assert exec1.status_code == 200
        d1 = exec1.json()
        assert d1["youtube_live_search_available"] is False
        assert d1["selected_pick"]["source_origin"] == "youtube_smart_search"
        assert "youtube.com/results?search_query=" in d1["handoff_url"]
        assert d1["setup_hint"] is not None

        # Once user saves a YouTube video -> prefers saved library over raw search URL
        save = client.post(
            "/api/v1/content/saved",
            headers=headers,
            json={
                "url": "https://www.youtube.com/watch?v=saved123",
                "title": "Deep Sleep Rain & History Documentary",
                "category": "history",
            },
        )
        assert save.status_code == 201, save.text
        assert save.json()["provider"] == "youtube"
        exec2 = client.post("/api/v1/automation/execute", headers=headers, json={})
        assert exec2.status_code == 200
        assert exec2.json()["selected_pick"]["source_origin"] == "saved_youtube_library"
        assert exec2.json()["handoff_url"] == "https://www.youtube.com/watch?v=saved123"
    finally:
        _teardown()


def test_automation_isolation_and_profile_delete_cascade(monkeypatch):
    client, fake_db = _setup(monkeypatch, search_results=None, youtube_api_key="")
    try:
        alice = _register_and_headers(client, "alice.auto@sleepflow.dev")
        bob = _register_and_headers(client, "bob.auto@sleepflow.dev")

        client.post("/api/v1/automation/execute", headers=alice, json={})
        assert client.get("/api/v1/automation/events", headers=alice).json()["total"] == 1
        assert client.get("/api/v1/automation/events", headers=bob).json()["total"] == 0

        client.delete("/api/v1/profile", headers=alice)
        assert len(fake_db["automation_preferences"]._docs) == 0
        assert len(fake_db["automation_events"]._docs) == 0
    finally:
        _teardown()
