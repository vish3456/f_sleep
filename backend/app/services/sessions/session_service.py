from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.exceptions import NotFoundError, ValidationError
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.session_repository import SessionRepository, get_session_repository
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.common import ContentMode, SessionStage
from app.schemas.session import (
    CategoryAffinityItem,
    QueueItemStatus,
    SessionCompleteRequest,
    SessionCreateRequest,
    SessionDetailResponse,
    SessionEventCreateRequest,
    SessionEventResponse,
    SessionInsightsResponse,
    SessionListResponse,
    SessionQueueItemResponse,
    SessionStatus,
    SessionSummaryResponse,
    SessionUpdateRequest,
)

_EVENT_TO_QUEUE_STATUS: dict[str, str] = {
    "item_started": "playing",
    "item_completed": "played",
    "item_skipped": "skipped",
    "item_failed": "failed",
}


def _to_summary(doc: dict[str, Any], items_played_count: int = 0) -> SessionSummaryResponse:
    return SessionSummaryResponse(
        session_id=UUID(doc["_id"]),
        status=SessionStatus(doc["status"]),
        current_stage=SessionStage(doc["current_stage"]),
        started_at=doc["started_at"],
        ended_at=doc.get("ended_at"),
        configured_duration_minutes=int(doc["configured_duration_minutes"]),
        content_mode=ContentMode(doc["content_mode"]),
        items_played_count=items_played_count,
        created_at=doc["created_at"],
        updated_at=doc["updated_at"],
    )


def _to_event(doc: dict[str, Any]) -> SessionEventResponse:
    return SessionEventResponse(
        event_id=UUID(doc["_id"]),
        session_id=UUID(doc["session_id"]),
        event_type=doc["event_type"],
        event_data=dict(doc.get("event_data") or {}),
        created_at=doc["created_at"],
    )


