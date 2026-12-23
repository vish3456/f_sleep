"""Pydantic v2 contracts for Universal Phase 6 — Exhausted Mode & Automation Engine."""

from datetime import datetime
from enum import Enum
from typing import Any
from uuid import UUID

from pydantic import BaseModel, Field


class AutomationMode(str, Enum):
    ASSISTED = "assisted"
    AUTOMATIC = "automatic"
    SMART_HYBRID = "smart_hybrid"


class AutomationPreferredProvider(str, Enum):
    YOUTUBE = "youtube"
    SLEEPFLOW = "sleepflow"
    HYBRID = "hybrid"


class AutomationPreferencesResponse(BaseModel):
    exhausted_mode_enabled: bool = False
    automation_mode: AutomationMode = AutomationMode.SMART_HYBRID
    preferred_provider: AutomationPreferredProvider = AutomationPreferredProvider.YOUTUBE
    auto_handoff_youtube: bool = True
    max_video_duration_minutes: int = 45
    allow_native_fallback: bool = True
    updated_at: datetime | None = None


class AutomationPreferencesUpdateRequest(BaseModel):
    exhausted_mode_enabled: bool | None = None
    automation_mode: AutomationMode | None = None
    preferred_provider: AutomationPreferredProvider | None = None
    auto_handoff_youtube: bool | None = None
    max_video_duration_minutes: int | None = Field(default=None, ge=5, le=240)
    allow_native_fallback: bool | None = None


class AutomationCandidateResponse(BaseModel):
    provider: str
    content_id: str
    title: str
    description: str | None = None
    creator: str | None = None
    thumbnail_url: str | None = None
    duration_seconds: int | None = None
    external_url: str | None = None
    playback_capability: str
    source_origin: str  # youtube_live_api | saved_youtube_library | youtube_smart_search | sleepflow_native
    score: float = Field(ge=0.0, le=1.0)
    match_percent: int = Field(ge=0, le=100)
    reason: str
    topics: list[str] = Field(default_factory=list)


class AutomationPlanRequest(BaseModel):
    trigger: str = Field(default="exhausted_mode", min_length=1, max_length=64)
    custom_hint: str | None = Field(default=None, max_length=160)
    preferred_provider: AutomationPreferredProvider | None = None
    exclude_content_ids: list[str] = Field(default_factory=list)
    limit: int = Field(default=5, ge=1, le=10)


class AutomationPlanResponse(BaseModel):
    automation_mode: AutomationMode
    exhausted_mode_enabled: bool
    search_query: str
    profile_summary: str
    top_topics: list[str] = Field(default_factory=list)
    avoided_topics: list[str] = Field(default_factory=list)
    youtube_live_search_available: bool
    setup_hint: str | None = None
    recommended_pick: AutomationCandidateResponse | None = None
    alternatives: list[AutomationCandidateResponse] = Field(default_factory=list)
    native_fallback_available: bool = True


class AutomationExecuteRequest(BaseModel):
    trigger: str = Field(default="exhausted_mode", min_length=1, max_length=64)
    custom_hint: str | None = Field(default=None, max_length=160)
    selected_content_id: str | None = Field(default=None, max_length=200)
    exclude_content_ids: list[str] = Field(default_factory=list)
    confirm_handoff: bool = False


class AutomationExecuteResponse(BaseModel):
    event_id: UUID
    status: str  # handed_off | planned | fallback_native
    automation_mode: AutomationMode
    should_auto_open_handoff: bool
    requires_confirmation: bool
    search_query: str
    selected_pick: AutomationCandidateResponse
    alternatives: list[AutomationCandidateResponse] = Field(default_factory=list)
    handoff_url: str | None = None
    youtube_live_search_available: bool
    disclosure: str
    setup_hint: str | None = None


class AutomationEventItemResponse(BaseModel):
    event_id: UUID
    automation_mode: AutomationMode
    trigger: str
    search_query: str | None = None
    selected_provider: str | None = None
    selected_content_id: str | None = None
    selected_title: str | None = None
    handoff_url: str | None = None
    status: str
    reason: str | None = None
    metadata: dict[str, Any] = Field(default_factory=dict)
    created_at: datetime


class AutomationEventsListResponse(BaseModel):
    items: list[AutomationEventItemResponse]
    total: int


class AutomationStatusResponse(BaseModel):
    preferences: AutomationPreferencesResponse
    youtube_live_search_available: bool
    youtube_oauth_connected: bool
    setup_hint: str | None = None
    top_topics: list[str] = Field(default_factory=list)
    avoided_topics: list[str] = Field(default_factory=list)
    last_event: AutomationEventItemResponse | None = None
    recent_events: list[AutomationEventItemResponse] = Field(default_factory=list)


class AutomationStopResponse(BaseModel):
    exhausted_mode_enabled: bool
    event_id: UUID
    status: str
    message: str
