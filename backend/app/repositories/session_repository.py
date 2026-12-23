from datetime import datetime, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends
from pymongo import ASCENDING, DESCENDING

from app.database.connection import DatabaseConnectionManager
from app.database.dependencies import get_db_manager
from app.repositories.base import UserScopedRepository


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


class SessionRepository:
    """Owner-scoped MongoDB persistence for sleep_sessions, session_queue, and session_events."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._sessions_guard = UserScopedRepository("sleep_sessions")
        self._queue_guard = UserScopedRepository("session_queue")
        self._events_guard = UserScopedRepository("session_events")

    async def find_by_idempotency_key(
        self, user_id: UUID, idempotency_key: str
    ) -> dict[str, Any] | None:
        return await self._db["sleep_sessions"].find_one(
            self._sessions_guard.scoped_filter(user_id, {"idempotency_key": idempotency_key})
        )

    async def create_session(
        self,
        *,
        user_id: UUID,
        configured_duration_minutes: int,
        content_mode: str,
        idempotency_key: str | None = None,
    ) -> dict[str, Any]:
        now = _utc_now()
        doc = self._sessions_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "status": "active",
                "current_stage": "beginning",
                "started_at": now,
                "ended_at": None,
                "configured_duration_minutes": int(configured_duration_minutes),
                "content_mode": content_mode,
                "idempotency_key": idempotency_key,
                "created_at": now,
                "updated_at": now,
            },
        )
        await self._db["sleep_sessions"].insert_one(doc)
        return doc

    async def get_session(self, user_id: UUID, session_id: UUID) -> dict[str, Any] | None:
        return await self._db["sleep_sessions"].find_one(
            self._sessions_guard.scoped_filter(user_id, {"_id": str(session_id)})
        )

    async def list_sessions(self, user_id: UUID, limit: int = 20) -> list[dict[str, Any]]:
        safe_limit = max(1, min(50, limit))
        return await (
            self._db["sleep_sessions"]
            .find(self._sessions_guard.scoped_filter(user_id))
            .sort("started_at", DESCENDING)
            .to_list(length=safe_limit)
        )

    async def update_session(
        self,
        user_id: UUID,
        session_id: UUID,
        updates: dict[str, Any],
    ) -> dict[str, Any] | None:
        now = _utc_now()
        await self._db["sleep_sessions"].update_one(
            self._sessions_guard.scoped_filter(user_id, {"_id": str(session_id)}),
            {"$set": {**updates, "updated_at": now}},
        )
        return await self.get_session(user_id, session_id)

    async def complete_session(
        self,
        user_id: UUID,
        session_id: UUID,
        status: str,
    ) -> dict[str, Any] | None:
        now = _utc_now()
        await self._db["sleep_sessions"].update_one(
            self._sessions_guard.scoped_filter(user_id, {"_id": str(session_id)}),
            {"$set": {"status": status, "ended_at": now, "updated_at": now}},
        )
        return await self.get_session(user_id, session_id)

    async def add_queue_items(
        self,
        user_id: UUID,
        session_id: UUID,
        content_ids: list[UUID],
    ) -> list[dict[str, Any]]:
        existing = await self.list_queue(user_id, session_id)
        next_seq = (max((int(d["sequence_number"]) for d in existing), default=0)) + 1
        now = _utc_now()
        inserted: list[dict[str, Any]] = []
        for cid in content_ids:
            doc = self._queue_guard.stamp_owner(
                user_id,
                {
                    "_id": str(uuid4()),
                    "session_id": str(session_id),
                    "content_id": str(cid),
                    "sequence_number": int(next_seq),
                    "status": "queued",
                    "started_at": None,
                    "completed_at": None,
                    "created_at": now,
                },
            )
            await self._db["session_queue"].insert_one(doc)
            inserted.append(doc)
            next_seq += 1
        return inserted

    async def upsert_queue_item_status(
        self,
        *,
        user_id: UUID,
        session_id: UUID,
        content_id: UUID,
        status: str,
    ) -> None:
        now = _utc_now()
        existing = await self._db["session_queue"].find_one(
            self._queue_guard.scoped_filter(
                user_id,
                {"session_id": str(session_id), "content_id": str(content_id)},
            )
        )
        if existing is not None:
            updates: dict[str, Any] = {"status": status}
            if status == "playing" and existing.get("started_at") is None:
                updates["started_at"] = now
            if status in {"played", "skipped", "failed"}:
                updates["completed_at"] = now
            await self._db["session_queue"].update_one(
                self._queue_guard.scoped_filter(user_id, {"_id": existing["_id"]}),
                {"$set": updates},
            )
            return

        current_queue = await self.list_queue(user_id, session_id)
        next_seq = (max((int(d["sequence_number"]) for d in current_queue), default=0)) + 1
        doc = self._queue_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "session_id": str(session_id),
                "content_id": str(content_id),
                "sequence_number": int(next_seq),
                "status": status,
                "started_at": now if status == "playing" else None,
                "completed_at": now if status in {"played", "skipped", "failed"} else None,
                "created_at": now,
            },
        )
        await self._db["session_queue"].insert_one(doc)

    async def list_queue(self, user_id: UUID, session_id: UUID) -> list[dict[str, Any]]:
        return await (
            self._db["session_queue"]
            .find(self._queue_guard.scoped_filter(user_id, {"session_id": str(session_id)}))
            .sort("sequence_number", ASCENDING)
            .to_list(length=100)
        )

    async def count_played_items(self, user_id: UUID, session_id: UUID) -> int:
        docs = await (
            self._db["session_queue"]
            .find(
                self._queue_guard.scoped_filter(
                    user_id,
                    {
                        "session_id": str(session_id),
                        "status": {"$in": ["playing", "played"]},
                    },
                )
            )
            .to_list(length=100)
        )
        return len(docs)

    async def create_event(
        self,
        *,
        user_id: UUID,
        session_id: UUID,
        event_type: str,
        event_data: dict[str, Any],
    ) -> dict[str, Any]:
        doc = self._events_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "session_id": str(session_id),
                "event_type": event_type,
                "event_data": dict(event_data),
                "created_at": _utc_now(),
            },
        )
        await self._db["session_events"].insert_one(doc)
        return doc

    async def list_events(
        self, user_id: UUID, session_id: UUID, limit: int = 50
    ) -> list[dict[str, Any]]:
        safe_limit = max(1, min(200, limit))
        return await (
            self._db["session_events"]
            .find(self._events_guard.scoped_filter(user_id, {"session_id": str(session_id)}))
            .sort("created_at", DESCENDING)
            .to_list(length=safe_limit)
        )


def get_session_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> SessionRepository:
    return SessionRepository(db_manager.get_database())
