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


class VoiceRepository:
    """Privacy-first MongoDB persistence for voice_commands (zero raw audio fields)."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._guard = UserScopedRepository("voice_commands")

    async def create_command(
        self,
        *,
        user_id: UUID,
        session_id: UUID,
        transcript: str,
        detected_intent: str,
        intent_parameters: dict[str, Any],
        routing_mode: str,
        confidence: float | None,
        execution_status: str,
    ) -> dict[str, Any]:
        # Strictly insert ONLY the 10 schema-allowed keys (additionalProperties=False).
        doc = self._guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "session_id": str(session_id),
                "transcript": transcript,
                "detected_intent": detected_intent,
                "intent_parameters": dict(intent_parameters),
                "routing_mode": routing_mode,
                "confidence": float(confidence) if confidence is not None else None,
                "execution_status": execution_status,
                "created_at": _utc_now(),
            },
        )
        await self._db["voice_commands"].insert_one(doc)
        return doc

    async def list_session_commands(
        self,
        user_id: UUID,
        session_id: UUID,
        limit: int = 30,
    ) -> list[dict[str, Any]]:
        safe_limit = max(1, min(100, limit))
        return await (
            self._db["voice_commands"]
            .find(self._guard.scoped_filter(user_id, {"session_id": str(session_id)}))
            .sort("created_at", DESCENDING)
            .to_list(length=safe_limit)
        )


def get_voice_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> VoiceRepository:
    return VoiceRepository(db_manager.get_database())
