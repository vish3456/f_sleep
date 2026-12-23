from datetime import datetime
from enum import Enum
from typing import Any
from uuid import UUID

from pydantic import BaseModel, Field, field_validator

from app.schemas.common import normalize_language_code


class VoiceIntent(str, Enum):
    START_NIGHT = "start_night"
    PAUSE = "pause"
    STOP = "stop"
    NEXT_STORY = "next_story"
    PREVIOUS_CHUNK = "previous_chunk"
    REPEAT = "repeat"
    SHORTER = "shorter"
    LONGER = "longer"
    CALMER = "calmer"
    SLOWER = "slower"
    FASTER = "faster"
    CHANGE_LANGUAGE = "change_language"
    CHANGE_TOPIC = "change_topic"
    UNKNOWN = "unknown"


class RoutingMode(str, Enum):
    RULE_BASED = "rule_based"
    LLM = "llm"
    FALLBACK = "fallback"


class ExecutionStatus(str, Enum):
    RECEIVED = "received"
    EXECUTED = "executed"
    IGNORED = "ignored"
    FAILED = "failed"


class VoiceCommandRequest(BaseModel):
    transcript: str = Field(min_length=1, max_length=500)
    alternatives: list[str] = Field(default_factory=list, max_length=5)
    language_code: str | None = Field(default=None, min_length=2, max_length=10)

    @field_validator("transcript")
    @classmethod
    def clean_transcript(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Transcript cannot be blank.")
        return cleaned

    @field_validator("alternatives")
    @classmethod
    def clean_alternatives(cls, value: list[str]) -> list[str]:
        return [item.strip()[:500] for item in value if isinstance(item, str) and item.strip()]

    @field_validator("language_code")
    @classmethod
    def clean_language_code(cls, value: str | None) -> str | None:
        return normalize_language_code(value)


class VoiceCommandResponse(BaseModel):
    command_id: UUID
    session_id: UUID
    transcript: str
    detected_intent: VoiceIntent
    intent_parameters: dict[str, Any] = Field(default_factory=dict)
    routing_mode: RoutingMode
    confidence: float | None = None
    execution_status: ExecutionStatus
    assistant_message: str
    created_at: datetime


class VoiceCommandHistoryResponse(BaseModel):
    items: list[VoiceCommandResponse]
    total: int
