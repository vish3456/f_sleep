from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any

from app.schemas.common import NarrationStyle, SessionStage


@dataclass(frozen=True)
class ContentGenerationRequest:
    """Provider-agnostic request payload for bedtime content generation."""

    topic: str
    category: str
    content_type: str = "story"
    language_code: str = "en"
    target_duration_seconds: int = 300
    chunk_count: int = 3
    narration_style: NarrationStyle = NarrationStyle.CALM
    session_stage: SessionStage = SessionStage.BEGINNING
    intensity_level: str = "low"
    excluded_categories: list[str] = field(default_factory=list)
    exclude_titles: list[str] = field(default_factory=list)
    variation_index: int = 0
    user_context: dict[str, Any] = field(default_factory=dict)


@dataclass(frozen=True)
class GeneratedContentDraft:
    """Normalized draft output returned by any AIProvider implementation."""

    title: str
    body_text: str
    category: str
    provider_name: str
    model_name: str
    description: str = ""
    chunks: list[str] = field(default_factory=list)
    model_version: str = "unknown"
    prompt_version: str = "v1"
    estimated_duration_seconds: int | None = None
    input_tokens: int | None = None
    output_tokens: int | None = None
    estimated_cost_usd: float | None = None
    latency_ms: int | None = None
    safety_metadata: dict[str, Any] = field(default_factory=dict)


class AIProvider(ABC):
    """Interchangeable LLM provider interface."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Short identifier for the provider (e.g., 'gemini', 'local_template')."""

    @abstractmethod
    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        """Generate structured bedtime content for the supplied request."""

    @abstractmethod
    async def classify_intent(self, transcript: str) -> dict[str, Any]:
        """Extract structured voice-command intent and parameters from text."""
