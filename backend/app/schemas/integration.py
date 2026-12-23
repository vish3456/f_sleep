"""Pydantic v2 request/response contracts for /api/v1/integrations.

Security rule: encrypted OAuth tokens are never present in any response schema.
"""

from datetime import datetime
from typing import Any

from pydantic import BaseModel, Field


class ProviderCapabilitiesResponse(BaseModel):
    provider: str
    display_name: str
    category: str
    auth_type: str
    playback_mode: str
    capabilities: list[str]
    limitations: list[str]
    oauth_scopes: list[str] = Field(default_factory=list)
    is_configured: bool
    supports_connect: bool
    setup_hint: str | None = None


class ProviderIntegrationItemResponse(BaseModel):
    provider: str
    display_name: str
    category: str
    description: str
    auth_type: str
    playback_mode: str
    capabilities: list[str]
    limitations: list[str]
    is_configured: bool
    supports_connect: bool
    setup_hint: str | None = None
    connection_status: str
    display_label: str | None = None
    feed_url: str | None = None
    scopes: list[str] = Field(default_factory=list)
    connected_at: datetime | None = None
    updated_at: datetime | None = None


class ProviderListResponse(BaseModel):
    items: list[ProviderIntegrationItemResponse]
    total: int


class ProviderAuthorizeRequest(BaseModel):
    feed_url: str | None = Field(default=None, max_length=1000)
    display_label: str | None = Field(default=None, max_length=120)


class ProviderAuthorizeResponse(BaseModel):
    provider: str
    status: str  # "connected" | "authorization_required"
    message: str
    authorization_url: str | None = None
    state: str | None = None
    display_label: str | None = None
    feed_url: str | None = None
    episode_count: int | None = None


class ProviderCallbackResponse(BaseModel):
    provider: str
    connection_status: str
    scopes: list[str]
    message: str


class ProviderDisconnectResponse(BaseModel):
    provider: str
    disconnected: bool
    message: str


class ProviderDiscoverRequest(BaseModel):
    query: str | None = Field(default=None, max_length=200)
    limit: int = Field(default=10, ge=1, le=50)


class ProviderDiscoveredItemResponse(BaseModel):
    provider: str
    provider_content_id: str
    title: str
    description: str | None = None
    content_type: str
    category: str
    topics: list[str]
    language: str
    duration_seconds: int | None = None
    creator: str | None = None
    thumbnail_url: str | None = None
    external_url: str | None = None
    audio_url: str | None = None
    playback_capability: str
    metadata: dict[str, Any] = Field(default_factory=dict)


class ProviderDiscoverResponse(BaseModel):
    provider: str
    items: list[ProviderDiscoveredItemResponse]
    total: int
