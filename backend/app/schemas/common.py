from enum import Enum
from typing import Any

from pydantic import BaseModel


class ContentCategory(str, Enum):
    SCIENCE_AND_TECHNOLOGY = "science_and_technology"
    HISTORY = "history"
    MYSTERY = "mystery"
    SPACE_AND_ASTRONOMY = "space_and_astronomy"
    PSYCHOLOGY = "psychology"
    PHILOSOPHY = "philosophy"
    MYTHOLOGY = "mythology"
    FICTION_AND_STORYTELLING = "fiction_and_storytelling"
    GENERAL_KNOWLEDGE = "general_knowledge"
    NATURE_AND_WILDLIFE = "nature_and_wildlife"
    EDUCATIONAL_PODCASTS = "educational_podcasts"


class NarrationStyle(str, Enum):
    CALM = "calm"
    WARM = "warm"
    STORYTELLER = "storyteller"
    DOCUMENTARY = "documentary"
    WHISPERED = "whispered"


class SessionStage(str, Enum):
    """Adaptive session pacing stages (personalization strategies, not clinical sleep stages)."""

    BEGINNING = "beginning"
    MIDDLE = "middle"
    WIND_DOWN = "wind_down"
    FINAL = "final"


class ContentMode(str, Enum):
    AI_GENERATED = "ai_generated"
    CURATED = "curated"
    HYBRID = "hybrid"


class ContentIntensity(str, Enum):
    VERY_LOW = "very_low"
    LOW = "low"
    MODERATE = "moderate"


class ErrorDetail(BaseModel):
    code: str
    message: str
    details: Any | None = None
    request_id: str | None = None


class ErrorEnvelope(BaseModel):
    error: ErrorDetail


class HealthResponse(BaseModel):
    status: str = "ok"
    service: str = "sleepflow-api"
    version: str
    environment: str


class ReadinessResponse(BaseModel):
    status: str
    mongodb_configured: bool
    auth_configured: bool
    ai_configured: bool
    storage_provider: str
