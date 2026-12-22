from datetime import datetime, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends
from pymongo import ASCENDING
from pymongo.errors import DuplicateKeyError

from app.core.exceptions import ConflictError
from app.database.connection import DatabaseConnectionManager
from app.database.dependencies import get_db_manager
from app.database.schema import USER_OWNED_COLLECTIONS
from app.repositories.base import UserScopedRepository


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


def _default_settings_doc(user_id: UUID, now: datetime) -> dict[str, Any]:
    return {
        "_id": str(uuid4()),
        "user_id": str(user_id),
        "language_code": "en",
        "default_session_minutes": 60,
        "narration_style": "calm",
        "narration_speed": 1.0,
        "created_at": now,
        "updated_at": now,
    }


def _default_preferences_doc(user_id: UUID, now: datetime) -> dict[str, Any]:
    return {
        "_id": str(uuid4()),
        "user_id": str(user_id),
        "preferred_content_mode": "hybrid",
        "preferred_intensity": "low",
        "enable_inactivity_helper": False,
        "inactivity_minutes": 30,
        "excluded_categories": [],
        "preferences_json": {},
        "created_at": now,
        "updated_at": now,
    }


class UserRepository:
    """MongoDB persistence for user identity, settings, preferences, and interests.

    Every operation on user-owned documents is guarded by UserScopedRepository so
    a verified JWT user_id is unconditionally applied to filters and inserts.
    """

    def __init__(self, db: Any) -> None:
        self._db = db
        self._users_guard = UserScopedRepository("users")
        self._settings_guard = UserScopedRepository("user_settings")
        self._preferences_guard = UserScopedRepository("user_preferences")
        self._interests_guard = UserScopedRepository("user_interests")

    async def find_user_by_email(self, email: str) -> dict[str, Any] | None:
        return await self._db["users"].find_one({"email": email.strip().lower()})

    async def find_user_by_id(self, user_id: UUID) -> dict[str, Any] | None:
        return await self._db["users"].find_one(self._users_guard.scoped_filter(user_id))

    async def create_user_with_defaults(
        self,
        *,
        user_id: UUID,
        email: str,
        password_hash: str,
        display_name: str | None = None,
    ) -> dict[str, Any]:
        now = _utc_now()
        user_doc = self._users_guard.stamp_owner(
            user_id,
            {
                "email": email.strip().lower(),
                "password_hash": password_hash,
                "display_name": display_name,
                "onboarding_completed_at": None,
                "account_status": "active",
                "created_at": now,
                "updated_at": now,
            },
        )
        try:
            await self._db["users"].insert_one(user_doc)
        except DuplicateKeyError as exc:
            raise ConflictError("An account with this email already exists.") from exc

        await self._db["user_settings"].insert_one(
            self._settings_guard.stamp_owner(user_id, _default_settings_doc(user_id, now))
        )
        await self._db["user_preferences"].insert_one(
            self._preferences_guard.stamp_owner(user_id, _default_preferences_doc(user_id, now))
        )
        return user_doc

    async def get_settings(self, user_id: UUID) -> dict[str, Any] | None:
        return await self._db["user_settings"].find_one(self._settings_guard.scoped_filter(user_id))

    async def get_preferences(self, user_id: UUID) -> dict[str, Any] | None:
        return await self._db["user_preferences"].find_one(
            self._preferences_guard.scoped_filter(user_id)
        )

    async def get_interests(self, user_id: UUID) -> list[dict[str, Any]]:
        cursor = (
            self._db["user_interests"]
            .find(self._interests_guard.scoped_filter(user_id))
            .sort("interest_key", ASCENDING)
        )
        return await cursor.to_list(length=100)

    async def update_profile_documents(
        self,
        user_id: UUID,
        *,
        user_fields: dict[str, Any],
        settings_fields: dict[str, Any],
        preferences_fields: dict[str, Any],
    ) -> None:
        now = _utc_now()

        if user_fields:
            await self._db["users"].update_one(
                self._users_guard.scoped_filter(user_id),
                {"$set": {**user_fields, "updated_at": now}},
            )

        if settings_fields:
            existing_settings = await self.get_settings(user_id)
            if existing_settings is None:
                doc = _default_settings_doc(user_id, now)
                doc.update(settings_fields)
                await self._db["user_settings"].insert_one(
                    self._settings_guard.stamp_owner(user_id, doc)
                )
            else:
                await self._db["user_settings"].update_one(
                    self._settings_guard.scoped_filter(user_id),
                    {"$set": {**settings_fields, "updated_at": now}},
                )

        if preferences_fields:
            existing_prefs = await self.get_preferences(user_id)
            if existing_prefs is None:
                doc = _default_preferences_doc(user_id, now)
                doc.update(preferences_fields)
                await self._db["user_preferences"].insert_one(
                    self._preferences_guard.stamp_owner(user_id, doc)
                )
            else:
                await self._db["user_preferences"].update_one(
                    self._preferences_guard.scoped_filter(user_id),
                    {"$set": {**preferences_fields, "updated_at": now}},
                )

    async def replace_interests(
        self, user_id: UUID, normalized_keys: list[str]
    ) -> list[dict[str, Any]]:
        existing_docs = await self.get_interests(user_id)
        existing_keys = {doc["interest_key"] for doc in existing_docs}
        target_keys = set(normalized_keys)

        keys_to_remove = sorted(existing_keys - target_keys)
        if keys_to_remove:
            await self._db["user_interests"].delete_many(
                self._interests_guard.scoped_filter(
                    user_id, {"interest_key": {"$in": keys_to_remove}}
                )
            )

        now = _utc_now()
        for key in sorted(target_keys - existing_keys):
            await self._db["user_interests"].insert_one(
                self._interests_guard.stamp_owner(
                    user_id,
                    {
                        "_id": str(uuid4()),
                        "interest_key": key,
                        "preference_score": 0.7,
                        "created_at": now,
                    },
                )
            )

        return await self.get_interests(user_id)

    async def delete_all_user_data(self, user_id: UUID) -> None:
        """Remove all records belonging to user_id across every user-owned collection."""
        for collection_name in USER_OWNED_COLLECTIONS:
            guard = UserScopedRepository(collection_name)
            await self._db[collection_name].delete_many(guard.scoped_filter(user_id))


def get_user_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> UserRepository:
    return UserRepository(db_manager.get_database())
