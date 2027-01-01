from uuid import UUID

from fastapi import APIRouter, Depends, Query, Response

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.content import (
    ContentDetailResponse,
    ContentGenerateRequest,
    ContentGenerateResponse,
    ContentListResponse,
    ContentSearchRequest,
)
from app.schemas.shared_content import (
    SavedContentCreateRequest,
    SavedContentDeleteResponse,
    SavedContentItemResponse,
    SavedContentListResponse,
    SavedContentUpdateRequest,
    SharedContentCreateRequest,
)
from app.schemas.video import (
    StoryVideoGenerateRequest,
    StoryVideoListResponse,
    StoryVideoResponse,
)
from app.services.content.shared_content_service import (
    SharedContentService,
    get_shared_content_service,
)
from app.services.generation.generation_service import (
    GenerationService,
    get_generation_service,
)
from app.services.video.video_service import (
    StoryVideoService,
    get_story_video_service,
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


# Register static /shared and /saved routes BEFORE /{content_id} so UUID path parsing never collides.
@router.post("/shared", response_model=SavedContentItemResponse, status_code=201)
async def ingest_shared_content(
    payload: SharedContentCreateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SharedContentService = Depends(get_shared_content_service),
) -> SavedContentItemResponse:
    return await service.ingest_shared(current_user.user_id, payload)


@router.get("/saved", response_model=SavedContentListResponse)
async def list_saved_content(
    provider: str | None = Query(default=None),
    category: str | None = Query(default=None),
    limit: int = Query(default=50, ge=1, le=100),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SharedContentService = Depends(get_shared_content_service),
) -> SavedContentListResponse:
    return await service.list_saved(
        current_user.user_id, provider=provider, category=category, limit=limit
    )


@router.post("/saved", response_model=SavedContentItemResponse, status_code=201)
async def save_content_item(
    payload: SavedContentCreateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SharedContentService = Depends(get_shared_content_service),
) -> SavedContentItemResponse:
    return await service.save_item(current_user.user_id, payload)


@router.patch("/saved/{saved_id}", response_model=SavedContentItemResponse)
async def update_saved_content(
    saved_id: UUID,
    payload: SavedContentUpdateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SharedContentService = Depends(get_shared_content_service),
) -> SavedContentItemResponse:
    return await service.update_saved(current_user.user_id, saved_id, payload)


@router.delete("/saved/{saved_id}", response_model=SavedContentDeleteResponse)
async def delete_saved_content(
    saved_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SharedContentService = Depends(get_shared_content_service),
) -> SavedContentDeleteResponse:
    return await service.delete_saved(current_user.user_id, saved_id)


# Register static /videos route BEFORE /{content_id} so UUID parsing never collides.
@router.get("/videos", response_model=StoryVideoListResponse)
async def list_story_videos(
    limit: int = Query(default=20, ge=1, le=100),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: StoryVideoService = Depends(get_story_video_service),
) -> StoryVideoListResponse:
    return await service.list_videos(current_user.user_id, limit=limit)


@router.post("/{content_id}/video", response_model=StoryVideoResponse)
async def generate_story_video(
    content_id: UUID,
    payload: StoryVideoGenerateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: StoryVideoService = Depends(get_story_video_service),
) -> StoryVideoResponse:
    return await service.generate_or_get_video(current_user.user_id, content_id, payload)


@router.get("/{content_id}/video", response_model=StoryVideoResponse)
async def get_story_video(
    content_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: StoryVideoService = Depends(get_story_video_service),
) -> StoryVideoResponse:
    return await service.get_video(current_user.user_id, content_id)


@router.get("/{content_id}/video/scenes/{chunk_index}/image")
async def get_story_video_scene_image(
    content_id: UUID,
    chunk_index: int,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: StoryVideoService = Depends(get_story_video_service),
) -> Response:
    data, media_type = await service.get_scene_image(current_user.user_id, content_id, chunk_index)
    return Response(content=data, media_type=media_type)


@router.get("/{content_id}/video/stream")
async def stream_story_video(
    content_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: StoryVideoService = Depends(get_story_video_service),
) -> Response:
    data, media_type = await service.stream_cloud_video(current_user.user_id, content_id)
    return Response(content=data, media_type=media_type)


@router.get("/{content_id}", response_model=ContentDetailResponse)
async def get_content_detail(
    content_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: GenerationService = Depends(get_generation_service),
) -> ContentDetailResponse:
    return await service.get_content_detail(content_id)
