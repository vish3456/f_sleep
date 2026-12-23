from typing import Any
from uuid import UUID

from fastapi import Depends

from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.feedback_repository import FeedbackRepository, get_feedback_repository
from app.schemas.feedback import (
    FeedbackCreateRequest,
    FeedbackListResponse,
    FeedbackResponse,
    FeedbackType,
)

_FEEDBACK_DELTAS: dict[FeedbackType, float] = {
    FeedbackType.LIKE: 0.08,
    FeedbackType.DISLIKE: -0.12,
    FeedbackType.SKIP: -0.04,
}


def _to_feedback_response(
    doc: dict[str, Any],
    *,
    updated_interest_key: str | None = None,
    updated_preference_score: float | None = None,
) -> FeedbackResponse:
    return FeedbackResponse(
        feedback_id=UUID(doc["_id"]),
        content_id=UUID(doc["content_id"]) if doc.get("content_id") else None,
        session_id=UUID(doc["session_id"]) if doc.get("session_id") else None,
        feedback_type=FeedbackType(doc["feedback_type"]),
        rating=doc.get("rating"),
        note=doc.get("note"),
        updated_interest_key=updated_interest_key,
        updated_preference_score=updated_preference_score,
        created_at=doc["created_at"],
    )


class FeedbackService:
    """Persists user feedback and evolves user_interests preference scores."""

    def __init__(
        self,
        *,
        feedback_repo: FeedbackRepository,
        content_repo: ContentRepository,
    ) -> None:
        self._feedback_repo = feedback_repo
        self._content_repo = content_repo

    async def record_feedback(
        self,
        user_id: UUID,
        payload: FeedbackCreateRequest,
    ) -> FeedbackResponse:
        doc = await self._feedback_repo.create_feedback(
            user_id=user_id,
            content_id=payload.content_id,
            session_id=payload.session_id,
            feedback_type=payload.feedback_type.value,
            rating=payload.rating,
            note=payload.note,
        )

        updated_key: str | None = None
        updated_score: float | None = None
        if payload.content_id is not None:
            item_doc = await self._content_repo.get_published_content_by_id(payload.content_id)
            if item_doc is not None and item_doc.get("category"):
                updated_key = str(item_doc["category"])
                if payload.feedback_type == FeedbackType.RATING:
                    updated_score = await self._feedback_repo.adjust_interest_score(
                        user_id=user_id,
                        interest_key=updated_key,
                        rating_value=payload.rating,
                    )
                else:
                    updated_score = await self._feedback_repo.adjust_interest_score(
                        user_id=user_id,
                        interest_key=updated_key,
                        delta=_FEEDBACK_DELTAS[payload.feedback_type],
                    )

        return _to_feedback_response(
            doc,
            updated_interest_key=updated_key,
            updated_preference_score=updated_score,
        )

    async def list_feedback(self, user_id: UUID, *, limit: int = 50) -> FeedbackListResponse:
        docs = await self._feedback_repo.list_user_feedback(user_id, limit=limit)
        items = [_to_feedback_response(doc) for doc in docs]
        return FeedbackListResponse(items=items, total=len(items))


def get_feedback_service(
    feedback_repo: FeedbackRepository = Depends(get_feedback_repository),
    content_repo: ContentRepository = Depends(get_content_repository),
) -> FeedbackService:
    return FeedbackService(feedback_repo=feedback_repo, content_repo=content_repo)
