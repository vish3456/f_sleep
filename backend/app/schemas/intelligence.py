from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field

from app.schemas.shared_content import BedtimeSuitability


class InterestHorizon(str, Enum):
    LONG_TERM = "long_term"
    EMERGING = "emerging"
    SESSION_SPECIFIC = "session_specific"


class InterestSource(str, Enum):
    ONBOARDING = "onboarding"
    EXPLICIT_FEEDBACK = "explicit_feedback"
    SHARED_OPT_IN = "shared_opt_in"
    SESSION_HISTORY = "session_history"
    MANUAL_EDIT = "manual_edit"
    INFERRED = "inferred"


class SignalType(str, Enum):
    EXPLICIT_LIKE = "explicit_like"
    EXPLICIT_DISLIKE = "explicit_dislike"
    EXPLICIT_INTEREST = "explicit_interest"
    SAVED_CONTENT = "saved_content"
    SHARED_CONTENT = "shared_content"
    SESSION_COMPLETED = "session_completed"
    SESSION_SKIPPED = "session_skipped"
    SEARCH_QUERY = "search_query"
    MANUAL_OVERRIDE = "manual_override"


class AnalyzeContentRequest(BaseModel):
    title: str = Field(min_length=1, max_length=240)
    description: str | None = Field(default=None, max_length=1000)
    text: str | None = Field(default=None, max_length=4000)
    provider: str = Field(default="web", max_length=64)


class AnalyzeContentResponse(BaseModel):
    category: str
    topics: list[str]
    language: str
    bedtime_suitability: BedtimeSuitability
    suitability_note: str | None = None
    embedding_model: str
    embedding_dimensions: int


class IntelligenceFeedbackRequest(BaseModel):
    topic: str = Field(min_length=1, max_length=64)
    category: str | None = Field(default=None, max_length=64)
    signal_type: SignalType
    signal_strength: float = Field(default=0.5, ge=-1.0, le=1.0)
    content_id: UUID | None = None
    provider: str = Field(default="sleepflow", max_length=64)
    consent_context: str = Field(default="explicit_user_action", max_length=120)


class InterestProfilePatchRequest(BaseModel):
    score: float | None = Field(default=None, ge=0.0, le=1.0)
    is_avoided: bool | None = None
    horizon: InterestHorizon | None = None


class InterestProfileItemResponse(BaseModel):
    topic: str
    category: str | None = None
    score: float
    confidence: float
    source: InterestSource
    horizon: InterestHorizon
    is_avoided: bool
    signal_count: int = 0
    updated_at: datetime


class ContentSignalResponse(BaseModel):
    signal_id: UUID
    provider: str
    content_id: UUID | None = None
    topic: str | None = None
    category: str | None = None
    signal_type: SignalType
    signal_strength: float
    consent_context: str
    observed_at: datetime


class UserInterestProfileResponse(BaseModel):
    long_term: list[InterestProfileItemResponse] = Field(default_factory=list)
    emerging: list[InterestProfileItemResponse] = Field(default_factory=list)
    avoided: list[InterestProfileItemResponse] = Field(default_factory=list)
    recent_signals: list[ContentSignalResponse] = Field(default_factory=list)
    total_topics: int = 0


class InterestProfileResetResponse(BaseModel):
    reset: bool = True
    removed_profiles: int = 0
    removed_signals: int = 0
