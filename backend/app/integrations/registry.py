"""Central registry of SleepFlow content provider adapters."""

from app.core.exceptions import NotFoundError
from app.integrations.base_provider import ContentProvider
from app.integrations.rss_podcast_provider import RssPodcastProvider
from app.integrations.sleepflow_provider import SleepFlowNativeProvider
from app.integrations.spotify.provider import SpotifyProvider
from app.integrations.youtube.provider import YouTubeProvider


class ProviderRegistry:
    """In-memory adapter registry decoupling providers from recommendation & session logic."""

    def __init__(self, providers: list[ContentProvider] | None = None) -> None:
        self._providers: dict[str, ContentProvider] = {}
        for provider in providers or []:
            self.register(provider)

    def register(self, provider: ContentProvider) -> None:
        key = provider.descriptor.provider.strip().lower()
        self._providers[key] = provider

    def get(self, provider_key: str) -> ContentProvider:
        key = provider_key.strip().lower()
        adapter = self._providers.get(key)
        if adapter is None:
            raise NotFoundError(f"Unknown content provider '{provider_key}'.")
        return adapter

    def list_providers(self) -> list[ContentProvider]:
        return list(self._providers.values())


def build_default_registry() -> ProviderRegistry:
    return ProviderRegistry(
        [
            SleepFlowNativeProvider(),
            RssPodcastProvider(),
            YouTubeProvider(),
            SpotifyProvider(),
        ]
    )


_default_registry = build_default_registry()


def get_provider_registry() -> ProviderRegistry:
    """FastAPI dependency returning the default provider registry."""
    return _default_registry
