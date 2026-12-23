"""Built-in native SleepFlow provider adapter."""

from app.integrations.base_provider import (
    ContentProvider,
    PlaybackControlResult,
    ProviderAuthType,
    ProviderCapability,
    ProviderDescriptor,
)
from uuid import UUID


class SleepFlowNativeProvider(ContentProvider):
    """Built-in native audio and AI bedtime storytelling provider."""

    _DESCRIPTOR = ProviderDescriptor(
        provider="sleepflow",
        display_name="SleepFlow Native",
        category="native",
        auth_type=ProviderAuthType.NONE,
        capabilities=(
            ProviderCapability.CONTENT_DISCOVERY,
            ProviderCapability.CONTENT_SEARCH,
            ProviderCapability.METADATA_RETRIEVAL,
            ProviderCapability.SAVED_CONTENT,
            ProviderCapability.PLAYBACK_INITIATION,
            ProviderCapability.PLAYBACK_CONTROL,
            ProviderCapability.PLAYBACK_STATE,
            ProviderCapability.CONTENT_SHARING,
        ),
        limitations=(
            "Always available on-device with native Media3 playback, sleep timer, and volume fade.",
        ),
        playback_mode="native_audio",
        description="Curated bedtime catalogue and AI-generated stories narrated natively.",
        supports_connect=False,
    )

    @property
    def descriptor(self) -> ProviderDescriptor:
        return self._DESCRIPTOR

    def is_configured(self) -> bool:
        return True

    async def start_playback(
        self,
        user_id: UUID,
        content_id: str,
        *,
        external_url: str | None = None,
    ) -> PlaybackControlResult:
        return PlaybackControlResult(
            supported=True,
            mode="native_audio",
            action="start",
            message="Managed natively by SleepFlow Media3 PlaybackService.",
            handoff_url=None,
        )

    async def control_playback(
        self,
        user_id: UUID,
        action: str,
    ) -> PlaybackControlResult:
        return PlaybackControlResult(
            supported=True,
            mode="native_audio",
            action=action,
            message="Handled natively by SleepFlow Media3 PlaybackService.",
        )
