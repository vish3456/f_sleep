from datetime import datetime, timedelta, timezone
from typing import Any
from uuid import UUID

import jwt
from argon2 import PasswordHasher
from argon2.exceptions import InvalidHashError, VerificationError, VerifyMismatchError
from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel

from app.core.config import settings
from app.core.exceptions import UnauthorizedError

bearer_scheme = HTTPBearer(auto_error=False)
_password_hasher = PasswordHasher()


class AuthenticatedUser(BaseModel):
    """Authenticated user identity extracted from a verified FastAPI JWT."""

    user_id: UUID
    email: str | None = None


def hash_password(password: str) -> str:
    """Hash a plaintext password using Argon2id."""
    return _password_hasher.hash(password)


def verify_password(password: str, password_hash: str) -> bool:
    """Verify a plaintext password against a stored Argon2id hash."""
    try:
        return _password_hasher.verify(password_hash, password)
    except (VerifyMismatchError, InvalidHashError, VerificationError):
        return False


def _resolve_secret(secret_key: str | None = None) -> str:
    resolved = (settings.jwt_secret_key if secret_key is None else secret_key).strip()
    if len(resolved) < 32:
        raise UnauthorizedError("Authentication is not configured.")
    return resolved


def _create_token(
    *,
    user_id: UUID,
    token_type: str,
    expires_delta: timedelta,
    email: str | None = None,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> str:
    secret = _resolve_secret(secret_key)
    algo = algorithm or settings.jwt_algorithm
    now = datetime.now(timezone.utc)
    payload: dict[str, Any] = {
        "sub": str(user_id),
        "type": token_type,
        "iat": int(now.timestamp()),
        "exp": int((now + expires_delta).timestamp()),
    }
    if email is not None:
        payload["email"] = email
    return jwt.encode(payload, secret, algorithm=algo)


def create_access_token(
    user_id: UUID,
    *,
    email: str | None = None,
    expires_delta: timedelta | None = None,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> str:
    """Issue a signed short-lived JWT access token."""
    ttl = (
        expires_delta
        if expires_delta is not None
        else timedelta(minutes=settings.jwt_access_token_expire_minutes)
    )
    return _create_token(
        user_id=user_id,
        token_type="access",
        expires_delta=ttl,
        email=email,
        secret_key=secret_key,
        algorithm=algorithm,
    )


def create_refresh_token(
    user_id: UUID,
    *,
    email: str | None = None,
    expires_delta: timedelta | None = None,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> str:
    """Issue a signed longer-lived JWT refresh token."""
    ttl = (
        expires_delta
        if expires_delta is not None
        else timedelta(days=settings.jwt_refresh_token_expire_days)
    )
    return _create_token(
        user_id=user_id,
        token_type="refresh",
        expires_delta=ttl,
        email=email,
        secret_key=secret_key,
        algorithm=algorithm,
    )


def _decode_token_of_type(
    token: str,
    *,
    expected_type: str,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> AuthenticatedUser:
    secret = _resolve_secret(secret_key)
    algo = algorithm or settings.jwt_algorithm

    try:
        payload = jwt.decode(token, secret, algorithms=[algo])
    except jwt.ExpiredSignatureError as exc:
        raise UnauthorizedError("Authentication token has expired.") from exc
    except jwt.PyJWTError as exc:
        raise UnauthorizedError("Invalid authentication token.") from exc

    if payload.get("type") != expected_type:
        raise UnauthorizedError("Invalid token type.")

    subject = payload.get("sub")
    if not isinstance(subject, str):
        raise UnauthorizedError("Token subject is missing.")

    try:
        user_id = UUID(subject)
    except ValueError as exc:
        raise UnauthorizedError("Token subject is not a valid UUID.") from exc

    email = payload.get("email")
    if email is not None and not isinstance(email, str):
        email = None

    return AuthenticatedUser(user_id=user_id, email=email)


def decode_access_token(
    token: str,
    *,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> AuthenticatedUser:
    """Validate and decode a Bearer JWT access token into an AuthenticatedUser."""
    return _decode_token_of_type(
        token,
        expected_type="access",
        secret_key=secret_key,
        algorithm=algorithm,
    )


def decode_refresh_token(
    token: str,
    *,
    secret_key: str | None = None,
    algorithm: str | None = None,
) -> AuthenticatedUser:
    """Validate and decode a JWT refresh token into an AuthenticatedUser."""
    return _decode_token_of_type(
        token,
        expected_type="refresh",
        secret_key=secret_key,
        algorithm=algorithm,
    )


async def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> AuthenticatedUser:
    """Require a valid Bearer JWT access token on protected endpoints."""
    if credentials is None or not credentials.credentials.strip():
        raise UnauthorizedError("Missing Bearer authentication token.")
    return decode_access_token(credentials.credentials.strip())


async def get_optional_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> AuthenticatedUser | None:
    """Return the authenticated user if a Bearer token is provided, otherwise None."""
    if credentials is None or not credentials.credentials.strip():
        return None
    return decode_access_token(credentials.credentials.strip())
