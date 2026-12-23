"""Owner-scoped MongoDB repository for automation_preferences and automation_events."""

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


class AutomationRepository:
    """Manages Exhausted Mode / Automation preferences and audit events per user."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._prefs_guard = UserScopedRepository("automation_preferences")
        self._events_guard = UserScopedRepository("automation_events")

    async def get_or_create_preferences(self, user_id: UUID) -> dict[str, Any]:
        existing = await self._db["automation_preferences"].find_one(
            self._prefs_guard.scoped_filter(user_id)
        )
        if existing is not None:
            return existing

        now = _utc_now()
        doc = self._prefs_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "exhausted_mode_enabled": False,
                "automation_mode": "smart_hybrid",
                "preferred_provider": "youtube",
                "auto_handoff_youtube": True,
                "max_video_duration_minutes": 45,
                "allow_native_fallback": True,
                "created_at": now,
                "updated_at": now,
            },
        )
        await self._db["automation_preferences"].insert_one(doc)
        return doc

    async def update_preferences(
        self, user_id: UUID, updates: dict[str, Any]
    ) -> dict[str, Any]:
        current = await self.get_or_create_preferences(user_id)
        now = _utc_now()
        clean = {k: v for k, v in updates.items() if v is not None}
        clean["updated_at"] = now
        await self._db["automation_preferences"].update_one(
            self._prefs_guard.scoped_filter(user_id, {"_id": current["_id"]}),
            {"$set": clean},
        )
        return {**current, **clean}

    async def record_event(
        self,
        *,
        user_id: UUID,
        automation_mode: str,
        trigger: str,
        status: str,
        search_query: str | None = None,
        selected_provider: str | None = None,
        selected_content_id: str | None = None,
        selected_title: str | None = None,
        handoff_url: str | None = None,
        reason: str | None = None,
        session_id: UUID | None = None,
        metadata: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        now = _utc_now()
        doc = self._events_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "session_id": str(session_id) if session_id else None,
                "automation_mode": automation_mode,
                "trigger": trigger[:64],
                "search_query": search_query,
                "selected_provider": selected_provider,
                "selected_content_id": selected_content_id,
                "selected_title": selected_title,
                "handoff_url": handoff_url,
                "status": status,
                "reason": reason,
                "metadata": dict(metadata or {}),
                "created_at": now,
            },
        )
        await self._db["automation_events"].insert_one(doc)
        return doc

    async def list_events(self, user_id: UUID, limit: int = 20) -> list[dict[str, Any]]:
        safe_limit = max(1, min(100, limit))
        return await (
            self._db["automation_events"]
            .find(self._events_guard.scoped_filter(user_id))
            .sort("created_at", DESCENDING)
            .to_list(length=safe_limit)
        )

    async def get_recent_picked_content_ids(
        self, user_id: UUID, limit: int = 15
    ) -> set[str]:
        events = await self.list_events(user_id, limit=limit)
        picked: set[str] = set()
        for evt in events:
            cid = evt.get("selected_content_id")
            if isinstance(cid, str) and cid and evt.get("status") in {
                "handed_off",
                "executed",
                "planned",
            }:
                picked.add(cid)
        return picked


def get_automation_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> AutomationRepository:
    return AutomationRepository(db_manager.get_database())
