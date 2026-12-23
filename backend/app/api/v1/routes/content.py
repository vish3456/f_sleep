from uuid import UUID

from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.content import (
    ContentDetailResponse,
    ContentGenerateRequest,
    ContentGenerateResponse,
    ContentListResponse,
    ContentSearchRequest,
)
from app.services.generation.generation_service import (
    GenerationService,
    get_generation_service,
)

router = APIRouter()


@router.post("/generate", response_model=ContentGenerateResponse)
async def generate_content(
    payload: ContentGenerateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: GenerationService = Depends(get_generation_service),
) -> ContentGenerateResponse:
    return await service.generate_content(current_user.user_id, payload)


@router.get("", response_model=ContentListResponse)
async def list_content(
    category: str | None = Query(default=None),
    content_type: str | None = Query(default=None),
    limit: int = Query(default=20, ge=1, le=50),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: GenerationService = Depends(get_generation_service),
) -> ContentListResponse:
    return await service.list_content(
        category=category,
        content_type=content_type,
        limit=limit,
    )


@router.post("/search", response_model=ContentListResponse)
async def search_content(
    payload: ContentSearchRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: GenerationService = Depends(get_generation_service),
) -> ContentListResponse:
    return await service.search_content(payload)


@router.get("/{content_id}", response_model=ContentDetailResponse)
async def get_content_detail(
    content_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: GenerationService = Depends(get_generation_service),
) -> ContentDetailResponse:
    return await service.get_content_detail(content_id)
