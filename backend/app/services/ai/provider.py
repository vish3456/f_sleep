from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any

from app.schemas.common import NarrationStyle, SessionStage


@dataclass(frozen=True)
class ContentGenerationRequest:
    """Provider-agnostic request payload for bedtime content generation."""

    topic: str
    category: str
    language_code: str = "en"
    target_duration_seconds: int = 300
    narration_style: NarrationStyle = NarrationStyle.CALM
    session_stage: SessionStage = SessionStage.BEGINNING
    intensity_level: str = "low"
    user_context: dict[str, Any] = field(default_factory=dict)


@dataclass(frozen=True)
class GeneratedContentDraft:
    """Normalized draft output returned by any AIProvider implementation."""

    title: str
    body_text: str
    category: str
    provider_name: str
    model_name: str
    model_version: str = "unknown"
    estimated_duration_seconds: int | None = None
    safety_metadata: dict[str, Any] = field(default_factory=dict)


class AIProvider(ABC):
    """Interchangeable LLM provider interface (Sprint 3 wires concrete adapters)."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Short identifier for the provider (e.g., 'gemini')."""

    @abstractmethod
    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        """Generate structured bedtime content for the supplied request."""

    @abstractmethod
    async def classify_intent(self, transcript: str) -> dict[str, Any]:
        """Extract structured voice-command intent and parameters from text."""
