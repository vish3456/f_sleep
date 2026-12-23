"""Authenticated encryption (Fernet) and signed OAuth2 state token helpers.

Provider access and refresh tokens are encrypted server-side before storage in
MongoDB ``connected_accounts`` and are never serialized to Android clients.
"""

import base64
import hashlib
from datetime import datetime, timedelta, timezone
from uuid import UUID

import jwt
from cryptography.fernet import Fernet, InvalidToken

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError, UnauthorizedError
from app.core.security import _resolve_secret


def _derive_fernet_key(secret: str) -> bytes:
    """Use a valid Fernet key directly or derive a 32-byte key via SHA-256."""
    raw = secret.strip()
    try:
        Fernet(raw.encode("utf-8"))
        return raw.encode("utf-8")
    except (ValueError, TypeError):
        pass

    digest = hashlib.sha256(raw.encode("utf-8")).digest()
    return base64.urlsafe_b64encode(digest)


def _build_fernet(secret_override: str | None = None) -> Fernet:
    explicit = (
        secret_override.strip()
        if secret_override is not None
        else settings.token_encryption_key.strip()
    )
    if explicit:
        try:
            Fernet(explicit.encode("utf-8"))
            return Fernet(explicit.encode("utf-8"))
        except (ValueError, TypeError):
            if len(explicit) >= 32:
                return Fernet(_derive_fernet_key(explicit))
            raise ServiceUnavailableError(
                "TOKEN_ENCRYPTION_KEY must be a valid Fernet key or at least 32 characters."
            )

    jwt_secret = settings.jwt_secret_key.strip()
    if len(jwt_secret) >= 32:
        # Domain-separated derivation keeps token encryption distinct from JWT signing.
        return Fernet(_derive_fernet_key(f"sleepflow-token-cipher:{jwt_secret}"))

    raise ServiceUnavailableError("Token encryption key is not configured.")


class TokenCipher:
    """Fernet authenticated encryption wrapper for provider OAuth tokens."""

    def __init__(self, secret_override: str | None = None) -> None:
        self._secret_override = secret_override

    def _fernet(self) -> Fernet:
        return _build_fernet(self._secret_override)

    def encrypt(self, plaintext: str) -> str:
        return self._fernet().encrypt(plaintext.encode("utf-8")).decode("utf-8")

    def decrypt(self, ciphertext: str) -> str:
        try:
            return self._fernet().decrypt(ciphertext.encode("utf-8")).decode("utf-8")
        except InvalidToken as exc:
            raise UnauthorizedError(
                "Stored provider credentials could not be decrypted."
            ) from exc


def create_oauth_state_token(
    user_id: UUID,
    provider: str,
    *,
    expires_minutes: int = 10,
) -> str:
    """Create a short-lived signed JWT OAuth2 state parameter bound to user + provider."""
    secret = _resolve_secret()
    now = datetime.now(timezone.utc)
    payload = {
        "sub": str(user_id),
        "type": "oauth_state",
        "provider": provider.strip().lower(),
        "iat": int(now.timestamp()),
        "exp": int((now + timedelta(minutes=expires_minutes)).timestamp()),
    }
    return jwt.encode(payload, secret, algorithm=settings.jwt_algorithm)


def verify_oauth_state_token(state: str, *, expected_provider: str) -> UUID:
    """Verify an OAuth2 state JWT and return the bound user_id."""
    secret = _resolve_secret()
    try:
        payload = jwt.decode(state, secret, algorithms=[settings.jwt_algorithm])
    except jwt.ExpiredSignatureError as exc:
        raise UnauthorizedError("OAuth state token has expired.") from exc
    except jwt.PyJWTError as exc:
        raise UnauthorizedError("Invalid OAuth state token.") from exc

    if payload.get("type") != "oauth_state":
        raise UnauthorizedError("Invalid OAuth state token type.")

    provider = payload.get("provider")
    if not isinstance(provider, str) or provider.strip().lower() != expected_provider.strip().lower():
        raise UnauthorizedError("OAuth state token does not match the requested provider.")

    subject = payload.get("sub")
    if not isinstance(subject, str):
        raise UnauthorizedError("OAuth state token is missing user identity.")

    try:
        return UUID(subject)
    except ValueError as exc:
        raise UnauthorizedError("OAuth state token user identity is invalid.") from exc
