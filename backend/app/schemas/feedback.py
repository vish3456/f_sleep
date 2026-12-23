from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, model_validator


class FeedbackType(str, Enum):
    LIKE = "like"
    DISLIKE = "dislike"
    SKIP = "skip"
    RATING = "rating"


class FeedbackCreateRequest(BaseModel):
    content_id: UUID | None = None
    session_id: UUID | None = None
    feedback_type: FeedbackType
    rating: int | None = Field(default=None, ge=1, le=5)
    note: str | None = Field(default=None, max_length=500)

    @model_validator(mode="after")
    def validate_rating_requirement(self) -> "FeedbackCreateRequest":
        if self.feedback_type == FeedbackType.RATING and self.rating is None:
            raise ValueError("rating (1-5) is required when feedback_type is 'rating'.")
        return self


class FeedbackResponse(BaseModel):
    feedback_id: UUID
    content_id: UUID | None = None
    session_id: UUID | None = None
    feedback_type: FeedbackType
    rating: int | None = None
    note: str | None = None
    updated_interest_key: str | None = None
    updated_preference_score: float | None = None
    created_at: datetime


class FeedbackListResponse(BaseModel):
    items: list[FeedbackResponse]
    total: int
