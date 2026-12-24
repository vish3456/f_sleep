"""Owner-scoped MongoDB repository for generated story_videos documents."""

from datetime import datetime, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends
from pymongo import DESCENDING

from app.database.connection import DatabaseConnectionManager
from app.database.dependencies import get_db_manager
from app.repositories.base import UserScopedRepository


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


class VideoRepository:
    """Stores per-user generated story video storyboards and cloud MP4 references."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._guard = UserScopedRepository("story_videos")

    async def get_by_content(self, user_id: UUID, content_id: UUID) -> dict[str, Any] | None:
        return await self._db["story_videos"].find_one(
            self._guard.scoped_filter(user_id, {"content_id": str(content_id)})
        )

    async def upsert_video(
        self,
        user_id: UUID,
        content_id: UUID,
        fields: dict[str, Any],
    ) -> dict[str, Any]:
        now = _utc_now()
        existing = await self.get_by_content(user_id, content_id)
        if existing is None:
            doc = self._guard.stamp_owner(
                user_id,
                {
                    "_id": str(uuid4()),
                    "content_id": str(content_id),
                    **fields,
                    "created_at": now,
                    "updated_at": now,
                },
            )
            await self._db["story_videos"].insert_one(doc)
            return doc

        updates = {**fields, "updated_at": now}
        await self._db["story_videos"].update_one(
            self._guard.scoped_filter(user_id, {"_id": existing["_id"]}),
            {"$set": updates},
        )
        return {**existing, **updates}

    async def list_videos(self, user_id: UUID, limit: int = 20) -> list[dict[str, Any]]:
        safe_limit = max(1, min(100, limit))
        return await (
            self._db["story_videos"]
            .find(self._guard.scoped_filter(user_id))
            .sort("created_at", DESCENDING)
            .to_list(length=safe_limit)
        )


def get_video_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> VideoRepository:
    return VideoRepository(db_manager.get_database())
