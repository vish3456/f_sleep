from datetime import datetime, timezone
from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.exceptions import NotFoundError
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.common import ContentIntensity, ContentMode, NarrationStyle
from app.schemas.profile import (
    AccountDeletionResponse,
    InterestItemResponse,
    InterestsResponse,
    InterestUpdateResponse,
    ProfileResponse,
    ProfileUpdateRequest,
)


def _build_interest_items(docs: list[dict[str, Any]]) -> list[InterestItemResponse]:
    return [
        InterestItemResponse(
            interest_key=doc["interest_key"],
            preference_score=float(doc.get("preference_score", 0.7)),
        )
        for doc in docs
    ]


class ProfileService:
    """Manages authenticated user profiles, preferences, interests, and account deletion."""

    def __init__(self, repo: UserRepository) -> None:
        self._repo = repo

    async def get_profile(self, user_id: UUID) -> ProfileResponse:
        user_doc = await self._repo.find_user_by_id(user_id)
        if user_doc is None:
            raise NotFoundError("User profile not found.")

        settings_doc = await self._repo.get_settings(user_id) or {}
        prefs_doc = await self._repo.get_preferences(user_id) or {}
        interest_docs = await self._repo.get_interests(user_id)

        return ProfileResponse(
            user_id=UUID(user_doc["_id"]),
            email=user_doc["email"],
            display_name=user_doc.get("display_name"),
            onboarding_completed=user_doc.get("onboarding_completed_at") is not None,
            language_code=settings_doc.get("language_code", "en"),
            default_session_minutes=int(settings_doc.get("default_session_minutes", 60)),
            narration_style=NarrationStyle(settings_doc.get("narration_style", "calm")),
            narration_speed=float(settings_doc.get("narration_speed", 1.0)),
            preferred_content_mode=ContentMode(prefs_doc.get("preferred_content_mode", "hybrid")),
            preferred_intensity=ContentIntensity(prefs_doc.get("preferred_intensity", "low")),
            enable_inactivity_helper=bool(prefs_doc.get("enable_inactivity_helper", False)),
            inactivity_minutes=int(prefs_doc.get("inactivity_minutes", 30)),
            excluded_categories=list(prefs_doc.get("excluded_categories", [])),
            interests=[doc["interest_key"] for doc in interest_docs],
        )

    async def update_profile(
        self, user_id: UUID, payload: ProfileUpdateRequest
    ) -> ProfileResponse:
        user_doc = await self._repo.find_user_by_id(user_id)
        if user_doc is None:
            raise NotFoundError("User profile not found.")

        provided = payload.model_fields_set
        user_fields: dict[str, Any] = {}
        settings_fields: dict[str, Any] = {}
        preferences_fields: dict[str, Any] = {}

        if "display_name" in provided:
            user_fields["display_name"] = payload.display_name
        if "onboarding_completed" in provided:
            if payload.onboarding_completed:
                user_fields["onboarding_completed_at"] = (
                    user_doc.get("onboarding_completed_at") or datetime.now(timezone.utc)
                )
            else:
                user_fields["onboarding_completed_at"] = None

        if "language_code" in provided and payload.language_code is not None:
            settings_fields["language_code"] = payload.language_code
        if "default_session_minutes" in provided and payload.default_session_minutes is not None:
            settings_fields["default_session_minutes"] = int(payload.default_session_minutes)
        if "narration_style" in provided and payload.narration_style is not None:
            settings_fields["narration_style"] = payload.narration_style.value
        if "narration_speed" in provided and payload.narration_speed is not None:
            settings_fields["narration_speed"] = float(payload.narration_speed)

        if "preferred_content_mode" in provided and payload.preferred_content_mode is not None:
            preferences_fields["preferred_content_mode"] = payload.preferred_content_mode.value
        if "preferred_intensity" in provided and payload.preferred_intensity is not None:
            preferences_fields["preferred_intensity"] = payload.preferred_intensity.value
        if "enable_inactivity_helper" in provided and payload.enable_inactivity_helper is not None:
            preferences_fields["enable_inactivity_helper"] = bool(payload.enable_inactivity_helper)
        if "inactivity_minutes" in provided and payload.inactivity_minutes is not None:
            preferences_fields["inactivity_minutes"] = int(payload.inactivity_minutes)
        if "excluded_categories" in provided and payload.excluded_categories is not None:
            preferences_fields["excluded_categories"] = sorted(
                {item.strip().lower() for item in payload.excluded_categories if item.strip()}
            )

        await self._repo.update_profile_documents(
            user_id,
            user_fields=user_fields,
            settings_fields=settings_fields,
            preferences_fields=preferences_fields,
        )
        return await self.get_profile(user_id)

    async def get_interests(self, user_id: UUID) -> InterestsResponse:
        docs = await self._repo.get_interests(user_id)
        return InterestsResponse(
            interests=[doc["interest_key"] for doc in docs],
            items=_build_interest_items(docs),
        )

    async def replace_interests(
        self, user_id: UUID, raw_interests: list[str]
    ) -> InterestUpdateResponse:
        normalized = sorted({item.strip().lower() for item in raw_interests if item.strip()})
        docs = await self._repo.replace_interests(user_id, normalized)
        return InterestUpdateResponse(
            accepted_count=len(docs),
            normalized_interests=[doc["interest_key"] for doc in docs],
            interests=_build_interest_items(docs),
        )

    async def delete_account(self, user_id: UUID) -> AccountDeletionResponse:
        user_doc = await self._repo.find_user_by_id(user_id)
        if user_doc is None:
            raise NotFoundError("User profile not found.")
        await self._repo.delete_all_user_data(user_id)
        return AccountDeletionResponse()


def get_profile_service(
    repo: UserRepository = Depends(get_user_repository),
) -> ProfileService:
    return ProfileService(repo)
