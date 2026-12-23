from uuid import UUID

from pydantic import BaseModel, Field

from app.schemas.common import ContentMode, SessionStage
from app.schemas.content import ContentChunkResponse, ContentItemResponse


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
