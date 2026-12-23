"""Universal provider integration framework for SleepFlow."""

from app.integrations.base_provider import (
    ContentProvider,
    NormalizedExternalItem,
    OAuthTokenBundle,
    PlaybackControlResult,
    ProviderAuthType,
    ProviderCapability,
    ProviderDescriptor,
)
from app.integrations.registry import ProviderRegistry, get_provider_registry

__all__ = [
    "ContentProvider",
    "NormalizedExternalItem",
    "OAuthTokenBundle",
    "PlaybackControlResult",
    "ProviderAuthType",
    "ProviderCapability",
    "ProviderDescriptor",
    "ProviderRegistry",
    "get_provider_registry",
]
