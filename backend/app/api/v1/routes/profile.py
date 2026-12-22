from fastapi import APIRouter, Depends

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.profile import (
    AccountDeletionResponse,
    InterestsResponse,
    InterestUpdateRequest,
    InterestUpdateResponse,
    ProfileResponse,
    ProfileUpdateRequest,
)
from app.services.personalization.profile_service import (
    ProfileService,
    get_profile_service,
)

router = APIRouter()


@router.get("", response_model=ProfileResponse)
async def get_profile(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: ProfileService = Depends(get_profile_service),
) -> ProfileResponse:
    return await service.get_profile(current_user.user_id)


@router.patch("", response_model=ProfileResponse)
async def update_profile(
    payload: ProfileUpdateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: ProfileService = Depends(get_profile_service),
) -> ProfileResponse:
    return await service.update_profile(current_user.user_id, payload)


@router.delete("", response_model=AccountDeletionResponse)
async def delete_profile(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: ProfileService = Depends(get_profile_service),
) -> AccountDeletionResponse:
    return await service.delete_account(current_user.user_id)


@router.get("/interests", response_model=InterestsResponse)
async def get_interests(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: ProfileService = Depends(get_profile_service),
) -> InterestsResponse:
    return await service.get_interests(current_user.user_id)


@router.post("/interests", response_model=InterestUpdateResponse)
async def save_interests(
    payload: InterestUpdateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: ProfileService = Depends(get_profile_service),
) -> InterestUpdateResponse:
    return await service.replace_interests(current_user.user_id, payload.interests)
