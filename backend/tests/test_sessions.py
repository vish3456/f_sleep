from uuid import uuid4

from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.session_repository import SessionRepository, get_session_repository
from app.repositories.user_repository import UserRepository, get_user_repository
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint6-sessions-secret-key-at-least-32-chars"


def _setup(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    session_repo = SessionRepository(fake_db)

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_session_repository] = lambda: session_repo

    client = TestClient(app)
    reg1 = client.post(
        "/api/v1/auth/register",
        json={"email": "sleep1@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    reg2 = client.post(
        "/api/v1/auth/register",
        json={"email": "sleep2@sleepflow.app", "password": "calm-password-2", "display_name": "Maya"},
    )
    headers1 = {"Authorization": f"Bearer {reg1.json()['access_token']}"}
    headers2 = {"Authorization": f"Bearer {reg2.json()['access_token']}"}
    return client, headers1, headers2, fake_db


def test_session_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    sid = str(uuid4())
    assert client.post("/api/v1/sessions", json={}).status_code == 401
    assert client.get("/api/v1/sessions").status_code == 401
    assert client.get("/api/v1/sessions/insights").status_code == 401
    assert client.get(f"/api/v1/sessions/{sid}").status_code == 401
    assert client.patch(f"/api/v1/sessions/{sid}", json={"current_stage": "wind_down"}).status_code == 401
    assert client.post(f"/api/v1/sessions/{sid}/complete", json={}).status_code == 401
    assert client.post(f"/api/v1/sessions/{sid}/events", json={"event_type": "pause"}).status_code == 401


def test_session_insights_isolated_and_non_clinical(monkeypatch):
    client, headers1, headers2, _ = _setup(monkeypatch)
    try:
        empty = client.get("/api/v1/sessions/insights", headers=headers1)
        assert empty.status_code == 200
        assert empty.json()["total_sessions"] == 0
        assert "not medical" in empty.json()["disclaimer"].lower()

        s1 = client.post(
            "/api/v1/sessions",
            headers=headers1,
            json={"configured_duration_minutes": 45, "content_mode": "hybrid"},
        )
        assert s1.status_code == 201
        sid1 = s1.json()["session"]["session_id"]
        client.post(
            f"/api/v1/sessions/{sid1}/complete",
            headers=headers1,
            json={"completion_status": "completed"},
        )

        s2 = client.post(
            "/api/v1/sessions",
            headers=headers1,
            json={"configured_duration_minutes": 30, "content_mode": "ai_generated"},
        )
        assert s2.status_code == 201

        insights1 = client.get("/api/v1/sessions/insights", headers=headers1)
        insights2 = client.get("/api/v1/sessions/insights", headers=headers2)
        assert insights1.status_code == 200
        data1 = insights1.json()
        assert data1["total_sessions"] == 2
        assert data1["completed_sessions"] == 1
        assert data1["total_calm_minutes"] == 75
        assert data1["average_duration_minutes"] == 38
        assert "not medical" in data1["disclaimer"].lower()

        assert insights2.status_code == 200
        assert insights2.json()["total_sessions"] == 0
    finally:
        app.dependency_overrides.clear()


def test_session_lifecycle_idempotency_events_and_isolation(monkeypatch):
    client, headers1, headers2, fake_db = _setup(monkeypatch)
    try:
        # Idempotent create returns the same session_id
        first = client.post(
            "/api/v1/sessions",
            headers={**headers1, "Idempotency-Key": "night-key-1"},
            json={"configured_duration_minutes": 45, "content_mode": "hybrid"},
        )
        assert first.status_code == 201
        sid = first.json()["session"]["session_id"]
        assert first.json()["session"]["status"] == "active"

        duplicate = client.post(
            "/api/v1/sessions",
            headers={**headers1, "Idempotency-Key": "night-key-1"},
            json={"configured_duration_minutes": 45, "content_mode": "hybrid"},
        )
        assert duplicate.status_code == 201
        assert duplicate.json()["session"]["session_id"] == sid
        assert len(fake_db["sleep_sessions"]._docs) == 1

        # Cross-user isolation: user2 gets 404
        assert client.get(f"/api/v1/sessions/{sid}", headers=headers2).status_code == 404

        # Patch stage
        patched = client.patch(
            f"/api/v1/sessions/{sid}",
            headers=headers1,
            json={"current_stage": "wind_down"},
        )
        assert patched.status_code == 200
        assert patched.json()["session"]["current_stage"] == "wind_down"

        # Record item_started -> item_completed -> syncs session_queue status
        content_id = str(uuid4())
        ev1 = client.post(
            f"/api/v1/sessions/{sid}/events",
            headers=headers1,
            json={"event_type": "item_started", "content_id": content_id},
        )
        assert ev1.status_code == 201

        ev2 = client.post(
            f"/api/v1/sessions/{sid}/events",
            headers=headers1,
            json={"event_type": "item_completed", "content_id": content_id},
        )
        assert ev2.status_code == 201

        # Complete session (idempotent)
        done1 = client.post(
            f"/api/v1/sessions/{sid}/complete",
            headers=headers1,
            json={"completion_status": "completed", "reason": "timer_elapsed"},
        )
        assert done1.status_code == 200
        assert done1.json()["session"]["status"] == "completed"
        assert done1.json()["session"]["ended_at"] is not None
        assert done1.json()["session"]["items_played_count"] == 1
        assert done1.json()["queue"][0]["status"] == "played"

        done2 = client.post(
            f"/api/v1/sessions/{sid}/complete",
            headers=headers1,
            json={"completion_status": "stopped"},
        )
        assert done2.status_code == 200
        assert done2.json()["session"]["status"] == "completed"

        # History list shows 1 played item for user1, 0 sessions for user2
        list1 = client.get("/api/v1/sessions", headers=headers1)
        list2 = client.get("/api/v1/sessions", headers=headers2)
        assert list1.status_code == 200 and list1.json()["total"] == 1
        assert list1.json()["items"][0]["items_played_count"] == 1
        assert list2.status_code == 200 and list2.json()["total"] == 0
    finally:
        app.dependency_overrides.clear()