class SessionService:
    """Orchestrates sleep session lifecycle, idempotency, queue state, and events."""

    def __init__(
        self,
        *,
        session_repo: SessionRepository,
        user_repo: UserRepository | None = None,
        content_repo: ContentRepository,
    ) -> None:
        self._session_repo = session_repo
        self._user_repo = user_repo
        self._content_repo = content_repo

    async def _build_detail(self, user_id: UUID, session_doc: dict[str, Any]) -> SessionDetailResponse:
        session_id = UUID(session_doc["_id"])
        queue_docs = await self._session_repo.list_queue(user_id, session_id)
        event_docs = await self._session_repo.list_events(user_id, session_id)

        queue_items: list[SessionQueueItemResponse] = []
        played_count = 0
        for qd in queue_docs:
            cid = UUID(qd["content_id"])
            status = QueueItemStatus(qd["status"])
            if status in {QueueItemStatus.PLAYING, QueueItemStatus.PLAYED}:
                played_count += 1
            item_doc = await self._content_repo.get_published_content_by_id(cid)
            queue_items.append(
                SessionQueueItemResponse(
                    queue_item_id=UUID(qd["_id"]),
                    content_id=cid,
                    sequence_number=int(qd["sequence_number"]),
                    status=status,
                    title=item_doc.get("title") if item_doc else None,
                    category=item_doc.get("category") if item_doc else None,
                    started_at=qd.get("started_at"),
                    completed_at=qd.get("completed_at"),
                    created_at=qd["created_at"],
                )
            )

        return SessionDetailResponse(
            session=_to_summary(session_doc, items_played_count=played_count),
            queue=queue_items,
            events=[_to_event(ed) for ed in event_docs],
        )

    async def create_session(
        self,
        user_id: UUID,
        payload: SessionCreateRequest,
        *,
        idempotency_key: str | None = None,
    ) -> SessionDetailResponse:
        cleaned_key = idempotency_key.strip()[:120] if idempotency_key and idempotency_key.strip() else None
        if cleaned_key:
            existing = await self._session_repo.find_by_idempotency_key(user_id, cleaned_key)
            if existing is not None:
                return await self._build_detail(user_id, existing)

        settings_doc = await self._user_repo.get_settings(user_id) or {}
        prefs_doc = await self._user_repo.get_preferences(user_id) or {}
        duration_minutes = payload.configured_duration_minutes or int(
            settings_doc.get("default_session_minutes", 60)
        )
        content_mode = (
            payload.content_mode.value
            if payload.content_mode is not None
            else prefs_doc.get("preferred_content_mode", "hybrid")
        )

        session_doc = await self._session_repo.create_session(
            user_id=user_id,
            configured_duration_minutes=duration_minutes,
            content_mode=content_mode,
            idempotency_key=cleaned_key,
        )
        session_id = UUID(session_doc["_id"])

        if payload.queue_content_ids:
            await self._session_repo.add_queue_items(
                user_id, session_id, payload.queue_content_ids
            )

        await self._session_repo.create_event(
            user_id=user_id,
            session_id=session_id,
            event_type="session_started",
            event_data={
                "configured_duration_minutes": duration_minutes,
                "content_mode": content_mode,
            },
        )
        return await self._build_detail(user_id, session_doc)

    async def list_sessions(self, user_id: UUID, limit: int = 20) -> SessionListResponse:
        docs = await self._session_repo.list_sessions(user_id, limit=limit)
        items: list[SessionSummaryResponse] = []
        for doc in docs:
            played_count = await self._session_repo.count_played_items(user_id, UUID(doc["_id"]))
            items.append(_to_summary(doc, items_played_count=played_count))
        return SessionListResponse(items=items, total=len(items))

    async def get_insights(self, user_id: UUID) -> SessionInsightsResponse:
        docs = await self._session_repo.list_sessions(user_id, limit=50)
        total_sessions = len(docs)
        completed_sessions = sum(1 for d in docs if d.get("status") == "completed")
        total_calm_minutes = sum(int(d.get("configured_duration_minutes", 0)) for d in docs)
        average_duration_minutes = (
            round(total_calm_minutes / total_sessions) if total_sessions > 0 else 0
        )

        mode_counts: dict[str, int] = {}
        category_counts: dict[str, int] = {}
        for doc in docs:
            mode = str(doc.get("content_mode") or "hybrid")
            mode_counts[mode] = mode_counts.get(mode, 0) + 1
            queue_docs = await self._session_repo.list_queue(user_id, UUID(doc["_id"]))
            for qd in queue_docs:
                item_doc = await self._content_repo.get_published_content_by_id(
                    UUID(qd["content_id"])
                )
                if item_doc and item_doc.get("category"):
                    cat = str(item_doc["category"]).strip().lower()
                    if cat:
                        category_counts[cat] = category_counts.get(cat, 0) + 1

        if mode_counts:
            preferred_mode = max(mode_counts.items(), key=lambda pair: pair[1])[0]
        else:
            prefs_doc = (
                await self._user_repo.get_preferences(user_id)
                if self._user_repo is not None
                else None
            ) or {}
            preferred_mode = str(prefs_doc.get("preferred_content_mode") or "hybrid")

        if not category_counts and self._user_repo is not None:
            interest_docs = await self._user_repo.get_interests(user_id)
            for idx_doc in interest_docs[:4]:
                key = str(idx_doc.get("interest_key") or "").strip().lower()
                if key:
                    category_counts[key] = 1

        total_cat = sum(category_counts.values())
        favorite_categories: list[CategoryAffinityItem] = []
        if total_cat > 0:
            for cat, count in sorted(
                category_counts.items(), key=lambda pair: (-pair[1], pair[0])
            )[:5]:
                favorite_categories.append(
                    CategoryAffinityItem(
                        category=cat,
                        count=count,
                        share=round(count / total_cat, 3),
                    )
                )

        if total_sessions == 0:
            calm_tip = (
                "Start with a 30-minute wind-down tonight and blend a gentle rain soundscape "
                "behind your first story."
            )
        elif average_duration_minutes >= 60:
            calm_tip = (
                "You gravitate toward longer evenings. Try pairing your story with a soft "
                "brown noise bed and Night Dim mode."
            )
        elif favorite_categories:
            top_cat = favorite_categories[0].category.replace("_", " ").title()
            calm_tip = (
                f"{top_cat} appears most often in your evenings. Try opening with a 2-minute "
                "4-7-8 breath before pressing play."
            )
        else:
            calm_tip = (
                "Keeping a steady 30–45 minute fade timer lets your mind unwind without "
                "reaching for your phone."
            )

        return SessionInsightsResponse(
            total_sessions=total_sessions,
            completed_sessions=completed_sessions,
            total_calm_minutes=total_calm_minutes,
            average_duration_minutes=average_duration_minutes,
            preferred_content_mode=preferred_mode,
            favorite_categories=favorite_categories,
            calm_tip=calm_tip,
        )

    async def get_session_detail(self, user_id: UUID, session_id: UUID) -> SessionDetailResponse:
        doc = await self._session_repo.get_session(user_id, session_id)
        if doc is None:
            raise NotFoundError("Sleep session not found.")
        return await self._build_detail(user_id, doc)

    async def update_session(
        self,
        user_id: UUID,
        session_id: UUID,
        payload: SessionUpdateRequest,
    ) -> SessionDetailResponse:
        doc = await self._session_repo.get_session(user_id, session_id)
        if doc is None:
            raise NotFoundError("Sleep session not found.")
        if doc["status"] in {"completed", "stopped"}:
            raise ValidationError("Completed or stopped sessions cannot be modified.")

        if payload.status in {SessionStatus.COMPLETED, SessionStatus.STOPPED}:
            raise ValidationError("Use POST /sessions/{session_id}/complete to finish a session.")

        updates: dict[str, Any] = {}
        if payload.configured_duration_minutes is not None:
            updates["configured_duration_minutes"] = int(payload.configured_duration_minutes)
        if payload.current_stage is not None:
            updates["current_stage"] = payload.current_stage.value
        if payload.status is not None:
            updates["status"] = payload.status.value

        if updates:
            updated = await self._session_repo.update_session(user_id, session_id, updates)
            assert updated is not None
            event_type = "stage_changed" if "current_stage" in updates else "timer_updated"
            await self._session_repo.create_event(
                user_id=user_id,
                session_id=session_id,
                event_type=event_type,
                event_data=updates,
            )
            doc = updated

        return await self._build_detail(user_id, doc)

    async def complete_session(
        self,
        user_id: UUID,
        session_id: UUID,
        payload: SessionCompleteRequest,
    ) -> SessionDetailResponse:
        doc = await self._session_repo.get_session(user_id, session_id)
        if doc is None:
            raise NotFoundError("Sleep session not found.")
        if doc["status"] in {"completed", "stopped"}:
            return await self._build_detail(user_id, doc)

        updated = await self._session_repo.complete_session(
            user_id, session_id, payload.completion_status
        )
        assert updated is not None
        await self._session_repo.create_event(
            user_id=user_id,
            session_id=session_id,
            event_type=f"session_{payload.completion_status}",
            event_data={"reason": payload.reason or "timer_elapsed"},
        )
        return await self._build_detail(user_id, updated)

    async def record_event(
        self,
        user_id: UUID,
        session_id: UUID,
        payload: SessionEventCreateRequest,
    ) -> SessionEventResponse:
        doc = await self._session_repo.get_session(user_id, session_id)
        if doc is None:
            raise NotFoundError("Sleep session not found.")

        event_data = dict(payload.event_data)
        if payload.content_id is not None:
            event_data["content_id"] = str(payload.content_id)
            mapped_status = _EVENT_TO_QUEUE_STATUS.get(payload.event_type.strip().lower())
            if mapped_status is not None:
                await self._session_repo.upsert_queue_item_status(
                    user_id=user_id,
                    session_id=session_id,
                    content_id=payload.content_id,
                    status=mapped_status,
                )

        event_doc = await self._session_repo.create_event(
            user_id=user_id,
            session_id=session_id,
            event_type=payload.event_type.strip(),
            event_data=event_data,
        )
        return _to_event(event_doc)


def get_session_service(
    session_repo: SessionRepository = Depends(get_session_repository),
    user_repo: UserRepository = Depends(get_user_repository),
    content_repo: ContentRepository = Depends(get_content_repository),
) -> SessionService:
    return SessionService(
        session_repo=session_repo,
        user_repo=user_repo,
        content_repo=content_repo,
    )
