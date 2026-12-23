"""Capability-honest Spotify Web API adapter (OAuth2, external handoff default)."""

import base64
from collections.abc import Awaitable, Callable
from datetime import datetime, timedelta, timezone
from urllib.parse import urlencode

import httpx

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError, ValidationError
from app.integrations.base_provider import (
    ContentProvider,
    OAuthTokenBundle,
    ProviderAuthType,
    ProviderCapability,
    ProviderDescriptor,
)

SpotifyTokenExchanger = Callable[[str, str], Awaitable[OAuthTokenBundle]]

_AUTH_URL = "https://accounts.spotify.com/authorize"
_TOKEN_URL = "https://accounts.spotify.com/api/token"
_SCOPES = (
    "user-library-read",
    "user-read-recently-played",
    "user-read-playback-state",
)


async def _default_exchange_code(code: str, redirect_uri: str) -> OAuthTokenBundle:
    raw_creds = f"{settings.spotify_client_id.strip()}:{settings.spotify_client_secret.strip()}"
    basic = base64.b64encode(raw_creds.encode("utf-8")).decode("ascii")
    async with httpx.AsyncClient(timeout=15.0) as client:
        response = await client.post(
            _TOKEN_URL,
            headers={"Authorization": f"Basic {basic}"},
            data={
                "grant_type": "authorization_code",
                "code": code,
                "redirect_uri": redirect_uri,
            },
        )
        if response.status_code >= 400:
            raise ValidationError("Spotify OAuth token exchange failed.")
        data = response.json()
    access_token = data.get("access_token")
    if not access_token:
        raise ValidationError("Spotify OAuth response did not include an access token.")
    expires_in = data.get("expires_in")
    expires_at = (
        datetime.now(timezone.utc) + timedelta(seconds=int(expires_in))
        if isinstance(expires_in, (int, float))
        else None
    )
    scope_str = data.get("scope") or " ".join(_SCOPES)
    return OAuthTokenBundle(
        access_token=str(access_token),
        refresh_token=data.get("refresh_token"),
        expires_at=expires_at,
        scopes=tuple(s for s in scope_str.split() if s),
    )


class SpotifyProvider(ContentProvider):
    """Official Spotify Web API adapter with honest Premium playback limitations."""

    _DESCRIPTOR = ProviderDescriptor(
        provider="spotify",
        display_name="Spotify",
        category="music",
        auth_type=ProviderAuthType.OAUTH2,
        capabilities=(
            ProviderCapability.AUTHENTICATION,
            ProviderCapability.METADATA_RETRIEVAL,
            ProviderCapability.SAVED_CONTENT,
            ProviderCapability.AUTHORIZED_ACTIVITY,
            ProviderCapability.PLAYBACK_STATE,
            ProviderCapability.DEEP_LINKING,
            ProviderCapability.CONTENT_SHARING,
        ),
        limitations=(
            "Spotify Web API playback control requires Spotify Premium and an active Spotify Connect device.",
            "SleepFlow never bypasses Spotify DRM and defaults to external Spotify app handoff.",
        ),
        playback_mode="external_handoff",
        description="Read-only saved library and recently played signals with safe Spotify handoff.",
        supports_connect=True,
        oauth_scopes=_SCOPES,
        setup_hint="Set SPOTIFY_CLIENT_ID and SPOTIFY_CLIENT_SECRET in backend/.env to enable OAuth.",
    )

    def __init__(self, token_exchanger: SpotifyTokenExchanger | None = None) -> None:
        self._token_exchanger = token_exchanger or _default_exchange_code

    @property
    def descriptor(self) -> ProviderDescriptor:
        return self._DESCRIPTOR

    def is_configured(self) -> bool:
        return settings.is_spotify_configured

    async def build_authorization_url(self, *, state: str, redirect_uri: str) -> str:
        if not self.is_configured():
            raise ServiceUnavailableError(
                "Spotify OAuth is not configured on this server. "
                "Set SPOTIFY_CLIENT_ID and SPOTIFY_CLIENT_SECRET in backend/.env."
            )
        params = {
            "client_id": settings.spotify_client_id.strip(),
            "response_type": "code",
            "redirect_uri": redirect_uri,
            "scope": " ".join(_SCOPES),
            "state": state,
        }
        return f"{_AUTH_URL}?{urlencode(params)}"

    async def exchange_code(self, *, code: str, redirect_uri: str) -> OAuthTokenBundle:
        if not self.is_configured():
            raise ServiceUnavailableError(
                "Spotify OAuth is not configured on this server."
            )
        return await self._token_exchanger(code, redirect_uri)
