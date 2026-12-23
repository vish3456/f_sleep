"""Orchestrates universal provider capabilities, OAuth state/callback, and RSS feeds."""

import logging
from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.config import settings
from app.core.exceptions import NotFoundError, ServiceUnavailableError, ValidationError
from app.core.token_crypto import (
    TokenCipher,
    create_oauth_state_token,
    verify_oauth_state_token,
)
from app.integrations.base_provider import ContentProvider, ProviderAuthType
from app.integrations.registry import ProviderRegistry, get_provider_registry
from app.integrations.rss_podcast_provider import RssPodcastProvider
from app.repositories.integration_repository import (
    IntegrationRepository,
    get_integration_repository,
)
from app.schemas.integration import (
    ProviderAuthorizeRequest,
    ProviderAuthorizeResponse,
    ProviderCallbackResponse,
    ProviderCapabilitiesResponse,
    ProviderDisconnectResponse,
    ProviderDiscoveredItemResponse,
    ProviderDiscoverRequest,
    ProviderDiscoverResponse,
    ProviderIntegrationItemResponse,
    ProviderListResponse,
)

logger = logging.getLogger("sleepflow.integrations")


def _to_item_response(
    adapter: ContentProvider,
    connection: dict[str, Any] | None,
) -> ProviderIntegrationItemResponse:
    """Merge adapter descriptor and user connection status without exposing tokens."""
    desc = adapter.descriptor
    if not desc.supports_connect:
        status = "connected"
        display_label = "Built-in"
        feed_url = None
        scopes: list[str] = []
        connected_at = None
        updated_at = None
    elif connection is not None:
        status = str(connection.get("connection_status") or "connected")
        display_label = connection.get("display_label")
        config = connection.get("provider_config") or {}
        feed_url = config.get("feed_url") if isinstance(config, dict) else None
        scopes = list(connection.get("scopes") or [])
        connected_at = connection.get("created_at")
        updated_at = connection.get("updated_at")
    else:
        status = "not_connected"
        display_label = None
        feed_url = None
        scopes = []
        connected_at = None
        updated_at = None

    return ProviderIntegrationItemResponse(
        provider=desc.provider,
        display_name=desc.display_name,
        category=desc.category,
        description=desc.description,
        auth_type=desc.auth_type.value,
        playback_mode=desc.playback_mode,
        capabilities=[cap.value for cap in desc.capabilities],
        limitations=list(desc.limitations),
        is_configured=adapter.is_configured(),
        supports_connect=desc.supports_connect,
        setup_hint=desc.setup_hint,
        connection_status=status,
        display_label=display_label,
        feed_url=feed_url,
        scopes=scopes,
        connected_at=connected_at,
        updated_at=updated_at,
    )


