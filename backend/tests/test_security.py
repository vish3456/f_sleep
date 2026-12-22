from datetime import timedelta
from uuid import uuid4

import pytest
from fastapi import Depends, FastAPI
from fastapi.testclient import TestClient

from app.core.config import settings
from app.core.exceptions import UnauthorizedError, register_exception_handlers
from app.core.security import (
    AuthenticatedUser,
    create_access_token,
    create_refresh_token,
    decode_access_token,
    decode_refresh_token,
    get_current_user,
    hash_password,
    verify_password,
)

TEST_SECRET = "sleepflow-test-jwt-secret-key-with-at-least-32-chars"


def test_argon2_password_hash_and_verify():
    hashed = hash_password("calm-night-password")
    assert hashed != "calm-night-password"
    assert hashed.startswith("$argon2id$")
    assert verify_password("calm-night-password", hashed) is True
    assert verify_password("wrong-password", hashed) is False
    assert verify_password("anything", "not-a-valid-hash") is False


def test_jwt_access_token_roundtrip():
    user_id = uuid4()
    token = create_access_token(user_id, email="listener@sleepflow.app", secret_key=TEST_SECRET)
    user = decode_access_token(token, secret_key=TEST_SECRET)
    assert user.user_id == user_id
    assert user.email == "listener@sleepflow.app"


def test_jwt_rejects_expired_bad_signature_refresh_and_short_secret():
    user_id = uuid4()

    expired = create_access_token(
        user_id,
        expires_delta=timedelta(seconds=-5),
        secret_key=TEST_SECRET,
    )
    with pytest.raises(UnauthorizedError):
        decode_access_token(expired, secret_key=TEST_SECRET)

    valid = create_access_token(user_id, secret_key=TEST_SECRET)
    with pytest.raises(UnauthorizedError):
        decode_access_token(valid, secret_key="a-different-secret-key-with-at-least-32-chars")

    refresh = create_refresh_token(user_id, secret_key=TEST_SECRET)
    with pytest.raises(UnauthorizedError):
        decode_access_token(refresh, secret_key=TEST_SECRET)
    decoded_refresh = decode_refresh_token(refresh, secret_key=TEST_SECRET)
    assert decoded_refresh.user_id == user_id
    with pytest.raises(UnauthorizedError):
        decode_refresh_token(valid, secret_key=TEST_SECRET)

    with pytest.raises(UnauthorizedError):
        create_access_token(user_id, secret_key="too-short")


def test_get_current_user_dependency_accepts_valid_jwt(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_SECRET)
    probe_app = FastAPI()
    register_exception_handlers(probe_app)

    @probe_app.get("/me")
    async def me(user: AuthenticatedUser = Depends(get_current_user)):
        return {"user_id": str(user.user_id), "email": user.email}

    client = TestClient(probe_app)
    user_id = uuid4()
    token = create_access_token(user_id, email="aarav@sleepflow.app")

    ok = client.get("/me", headers={"Authorization": f"Bearer {token}"})
    assert ok.status_code == 200
    assert ok.json() == {"user_id": str(user_id), "email": "aarav@sleepflow.app"}

    missing = client.get("/me")
    assert missing.status_code == 401
    assert missing.json()["error"]["code"] == "unauthorized"

    invalid = client.get("/me", headers={"Authorization": "Bearer not-a-jwt"})
    assert invalid.status_code == 401
    assert invalid.json()["error"]["code"] == "unauthorized"
