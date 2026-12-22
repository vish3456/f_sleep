from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends

from app.core.config import settings
from app.core.exceptions import UnauthorizedError
from app.core.security import (
    AuthenticatedUser,
    create_access_token,
    create_refresh_token,
    decode_refresh_token,
    hash_password,
    verify_password,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.auth import (
    AuthTokenResponse,
    AuthUserResponse,
    LoginRequest,
    RefreshTokenRequest,
    RegisterRequest,
)


def _to_auth_user_response(user_doc: dict[str, Any]) -> AuthUserResponse:
    return AuthUserResponse(
        user_id=UUID(user_doc["_id"]),
        email=user_doc["email"],
        display_name=user_doc.get("display_name"),
        onboarding_completed=user_doc.get("onboarding_completed_at") is not None,
        created_at=user_doc["created_at"],
    )


def _issue_tokens(user_doc: dict[str, Any]) -> AuthTokenResponse:
    user_id = UUID(user_doc["_id"])
    email = user_doc["email"]
    return AuthTokenResponse(
        access_token=create_access_token(user_id, email=email),
        refresh_token=create_refresh_token(user_id, email=email),
        expires_in=settings.jwt_access_token_expire_minutes * 60,
        user=_to_auth_user_response(user_doc),
    )


class AuthService:
    def __init__(self, repo: UserRepository) -> None:
        self._repo = repo

    async def register(self, payload: RegisterRequest) -> AuthTokenResponse:
        user_id = uuid4()
        password_hash = hash_password(payload.password)
        user_doc = await self._repo.create_user_with_defaults(
            user_id=user_id,
            email=payload.email,
            password_hash=password_hash,
            display_name=payload.display_name,
        )
        return _issue_tokens(user_doc)

    async def login(self, payload: LoginRequest) -> AuthTokenResponse:
        user_doc = await self._repo.find_user_by_email(payload.email)
        if user_doc is None:
            raise UnauthorizedError("Invalid email or password.")
        if user_doc.get("account_status") != "active":
            raise UnauthorizedError("This account is not active.")
        if not verify_password(payload.password, user_doc.get("password_hash", "")):
            raise UnauthorizedError("Invalid email or password.")
        return _issue_tokens(user_doc)

    async def refresh(self, payload: RefreshTokenRequest) -> AuthTokenResponse:
        token_user = decode_refresh_token(payload.refresh_token)
        user_doc = await self._repo.find_user_by_id(token_user.user_id)
        if user_doc is None or user_doc.get("account_status") != "active":
            raise UnauthorizedError("Account is unavailable or no longer active.")
        return _issue_tokens(user_doc)

    async def get_me(self, current_user: AuthenticatedUser) -> AuthUserResponse:
        user_doc = await self._repo.find_user_by_id(current_user.user_id)
        if user_doc is None or user_doc.get("account_status") != "active":
            raise UnauthorizedError("Account is unavailable or no longer active.")
        return _to_auth_user_response(user_doc)


def get_auth_service(repo: UserRepository = Depends(get_user_repository)) -> AuthService:
    return AuthService(repo)