class IntegrationService:
    """Application service coordinating provider adapters, encrypted tokens, and discovery."""

    def __init__(
        self,
        repository: IntegrationRepository,
        registry: ProviderRegistry,
        cipher: TokenCipher | None = None,
    ) -> None:
        self._repo = repository
        self._registry = registry
        self._cipher = cipher or TokenCipher()

    def _redirect_uri(self, provider: str) -> str:
        base = settings.oauth_redirect_base_url.rstrip("/")
        prefix = settings.api_v1_prefix.rstrip("/")
        return f"{base}{prefix}/integrations/{provider}/callback"

    async def list_integrations(self, user_id: UUID) -> ProviderListResponse:
        adapters = self._registry.list_providers()
        await self._repo.sync_provider_capabilities([a.descriptor for a in adapters])
        connections = await self._repo.list_user_connections(user_id)
        by_provider = {str(doc["provider"]).lower(): doc for doc in connections}
        items = [
            _to_item_response(adapter, by_provider.get(adapter.descriptor.provider.lower()))
            for adapter in adapters
        ]
        return ProviderListResponse(items=items, total=len(items))

    async def get_integration(
        self, user_id: UUID, provider: str
    ) -> ProviderIntegrationItemResponse:
        adapter = self._registry.get(provider)
        connection = await self._repo.get_connection(user_id, adapter.descriptor.provider)
        return _to_item_response(adapter, connection)

    def get_capabilities(self, provider: str) -> ProviderCapabilitiesResponse:
        adapter = self._registry.get(provider)
        desc = adapter.descriptor
        return ProviderCapabilitiesResponse(
            provider=desc.provider,
            display_name=desc.display_name,
            category=desc.category,
            auth_type=desc.auth_type.value,
            playback_mode=desc.playback_mode,
            capabilities=[cap.value for cap in desc.capabilities],
            limitations=list(desc.limitations),
            oauth_scopes=list(desc.oauth_scopes),
            is_configured=adapter.is_configured(),
            supports_connect=desc.supports_connect,
            setup_hint=desc.setup_hint,
        )

    async def authorize_provider(
        self,
        user_id: UUID,
        provider: str,
        payload: ProviderAuthorizeRequest,
    ) -> ProviderAuthorizeResponse:
        adapter = self._registry.get(provider)
        desc = adapter.descriptor

        if not desc.supports_connect:
            return ProviderAuthorizeResponse(
                provider=desc.provider,
                status="connected",
                message=f"{desc.display_name} is built in and always connected.",
                display_label="Built-in",
            )

        if desc.auth_type == ProviderAuthType.RSS_URL:
            if not isinstance(adapter, RssPodcastProvider):
                raise ServiceUnavailableError("RSS provider adapter is misconfigured.")
            feed_url = (payload.feed_url or "").strip()
            if not feed_url:
                raise ValidationError("Provide a public https:// RSS or Atom feed URL.")
            feed_title, episode_count = await adapter.validate_feed(feed_url)
            label = (payload.display_label or "").strip() or feed_title
            await self._repo.upsert_connection(
                user_id=user_id,
                provider=desc.provider,
                connection_status="connected",
                scopes=[],
                display_label=label[:120],
                provider_config={"feed_url": feed_url, "feed_title": feed_title},
            )
            logger.info("Connected RSS feed provider=%s episodes=%d", desc.provider, episode_count)
            return ProviderAuthorizeResponse(
                provider=desc.provider,
                status="connected",
                message=f"Connected '{label}' ({episode_count} episodes found).",
                display_label=label[:120],
                feed_url=feed_url,
                episode_count=episode_count,
            )

        if not adapter.is_configured():
            hint = desc.setup_hint or f"Configure {desc.display_name} OAuth credentials on the backend."
            raise ServiceUnavailableError(
                f"{desc.display_name} integration is not configured on this server. {hint}"
            )

        state = create_oauth_state_token(user_id, desc.provider)
        auth_url = await adapter.build_authorization_url(
            state=state,
            redirect_uri=self._redirect_uri(desc.provider),
        )
        return ProviderAuthorizeResponse(
            provider=desc.provider,
            status="authorization_required",
            message=f"Open {desc.display_name} authorization in your browser to complete sign-in.",
            authorization_url=auth_url,
            state=state,
        )

    async def handle_oauth_callback(
        self,
        *,
        provider: str,
        code: str | None,
        state: str | None,
        error: str | None = None,
    ) -> ProviderCallbackResponse:
        adapter = self._registry.get(provider)
        desc = adapter.descriptor

        if error:
            raise ValidationError(f"{desc.display_name} authorization was cancelled or denied: {error}")
        if not state or not state.strip():
            raise ValidationError("Missing OAuth state parameter.")
        if not code or not code.strip():
            raise ValidationError("Missing OAuth authorization code.")

        user_id = verify_oauth_state_token(state.strip(), expected_provider=desc.provider)
        bundle = await adapter.exchange_code(
            code=code.strip(),
            redirect_uri=self._redirect_uri(desc.provider),
        )
        encrypted_access = self._cipher.encrypt(bundle.access_token)
        encrypted_refresh = (
            self._cipher.encrypt(bundle.refresh_token) if bundle.refresh_token else None
        )
        await self._repo.upsert_connection(
            user_id=user_id,
            provider=desc.provider,
            connection_status="connected",
            scopes=list(bundle.scopes),
            provider_user_id=bundle.provider_user_id,
            display_label=bundle.display_label or desc.display_name,
            encrypted_access_token=encrypted_access,
            encrypted_refresh_token=encrypted_refresh,
            expires_at=bundle.expires_at,
        )
        logger.info("Stored encrypted OAuth tokens for provider=%s", desc.provider)
        return ProviderCallbackResponse(
            provider=desc.provider,
            connection_status="connected",
            scopes=list(bundle.scopes),
            message=f"{desc.display_name} connected successfully. You may return to SleepFlow.",
        )

    async def discover_content(
        self,
        user_id: UUID,
        provider: str,
        payload: ProviderDiscoverRequest,
    ) -> ProviderDiscoverResponse:
        adapter = self._registry.get(provider)
        desc = adapter.descriptor
        connection = await self._repo.get_connection(user_id, desc.provider)

        if desc.supports_connect and connection is None:
            raise NotFoundError(f"{desc.display_name} is not connected yet.")

        access_token: str | None = None
        provider_config: dict[str, Any] = {}
        if connection is not None:
            provider_config = (
                connection.get("provider_config")
                if isinstance(connection.get("provider_config"), dict)
                else {}
            )
            enc_access = connection.get("encrypted_access_token")
            if isinstance(enc_access, str) and enc_access:
                access_token = self._cipher.decrypt(enc_access)

        if payload.query and payload.query.strip():
            raw_items = await adapter.search_content(
                payload.query.strip(),
                access_token=access_token,
                provider_config=provider_config,
                limit=payload.limit,
            )
        else:
            raw_items = await adapter.discover_content(
                access_token=access_token,
                provider_config=provider_config,
                limit=payload.limit,
            )

        items = [
            ProviderDiscoveredItemResponse(
                provider=item.provider,
                provider_content_id=item.provider_content_id,
                title=item.title,
                description=item.description,
                content_type=item.content_type,
                category=item.category,
                topics=list(item.topics),
                language=item.language,
                duration_seconds=item.duration_seconds,
                creator=item.creator,
                thumbnail_url=item.thumbnail_url,
                external_url=item.external_url,
                audio_url=item.audio_url,
                playback_capability=item.playback_capability,
                metadata=dict(item.metadata),
            )
            for item in raw_items
        ]
        return ProviderDiscoverResponse(provider=desc.provider, items=items, total=len(items))

    async def disconnect_provider(
        self,
        user_id: UUID,
        provider: str,
    ) -> ProviderDisconnectResponse:
        adapter = self._registry.get(provider)
        desc = adapter.descriptor
        if not desc.supports_connect:
            raise ValidationError(f"{desc.display_name} is built in and cannot be disconnected.")
        removed = await self._repo.delete_connection(user_id, desc.provider)
        return ProviderDisconnectResponse(
            provider=desc.provider,
            disconnected=removed,
            message=(
                f"Disconnected {desc.display_name} and removed stored credentials."
                if removed
                else f"{desc.display_name} was not connected."
            ),
        )


def get_integration_service(
    repository: IntegrationRepository = Depends(get_integration_repository),
    registry: ProviderRegistry = Depends(get_provider_registry),
) -> IntegrationService:
    return IntegrationService(repository=repository, registry=registry)
