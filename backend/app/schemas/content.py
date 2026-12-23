from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator

from app.schemas.common import (
    ContentCategory,
    ContentIntensity,
    NarrationStyle,
    SessionStage,
    normalize_language_code,
)


class ContentType(str, Enum):
    STORY = "story"
    FACT = "fact"
    PODCAST = "podcast"
    MEDITATION = "meditation"
    ARTICLE = "article"


class ContentGenerateRequest(BaseModel):
    topic: str | None = Field(default=None, max_length=160)
    category: ContentCategory | None = None
    content_type: ContentType = ContentType.STORY
    language_code: str | None = Field(default=None, min_length=2, max_length=10)
    target_duration_minutes: int | None = Field(default=None, ge=2, le=60)
    narration_style: NarrationStyle | None = None
    session_stage: SessionStage = SessionStage.BEGINNING
    allow_cache: bool = True
    exclude_content_ids: list[UUID] = Field(default_factory=list, max_length=50)
    exclude_titles: list[str] = Field(default_factory=list, max_length=50)

    @field_validator("language_code")
    @classmethod
    def clean_language_code(cls, value: str | None) -> str | None:
        return normalize_language_code(value)


class ContentChunkResponse(BaseModel):
    chunk_index: int
    chunk_text: str
    audio_storage_key: str | None = None
    safety_status: str = "approved"


class ContentItemResponse(BaseModel):
    content_id: UUID
    title: str
    description: str | None = None
    category: str
    content_type: str
    source_type: str
    duration_seconds: int | None = None
    language_code: str = "en"
    narration_style: str | None = None
    intensity_level: str = "low"
    session_stage_fit: list[str] = Field(default_factory=list)
    source_name: str | None = None
    source_url: str | None = None
    attribution: str | None = None
    generation_model: str | None = None
    is_published: bool = True
    created_at: datetime


class ContentDetailResponse(BaseModel):
    content: ContentItemResponse
    chunks: list[ContentChunkResponse]
    full_text: str


class ContentGenerateResponse(BaseModel):
    job_id: UUID | None = None
    cache_hit: bool = False
    provider: str
    model_name: str
    latency_ms: int = 0
    content: ContentItemResponse
    chunks: list[ContentChunkResponse]


class ContentListResponse(BaseModel):
    items: list[ContentItemResponse]
    total: int


class ContentSearchRequest(BaseModel):
    query: str | None = Field(default=None, max_length=120)
    category: ContentCategory | None = None
    content_type: ContentType | None = None
    intensity_level: ContentIntensity | None = None
    max_duration_seconds: int | None = Field(default=None, ge=30, le=14400)
    limit: int = Field(default=20, ge=1, le=50)
