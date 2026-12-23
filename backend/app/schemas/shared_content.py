from datetime import datetime
from enum import Enum
from typing import Any
from uuid import UUID

from pydantic import BaseModel, Field, model_validator

from app.schemas.common import ContentCategory


class BedtimeSuitability(str, Enum):
    HIGH = "high"
    MEDIUM = "medium"
    LOW = "low"


class PlaybackCapability(str, Enum):
    NATIVE_AUDIO = "native_audio"
    EXTERNAL_HANDOFF = "external_handoff"
    READ_ALOUD = "read_aloud"


class SharedContentCreateRequest(BaseModel):
    shared_text: str | None = Field(default=None, max_length=4000)
    url: str | None = Field(default=None, max_length=2000)
    title: str | None = Field(default=None, max_length=240)
    influence_recommendations: bool = False

    @model_validator(mode="after")
    def require_url_or_text(self) -> "SharedContentCreateRequest":
        has_url = bool(self.url and self.url.strip())
        has_text = bool(self.shared_text and self.shared_text.strip())
        if not has_url and not has_text:
            raise ValueError("Either url or shared_text must be provided.")
        return self


class SavedContentCreateRequest(BaseModel):
    content_id: UUID | None = None
    title: str | None = Field(default=None, max_length=240)
    url: str | None = Field(default=None, max_length=2000)
    shared_text: str | None = Field(default=None, max_length=4000)
    category: ContentCategory | None = None
    topics: list[str] = Field(default_factory=list, max_length=10)
    influence_recommendations: bool = False

    @model_validator(mode="after")
    def require_source(self) -> "SavedContentCreateRequest":
        if self.content_id is None:
            has_url = bool(self.url and self.url.strip())
            has_text = bool(self.shared_text and self.shared_text.strip())
            has_title = bool(self.title and self.title.strip())
            if not (has_url or has_text or has_title):
                raise ValueError("Provide content_id, url, shared_text, or title.")
        return self


class SavedContentUpdateRequest(BaseModel):
    title: str | None = Field(default=None, min_length=1, max_length=240)
    category: ContentCategory | None = None
    topics: list[str] | None = Field(default=None, max_length=10)
    influence_recommendations: bool | None = None
    user_confirmed_topics: bool | None = None


class SavedContentItemResponse(BaseModel):
    saved_id: UUID
    provider: str
    provider_content_id: str | None = None
    external_url: str | None = None
    title: str
    description: str | None = None
    creator: str | None = None
    thumbnail_url: str | None = None
    content_type: str
    category: str
    topics: list[str] = Field(default_factory=list)
    language: str = "en"
    duration_seconds: int | None = None
    bedtime_suitability: BedtimeSuitability = BedtimeSuitability.MEDIUM
    suitability_note: str | None = None
    playback_capability: PlaybackCapability = PlaybackCapability.EXTERNAL_HANDOFF
    influence_recommendations: bool = False
    user_confirmed_topics: bool = False
    is_duplicate: bool = False
    metadata_accessible: bool = True
    provider_metadata: dict[str, Any] = Field(default_factory=dict)
    created_at: datetime
    updated_at: datetime


class SavedContentListResponse(BaseModel):
    items: list[SavedContentItemResponse]
    total: int


class SavedContentDeleteResponse(BaseModel):
    deleted: bool = True
    saved_id: UUID
