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


class IntelligenceRepository:
    """Owner-scoped signals & interest profiles + shared 768-dim content embeddings."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._signals_guard = UserScopedRepository("user_content_signals")
        self._profiles_guard = UserScopedRepository("user_interest_profiles")

    async def record_signal(
        self,
        *,
        user_id: UUID,
        provider: str,
        signal_type: str,
        signal_strength: float,
        consent_context: str,
        content_id: UUID | None = None,
        topic: str | None = None,
        category: str | None = None,
    ) -> dict[str, Any]:
        now = _utc_now()
        doc = self._signals_guard.stamp_owner(
            user_id,
            {
                "_id": str(uuid4()),
                "provider": provider,
                "content_id": str(content_id) if content_id else None,
                "topic": topic,
                "category": category,
                "signal_type": signal_type,
                "signal_strength": float(max(-1.0, min(1.0, signal_strength))),
                "consent_context": consent_context,
                "observed_at": now,
                "created_at": now,
            },
        )
        await self._db["user_content_signals"].insert_one(doc)
        return doc

    async def list_signals(self, user_id: UUID, limit: int = 25) -> list[dict[str, Any]]:
        safe_limit = max(1, min(100, limit))
        return await (
            self._db["user_content_signals"]
            .find(self._signals_guard.scoped_filter(user_id))
            .sort("observed_at", DESCENDING)
            .to_list(length=safe_limit)
        )

    async def get_profile(self, user_id: UUID, topic: str) -> dict[str, Any] | None:
        return await self._db["user_interest_profiles"].find_one(
            self._profiles_guard.scoped_filter(user_id, {"topic": topic.strip().lower()})
        )

    async def list_profiles(self, user_id: UUID, limit: int = 100) -> list[dict[str, Any]]:
        return await (
            self._db["user_interest_profiles"]
            .find(self._profiles_guard.scoped_filter(user_id))
            .sort("score", DESCENDING)
            .to_list(length=max(1, min(200, limit)))
        )

    async def upsert_profile(
        self,
        *,
        user_id: UUID,
        topic: str,
        category: str | None,
        score: float,
        confidence: float,
        source: str,
        horizon: str,
        is_avoided: bool,
        signal_count: int,
    ) -> dict[str, Any]:
        normalized_topic = topic.strip().lower()[:64]
        now = _utc_now()
        existing = await self.get_profile(user_id, normalized_topic)
        if existing is None:
            doc = self._profiles_guard.stamp_owner(
                user_id,
                {
                    "_id": str(uuid4()),
                    "topic": normalized_topic,
                    "category": category,
                    "score": round(max(0.0, min(1.0, float(score))), 3),
                    "confidence": round(max(0.0, min(1.0, float(confidence))), 3),
                    "source": source,
                    "horizon": horizon,
                    "is_avoided": bool(is_avoided),
                    "signal_count": max(0, int(signal_count)),
                    "created_at": now,
                    "updated_at": now,
                },
            )
            await self._db["user_interest_profiles"].insert_one(doc)
            return doc

        updates = {
            "category": category if category is not None else existing.get("category"),
            "score": round(max(0.0, min(1.0, float(score))), 3),
            "confidence": round(max(0.0, min(1.0, float(confidence))), 3),
            "source": source,
            "horizon": horizon,
            "is_avoided": bool(is_avoided),
            "signal_count": max(0, int(signal_count)),
            "updated_at": now,
        }
        await self._db["user_interest_profiles"].update_one(
            self._profiles_guard.scoped_filter(user_id, {"_id": existing["_id"]}),
            {"$set": updates},
        )
        return {**existing, **updates}

    async def reset_user_intelligence(self, user_id: UUID) -> tuple[int, int]:
        p_res = await self._db["user_interest_profiles"].delete_many(
            self._profiles_guard.scoped_filter(user_id)
        )
        s_res = await self._db["user_content_signals"].delete_many(
            self._signals_guard.scoped_filter(user_id)
        )
        removed_p = int(p_res.deleted_count) if hasattr(p_res, "deleted_count") else int(p_res)
        removed_s = int(s_res.deleted_count) if hasattr(s_res, "deleted_count") else int(s_res)
        return removed_p, removed_s

    async def get_embedding(self, content_id: str, model_name: str) -> list[float] | None:
        doc = await self._db["content_embeddings"].find_one(
            {"content_id": content_id, "model_name": model_name}
        )
        if doc and isinstance(doc.get("embedding"), list):
            return [float(v) for v in doc["embedding"]]
        return None

    async def upsert_embedding(
        self, content_id: str, model_name: str, embedding: list[float]
    ) -> None:
        existing = await self._db["content_embeddings"].find_one(
            {"content_id": content_id, "model_name": model_name}
        )
        if existing is None:
            await self._db["content_embeddings"].insert_one(
                {
                    "_id": str(uuid4()),
                    "content_id": content_id,
                    "model_name": model_name,
                    "embedding": embedding,
                    "created_at": _utc_now(),
                }
            )


def get_intelligence_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> IntelligenceRepository:
    return IntelligenceRepository(db_manager.get_database())
