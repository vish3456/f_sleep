from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.intelligence import (
    AnalyzeContentRequest,
    AnalyzeContentResponse,
    BedtimeReasonRequest,
    BedtimeReasonResponse,
    ConstellationResponse,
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


@router.get("/constellation", response_model=ConstellationResponse)
async def get_interest_constellation(
    source_topic: str | None = Query(default=None, max_length=64),
    target_topic: str | None = Query(default=None, max_length=64),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> ConstellationResponse:
    return await service.get_constellation(
        current_user.user_id,
        source_topic=source_topic,
        target_topic=target_topic,
    )


@router.post("/reason-night", response_model=BedtimeReasonResponse)
async def reason_bedtime_plan(
    payload: BedtimeReasonRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntelligenceService = Depends(get_intelligence_service),
) -> BedtimeReasonResponse:
    return await service.reason_night(current_user.user_id, payload)
