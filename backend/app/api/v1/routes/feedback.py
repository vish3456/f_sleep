from fastapi import APIRouter, Depends, Query, status

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.feedback import (
    FeedbackCreateRequest,
    FeedbackListResponse,
    FeedbackResponse,
)
from app.services.personalization.feedback_service import (
    FeedbackService,
    get_feedback_service,
)

router = APIRouter()


@router.post("", response_model=FeedbackResponse, status_code=status.HTTP_201_CREATED)
async def submit_feedback(
    payload: FeedbackCreateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: FeedbackService = Depends(get_feedback_service),
) -> FeedbackResponse:
    return await service.record_feedback(current_user.user_id, payload)


@router.get("", response_model=FeedbackListResponse)
async def list_feedback(
    limit: int = Query(default=50, ge=1, le=100),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: FeedbackService = Depends(get_feedback_service),
) -> FeedbackListResponse:
    return await service.list_feedback(current_user.user_id, limit=limit)
