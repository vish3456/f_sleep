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


class FeedbackRepository:
    """MongoDB persistence for user_feedback and evolving user_interests scores."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._feedback_guard = UserScopedRepository("user_feedback")
        self._interests_guard = UserScopedRepository("user_interests")

    async def create_feedback(
        self,
        *,
        user_id: UUID,
        content_id: UUID | None,
        session_id: UUID | None,
        feedback_type: str,
        rating: int | None,
        note: str | None,
    ) -> dict[str, Any]:
        doc = self._feedback_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "content_id": str(content_id) if content_id is not None else None,
                "session_id": str(session_id) if session_id is not None else None,
                "feedback_type": feedback_type,
                "rating": int(rating) if rating is not None else None,
                "note": note.strip() if note else None,
                "created_at": _utc_now(),
            },
        )
        await self._db["user_feedback"].insert_one(doc)
        return doc

    async def list_user_feedback(self, user_id: UUID, *, limit: int = 50) -> list[dict[str, Any]]:
        return await (
            self._db["user_feedback"]
            .find(self._feedback_guard.scoped_filter(user_id))
            .sort("created_at", DESCENDING)
            .to_list(length=max(1, min(100, limit)))
        )

    async def adjust_interest_score(
        self,
        *,
        user_id: UUID,
        interest_key: str,
        delta: float | None = None,
        rating_value: int | None = None,
    ) -> float:
        key = interest_key.strip().lower()
        existing = await self._db["user_interests"].find_one(
            self._interests_guard.scoped_filter(user_id, {"interest_key": key})
        )
        current = float(existing.get("preference_score", 0.5)) if existing else 0.5

        if rating_value is not None:
            normalized = rating_value / 5.0
            updated = (0.7 * current) + (0.3 * normalized)
        else:
            updated = current + (delta or 0.0)

        clamped = round(max(0.05, min(1.0, updated)), 3)
        if existing is None:
            await self._db["user_interests"].insert_one(
                self._interests_guard.stamp_owner(
                    user_id,
                    {
                        "_id": str(uuid4()),
                        "interest_key": key,
                        "preference_score": clamped,
                        "created_at": _utc_now(),
                    },
                )
            )
        else:
            await self._db["user_interests"].update_one(
                self._interests_guard.scoped_filter(user_id, {"interest_key": key}),
                {"$set": {"preference_score": clamped}},
            )
        return clamped


def get_feedback_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> FeedbackRepository:
    return FeedbackRepository(db_manager.get_database())
