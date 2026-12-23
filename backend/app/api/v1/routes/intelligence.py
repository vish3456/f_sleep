from fastapi import APIRouter, Depends

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.intelligence import (
    AnalyzeContentRequest,
    AnalyzeContentResponse,
    IntelligenceFeedbackRequest,
    InterestProfileItemResponse,
    InterestProfilePatchRequest,
    InterestProfileResetResponse,
    UserInterestProfileResponse,
)
from app.services.intelligence.intelligence_service import (
    IntelligenceService,
    get_intelligence_service,
)

router = APIRouter()


@router.post("/analyze", response_model=AnalyzeContentResponse)
async def analyze_content(
    payload: AnalyzeContentRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> AnalyzeContentResponse:
    return await service.analyze_content(payload)


@router.get("/interests", response_model=UserInterestProfileResponse)
async def get_interest_profile(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> UserInterestProfileResponse:
    return await service.get_interest_profile(current_user.user_id)


@router.patch("/interests/{topic}", response_model=InterestProfileItemResponse)
async def patch_interest_topic(
    topic: str,
    payload: InterestProfilePatchRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> InterestProfileItemResponse:
    return await service.patch_topic(current_user.user_id, topic, payload)


@router.post("/feedback", response_model=InterestProfileItemResponse, status_code=201)
async def record_intelligence_feedback(
    payload: IntelligenceFeedbackRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> InterestProfileItemResponse:
    return await service.record_feedback(current_user.user_id, payload)


@router.delete("/interests", response_model=InterestProfileResetResponse)
async def reset_interest_profile(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> InterestProfileResetResponse:
    return await service.reset_profile(current_user.user_id)
