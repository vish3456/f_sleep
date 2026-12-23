from datetime import datetime, timezone
from typing import Any
from uuid import UUID

from fastapi import Depends
from pymongo import DESCENDING

from app.database.connection import DatabaseConnectionManager
from app.database.dependencies import get_db_manager
from app.repositories.base import UserScopedRepository


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


class SavedContentRepository:
    """Owner-scoped MongoDB persistence for saved_content (Share-to-SleepFlow library)."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._guard = UserScopedRepository("saved_content")

    async def find_by_normalized_url(
        self, user_id: UUID, normalized_url: str
    ) -> dict[str, Any] | None:
        return await self._db["saved_content"].find_one(
            self._guard.scoped_filter(user_id, {"normalized_url": normalized_url})
        )

    async def find_by_provider_content_id(
        self, user_id: UUID, provider: str, provider_content_id: str
    ) -> dict[str, Any] | None:
        return await self._db["saved_content"].find_one(
            self._guard.scoped_filter(
                user_id,
                {"provider": provider, "provider_content_id": provider_content_id},
            )
        )

    async def create_saved(self, user_id: UUID, doc: dict[str, Any]) -> dict[str, Any]:
        stamped = self._guard.stamp_owner(user_id, doc)
        await self._db["saved_content"].insert_one(stamped)
        return stamped

    async def get_saved(self, user_id: UUID, saved_id: UUID) -> dict[str, Any] | None:
        return await self._db["saved_content"].find_one(
            self._guard.scoped_filter(user_id, {"_id": str(saved_id)})
        )

    async def list_saved(
        self,
        user_id: UUID,
        *,
        provider: str | None = None,
        category: str | None = None,
        limit: int = 50,
    ) -> list[dict[str, Any]]:
        extra: dict[str, Any] = {}
        if provider:
            extra["provider"] = provider.strip().lower()
        if category:
            extra["category"] = category.strip().lower()
        safe_limit = max(1, min(100, limit))
        return await (
            self._db["saved_content"]
            .find(self._guard.scoped_filter(user_id, extra))
            .sort("created_at", DESCENDING)
            .to_list(length=safe_limit)
        )

    async def update_saved(
        self, user_id: UUID, saved_id: UUID, updates: dict[str, Any]
    ) -> dict[str, Any] | None:
        now = _utc_now()
        await self._db["saved_content"].update_one(
            self._guard.scoped_filter(user_id, {"_id": str(saved_id)}),
            {"$set": {**updates, "updated_at": now}},
        )
        return await self.get_saved(user_id, saved_id)

    async def delete_saved(self, user_id: UUID, saved_id: UUID) -> bool:
        deleted = await self._db["saved_content"].delete_many(
            self._guard.scoped_filter(user_id, {"_id": str(saved_id)})
        )
        if hasattr(deleted, "deleted_count"):
            return int(deleted.deleted_count) > 0
        return int(deleted) > 0


def get_saved_content_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> SavedContentRepository:
    return SavedContentRepository(db_manager.get_database())
