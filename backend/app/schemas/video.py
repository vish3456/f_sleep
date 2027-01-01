"""Pydantic v2 contracts for story-based video generation (/api/v1/content/{id}/video)."""

from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field


class VideoRenderMode(str, Enum):
    AUTO = "auto"
    AMBIENT_CINEMA = "ambient_cinema"
    VEO_CLIP = "veo_clip"


class VideoAspectRatio(str, Enum):
    LANDSCAPE = "16:9"
    PORTRAIT = "9:16"


class StoryVideoSceneResponse(BaseModel):
    chunk_index: int = Field(ge=0)
    scene_title: str
    caption: str
    visual_prompt: str
    atmosphere: str
    palette: list[str]
    motion_style: str
    duration_seconds: int = Field(ge=1)
    image_url: str | None = None


class StoryVideoGenerateRequest(BaseModel):
    render_mode: VideoRenderMode = VideoRenderMode.AUTO
    aspect_ratio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE
    force_regenerate: bool = False


class StoryVideoResponse(BaseModel):
    video_id: UUID
    content_id: UUID
    title: str
    language_code: str
    provider: str
    model_name: str
    render_mode: str
    status: str  # ready | rendering | failed
    aspect_ratio: str
    total_duration_seconds: int = Field(ge=1)
    video_url: str | None = None
    stream_url: str | None = None
    scenes: list[StoryVideoSceneResponse]
    disclosure: str | None = None
    created_at: datetime
    updated_at: datetime


class StoryVideoListResponse(BaseModel):
    items: list[StoryVideoResponse]
    total: int
