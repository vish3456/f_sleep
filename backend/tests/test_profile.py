from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.user_repository import UserRepository, get_user_repository
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint2-profile-secret-key-at-least-32-chars"


def _make_client_and_register(monkeypatch) -> tuple[TestClient, dict[str, str], dict[str, str]]:
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    fake_repo = UserRepository(fake_db)
    app.dependency_overrides[get_user_repository] = lambda: fake_repo
    client = TestClient(app)

    alice_res = client.post(
        "/api/v1/auth/register",
        json={"email": "alice@sleepflow.app", "password": "alice-password-1", "display_name": "Alice"},
    )
    bob_res = client.post(
        "/api/v1/auth/register",
        json={"email": "bob@sleepflow.app", "password": "bob-password-1", "display_name": "Bob"},
    )
    alice_headers = {"Authorization": f"Bearer {alice_res.json()['access_token']}"}
    bob_headers = {"Authorization": f"Bearer {bob_res.json()['access_token']}"}
    return client, alice_headers, bob_headers


def test_profile_routes_require_authentication(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.get("/api/v1/profile").status_code == 401
    assert client.patch("/api/v1/profile", json={"display_name": "X"}).status_code == 401
    assert client.delete("/api/v1/profile").status_code == 401
    assert client.get("/api/v1/profile/interests").status_code == 401
    assert client.post("/api/v1/profile/interests", json={"interests": ["history"]}).status_code == 401


def test_profile_persistence_interests_isolation_and_delete(monkeypatch):
    client, alice_headers, bob_headers = _make_client_and_register(monkeypatch)
    try:
        # Initial profile defaults
        initial = client.get("/api/v1/profile", headers=alice_headers)
        assert initial.status_code == 200
        body = initial.json()
        assert body["display_name"] == "Alice"
        assert body["default_session_minutes"] == 60
        assert body["narration_style"] == "calm"
        assert body["narration_speed"] == 1.0
        assert body["onboarding_completed"] is False
        assert body["interests"] == []

        # Validation bounds enforced
        bad_patch = client.patch(
            "/api/v1/profile",
            headers=alice_headers,
            json={"default_session_minutes": 1, "narration_speed": 2.5},
        )
        assert bad_patch.status_code == 422
        assert bad_patch.json()["error"]["code"] == "validation_error"

        # Valid patch persists settings & onboarding flag
        updated = client.patch(
            "/api/v1/profile",
            headers=alice_headers,
            json={
                "display_name": "Alice Night",
                "onboarding_completed": True,
                "default_session_minutes": 45,
                "narration_style": "warm",
                "narration_speed": 0.9,
                "preferred_content_mode": "ai_generated",
                "preferred_intensity": "very_low",
            },
        )
        assert updated.status_code == 200
        up_body = updated.json()
        assert up_body["display_name"] == "Alice Night"
        assert up_body["onboarding_completed"] is True
        assert up_body["default_session_minutes"] == 45
        assert up_body["narration_style"] == "warm"
        assert up_body["narration_speed"] == 0.9
        assert up_body["preferred_content_mode"] == "ai_generated"
        assert up_body["preferred_intensity"] == "very_low"

        # Save interests normalizes, deduplicates, and persists
        saved = client.post(
            "/api/v1/profile/interests",
            headers=alice_headers,
            json={"interests": [" History ", "history", "SPACE_AND_ASTRONOMY", "", "Mystery"]},
        )
        assert saved.status_code == 200
        saved_body = saved.json()
        assert saved_body["accepted_count"] == 3
        assert saved_body["normalized_interests"] == [
            "history",
            "mystery",
            "space_and_astronomy",
        ]

        # Reject over 30 interests
        too_many = [f"topic_{i}" for i in range(31)]
        assert (
            client.post(
                "/api/v1/profile/interests",
                headers=alice_headers,
                json={"interests": too_many},
            ).status_code
            == 422
        )

        # Cross-user isolation: Bob's profile & interests are untouched
        bob_profile = client.get("/api/v1/profile", headers=bob_headers).json()
        assert bob_profile["display_name"] == "Bob"
        assert bob_profile["default_session_minutes"] == 60
        assert bob_profile["onboarding_completed"] is False
        assert bob_profile["interests"] == []

        # Delete Alice's account wipes her data without affecting Bob
        deleted = client.delete("/api/v1/profile", headers=alice_headers)
        assert deleted.status_code == 200
        assert deleted.json()["deleted"] is True
        assert client.get("/api/v1/auth/me", headers=alice_headers).status_code == 401
        assert client.get("/api/v1/auth/me", headers=bob_headers).status_code == 200
    finally:
        app.dependency_overrides.clear()
