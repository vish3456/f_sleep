"""Abstract provider contract and normalized capability/content dataclasses."""

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from datetime import datetime
from enum import Enum
from typing import Any
from uuid import UUID


class ProviderCapability(str, Enum):
    AUTHENTICATION = "authentication"
    USER_PROFILE = "user_profile"
    CONTENT_DISCOVERY = "content_discovery"
    CONTENT_SEARCH = "content_search"
    METADATA_RETRIEVAL = "metadata_retrieval"
    SAVED_CONTENT = "saved_content"
    PLAYLIST_ACCESS = "playlist_access"
    AUTHORIZED_ACTIVITY = "authorized_activity"
    PLAYBACK_INITIATION = "playback_initiation"
    PLAYBACK_CONTROL = "playback_control"
    PLAYBACK_STATE = "playback_state"
    DEEP_LINKING = "deep_linking"
    CONTENT_SHARING = "content_sharing"


class ProviderAuthType(str, Enum):
    NONE = "none"
    OAUTH2 = "oauth2"
    RSS_URL = "rss_url"


@dataclass(frozen=True)
class ProviderDescriptor:
    provider: str
    display_name: str
    category: str
    auth_type: ProviderAuthType
    capabilities: tuple[ProviderCapability, ...]
    limitations: tuple[str, ...]
    playback_mode: str
    description: str
    supports_connect: bool = True
    oauth_scopes: tuple[str, ...] = ()
    setup_hint: str | None = None


@dataclass(frozen=True)
class OAuthTokenBundle:
    access_token: str
    refresh_token: str | None = None
    expires_at: datetime | None = None
    scopes: tuple[str, ...] = ()
    provider_user_id: str | None = None
    display_label: str | None = None


@dataclass(frozen=True)
class NormalizedExternalItem:
    provider: str
    provider_content_id: str
    title: str
    description: str | None = None
    content_type: str = "podcast"
    category: str = "educational_podcasts"
    topics: list[str] = field(default_factory=list)
    language: str = "en"
    duration_seconds: int | None = None
    creator: str | None = None
    thumbnail_url: str | None = None
    external_url: str | None = None
    audio_url: str | None = None
    playback_capability: str = "external_handoff"
    metadata: dict[str, Any] = field(default_factory=dict)


@dataclass(frozen=True)
class PlaybackControlResult:
    supported: bool
    mode: str
    action: str
    message: str
    handoff_url: str | None = None


class ContentProvider(ABC):
    """Common adapter interface implemented by every SleepFlow content provider."""

    @property
    @abstractmethod
    def descriptor(self) -> ProviderDescriptor:
        """Return static descriptor including honest capabilities & limitations."""

    @abstractmethod
    def is_configured(self) -> bool:
        """Return True if the server has all required credentials to run this adapter."""

    async def build_authorization_url(
        self,
        *,
        state: str,
        redirect_uri: str,
    ) -> str:
        raise NotImplementedError(
            f"Provider '{self.descriptor.provider}' does not use OAuth authorization."
        )

    async def exchange_code(
        self,
        *,
        code: str,
        redirect_uri: str,
    ) -> OAuthTokenBundle:
        raise NotImplementedError(
            f"Provider '{self.descriptor.provider}' does not support OAuth code exchange."
        )

    async def get_user_signals(
        self,
        user_id: UUID,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
    ) -> list[dict[str, Any]]:
        return []

    async def discover_content(
        self,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
        limit: int = 10,
    ) -> list[NormalizedExternalItem]:
        return []

    async def search_content(
        self,
        query: str,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
        limit: int = 10,
    ) -> list[NormalizedExternalItem]:
        return []

    async def get_content_metadata(
        self,
        content_id: str,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
    ) -> NormalizedExternalItem | None:
        return None

    async def get_playback_capabilities(self, user_id: UUID) -> dict[str, Any]:
        desc = self.descriptor
        return {
            "provider": desc.provider,
            "playback_mode": desc.playback_mode,
            "capabilities": [cap.value for cap in desc.capabilities],
            "limitations": list(desc.limitations),
        }

    async def start_playback(
        self,
        user_id: UUID,
        content_id: str,
        *,
        external_url: str | None = None,
    ) -> PlaybackControlResult:
        return PlaybackControlResult(
            supported=False,
            mode=self.descriptor.playback_mode,
            action="start",
            message=(
                f"{self.descriptor.display_name} does not support direct remote playback "
                "from SleepFlow. Use the external link to open it directly."
            ),
            handoff_url=external_url,
        )

    async def control_playback(
        self,
        user_id: UUID,
        action: str,
    ) -> PlaybackControlResult:
        return PlaybackControlResult(
            supported=False,
            mode=self.descriptor.playback_mode,
            action=action,
            message=(
                f"Remote playback control ('{action}') is not supported for "
                f"{self.descriptor.display_name}."
            ),
        )
