from uuid import UUID

from pydantic import BaseModel, Field, field_validator

from app.schemas.common import ContentIntensity, ContentMode, NarrationStyle


class ProfileResponse(BaseModel):
    """Authenticated user's merged profile, settings, preferences, and interests."""

    user_id: UUID
    email: str
    display_name: str | None = None
    onboarding_completed: bool = False
    language_code: str = "en"
    default_session_minutes: int = 60
    narration_style: NarrationStyle = NarrationStyle.CALM
    narration_speed: float = 1.0
    preferred_content_mode: ContentMode = ContentMode.HYBRID
    preferred_intensity: ContentIntensity = ContentIntensity.LOW
    enable_inactivity_helper: bool = False
    inactivity_minutes: int = 30
    excluded_categories: list[str] = Field(default_factory=list)
    interests: list[str] = Field(default_factory=list)


class ProfileUpdateRequest(BaseModel):
    display_name: str | None = Field(default=None, min_length=1, max_length=100)
    onboarding_completed: bool | None = None
    language_code: str | None = Field(default=None, min_length=2, max_length=10)
    default_session_minutes: int | None = Field(default=None, ge=5, le=240)
    narration_style: NarrationStyle | None = None
    narration_speed: float | None = Field(default=None, ge=0.75, le=1.50)
    preferred_content_mode: ContentMode | None = None
    preferred_intensity: ContentIntensity | None = None
    enable_inactivity_helper: bool | None = None
    inactivity_minutes: int | None = Field(default=None, ge=5, le=180)
    excluded_categories: list[str] | None = Field(default=None, max_length=20)

    @field_validator("display_name")
    @classmethod
    def clean_display_name(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = value.strip()
        return cleaned or None

    @field_validator("language_code")
    @classmethod
    def clean_language_code(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = value.strip().lower()
        return cleaned or None


class InterestItemResponse(BaseModel):
    interest_key: str
    preference_score: float


class InterestUpdateRequest(BaseModel):
    interests: list[str] = Field(default_factory=list, max_length=30)


class InterestUpdateResponse(BaseModel):
    accepted_count: int
    normalized_interests: list[str]
    interests: list[InterestItemResponse] = Field(default_factory=list)


class InterestsResponse(BaseModel):
    interests: list[str] = Field(default_factory=list)
    items: list[InterestItemResponse] = Field(default_factory=list)


class AccountDeletionResponse(BaseModel):
    deleted: bool = True
    message: str = "Your SleepFlow account and personal data have been deleted."
