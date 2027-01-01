from datetime import datetime
from enum import Enum
from typing import Any, Literal
from uuid import UUID

from pydantic import BaseModel, Field

from app.schemas.common import ContentMode, SessionStage


class SessionStatus(str, Enum):
    ACTIVE = "active"
    COMPLETED = "completed"
    STOPPED = "stopped"
    INTERRUPTED = "interrupted"


class QueueItemStatus(str, Enum):
    QUEUED = "queued"
    PLAYING = "playing"
    PLAYED = "played"
    SKIPPED = "skipped"
    FAILED = "failed"


class SessionCreateRequest(BaseModel):
    configured_duration_minutes: int | None = Field(default=None, ge=5, le=240)
    content_mode: ContentMode | None = None
    queue_content_ids: list[UUID] = Field(default_factory=list, max_length=25)


class SessionUpdateRequest(BaseModel):
    configured_duration_minutes: int | None = Field(default=None, ge=5, le=240)
    current_stage: SessionStage | None = None
    status: SessionStatus | None = None


class SessionCompleteRequest(BaseModel):
    completion_status: Literal["completed", "stopped"] = "completed"
    reason: str | None = Field(default=None, max_length=120)


class SessionEventCreateRequest(BaseModel):
    event_type: str = Field(min_length=1, max_length=64)
    event_data: dict[str, Any] = Field(default_factory=dict)
    content_id: UUID | None = None


class SessionQueueItemResponse(BaseModel):
    queue_item_id: UUID
    content_id: UUID
    sequence_number: int
    status: QueueItemStatus
    title: str | None = None
    category: str | None = None
    started_at: datetime | None = None
    completed_at: datetime | None = None
    created_at: datetime


class SessionEventResponse(BaseModel):
    event_id: UUID
    session_id: UUID
    event_type: str
    event_data: dict[str, Any] = Field(default_factory=dict)
    created_at: datetime


class SessionSummaryResponse(BaseModel):
    session_id: UUID
    status: SessionStatus
    current_stage: SessionStage
    started_at: datetime
    ended_at: datetime | None = None
    configured_duration_minutes: int
    content_mode: ContentMode
    items_played_count: int = 0
    created_at: datetime
    updated_at: datetime


class SessionDetailResponse(BaseModel):
    session: SessionSummaryResponse
    queue: list[SessionQueueItemResponse] = Field(default_factory=list)
    events: list[SessionEventResponse] = Field(default_factory=list)


class SessionListResponse(BaseModel):
    items: list[SessionSummaryResponse]
    total: int


class CategoryAffinityItem(BaseModel):
    category: str
    count: int
    share: float = Field(ge=0.0, le=1.0)


class SessionInsightsResponse(BaseModel):
    total_sessions: int = 0
    completed_sessions: int = 0
    total_calm_minutes: int = 0
    average_duration_minutes: int = 0
    preferred_content_mode: str = "hybrid"
    favorite_categories: list[CategoryAffinityItem] = Field(default_factory=list)
    calm_tip: str
    disclaimer: str = (
        "Evening rhythm summaries reflect your SleepFlow listening habits only "
        "and are not medical or sleep-quality measurements."
    )
