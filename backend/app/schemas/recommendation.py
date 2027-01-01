from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field

from app.schemas.common import ContentMode, SessionStage
from app.schemas.content import ContentChunkResponse, ContentItemResponse


class CalmSlope(str, Enum):
    GENTLE = "gentle"
    BALANCED = "balanced"
    DEEP_DROP = "deep_drop"


class RecommendationRequest(BaseModel):
    session_stage: SessionStage = SessionStage.BEGINNING
    content_mode: ContentMode | None = None
    target_duration_minutes: int | None = Field(default=None, ge=5, le=240)
    limit: int = Field(default=5, ge=1, le=20)
    exclude_content_ids: list[UUID] = Field(default_factory=list, max_length=50)
    include_chunks: bool = True


class ScoreBreakdown(BaseModel):
    interest_similarity: float
    semantic_similarity: float = 0.0
    duration_fit: float
    feedback_score: float
    novelty: float
    stage_and_style_fit: float
    avoided_penalty: float = 0.0
    total_score: float


class RecommendedItemResponse(BaseModel):
    content: ContentItemResponse
    chunks: list[ContentChunkResponse] = Field(default_factory=list)
    score: float
    breakdown: ScoreBreakdown
    reason: str


class RecommendationQueueResponse(BaseModel):
    items: list[RecommendedItemResponse]
    total: int
    session_stage: SessionStage
    content_mode: ContentMode


class SleepArcRequest(BaseModel):
    target_duration_minutes: int = Field(default=45, ge=10, le=180)
    calmness_slope: CalmSlope = CalmSlope.BALANCED
    content_mode: ContentMode | None = None
    seed_topic: str | None = Field(default=None, max_length=80)
    exclude_content_ids: list[UUID] = Field(default_factory=list, max_length=50)
    include_chunks: bool = True


class SleepArcSlotResponse(BaseModel):
    position: int
    start_minute: int
    end_minute: int
    stage: SessionStage
    target_energy: float
    item_energy: float
    item: RecommendedItemResponse


class SleepArcTelemetryResponse(BaseModel):
    algorithm: str
    complexity: str
    candidates_considered: int
    dp_states_evaluated: int
    target_duration_minutes: int
    planned_duration_minutes: int
    utilization_ratio: float
    arc_smoothness_score: float
    calmness_slope: CalmSlope


class SleepArcResponse(BaseModel):
    slots: list[SleepArcSlotResponse]
    telemetry: SleepArcTelemetryResponse
    summary: str


class BanditContext(str, Enum):
    EARLY_EVENING = "early_evening"
    LATE_NIGHT = "late_night"
    MIDNIGHT_PLUS = "midnight_plus"
    EXHAUSTED = "exhausted"


class BanditPickRequest(BaseModel):
    context: BanditContext = BanditContext.LATE_NIGHT
    exploration_temperature: float = Field(default=0.35, ge=0.0, le=1.0)
    seed: int | None = None
    include_chunks: bool = True


class BanditArmResponse(BaseModel):
    category: str
    label: str
    alpha: float
    beta: float
    posterior_mean: float
    uncertainty: float
    ucb_score: float
    thompson_sample: float
    decision_mode: str


class BanditPickResponse(BaseModel):
    context: BanditContext
    exploration_temperature: float
    selected_category: str
    decision_mode: str
    explanation: str
    arms: list[BanditArmResponse]
    recommended_item: RecommendedItemResponse | None = None
