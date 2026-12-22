from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.user_repository import UserRepository, get_user_repository
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint2-test-jwt-secret-key-at-least-32-chars"


def _setup_client(monkeypatch) -> TestClient:
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    fake_repo = UserRepository(fake_db)
    app.dependency_overrides[get_user_repository] = lambda: fake_repo
    return TestClient(app)


def test_register_login_me_and_refresh_flow(monkeypatch):
    client = _setup_client(monkeypatch)
    try:
        reg = client.post(
            "/api/v1/auth/register",
            json={
                "email": "  Aarav@SleepFlow.App ",
                "password": "calm-night-password",
                "display_name": "  Aarav  ",
            },
        )
        assert reg.status_code == 201
        reg_body = reg.json()
        assert reg_body["token_type"] == "bearer"
        assert reg_body["user"]["email"] == "aarav@sleepflow.app"
        assert reg_body["user"]["display_name"] == "Aarav"
        assert reg_body["user"]["onboarding_completed"] is False

        access_token = reg_body["access_token"]
        refresh_token = reg_body["refresh_token"]

        # Duplicate registration rejected with 409
        dup = client.post(
            "/api/v1/auth/register",
            json={"email": "aarav@sleepflow.app", "password": "another-password"},
        )
        assert dup.status_code == 409
        assert dup.json()["error"]["code"] == "conflict"

        # Login with wrong password fails with 401
        bad_login = client.post(
            "/api/v1/auth/login",
            json={"email": "aarav@sleepflow.app", "password": "wrong-password"},
        )
        assert bad_login.status_code == 401
        assert bad_login.json()["error"]["code"] == "unauthorized"

        # Login with valid password succeeds
        ok_login = client.post(
            "/api/v1/auth/login",
            json={"email": "aarav@sleepflow.app", "password": "calm-night-password"},
        )
        assert ok_login.status_code == 200
        assert ok_login.json()["user"]["user_id"] == reg_body["user"]["user_id"]

        # /auth/me requires valid access token
        assert client.get("/api/v1/auth/me").status_code == 401
        me = client.get(
            "/api/v1/auth/me",
            headers={"Authorization": f"Bearer {access_token}"},
        )
        assert me.status_code == 200
        assert me.json()["email"] == "aarav@sleepflow.app"

        # Refresh rotates tokens and rejects an access token
        bad_refresh = client.post(
            "/api/v1/auth/refresh",
            json={"refresh_token": access_token},
        )
        assert bad_refresh.status_code == 401

        refreshed = client.post(
            "/api/v1/auth/refresh",
            json={"refresh_token": refresh_token},
        )
        assert refreshed.status_code == 200
        assert refreshed.json()["access_token"]
        assert refreshed.json()["refresh_token"]
    finally:
        app.dependency_overrides.clear()
