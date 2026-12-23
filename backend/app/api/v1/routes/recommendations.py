from uuid import UUID

from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.common import ContentMode, SessionStage
from app.schemas.recommendation import (
    RecommendationQueueResponse,
    RecommendationRequest,
    RecommendedItemResponse,
)
from app.services.recommendation.recommendation_service import (
    RecommendationService,
    get_recommendation_service,
)

router = APIRouter()


@router.get("", response_model=RecommendationQueueResponse)
async def list_recommendations(
    session_stage: SessionStage = Query(default=SessionStage.BEGINNING),
    content_mode: ContentMode | None = Query(default=None),
    limit: int = Query(default=5, ge=1, le=20),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: RecommendationService = Depends(get_recommendation_service),
) -> RecommendationQueueResponse:
    return await service.build_queue(
        current_user.user_id,
        RecommendationRequest(
            session_stage=session_stage,
            content_mode=content_mode,
            limit=limit,
            include_chunks=True,
        ),
    )


@router.post("", response_model=RecommendationQueueResponse)
async def build_recommendations(
    payload: RecommendationRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: RecommendationService = Depends(get_recommendation_service),
) -> RecommendationQueueResponse:
    return await service.build_queue(current_user.user_id, payload)


@router.get("/next", response_model=RecommendedItemResponse)
async def get_next_recommendation(
    session_stage: SessionStage = Query(default=SessionStage.BEGINNING),
    content_mode: ContentMode | None = Query(default=None),
    exclude_content_ids: list[UUID] = Query(default=[]),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: RecommendationService = Depends(get_recommendation_service),
) -> RecommendedItemResponse:
    return await service.get_next(
        current_user.user_id,
        session_stage=session_stage,
        content_mode=content_mode,
        exclude_content_ids=exclude_content_ids,
    )
