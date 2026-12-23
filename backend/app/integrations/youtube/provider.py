"""Capability-honest YouTube Data API v3 adapter (OAuth2 + optional API key search)."""

import logging
import re
from collections.abc import Awaitable, Callable
from datetime import datetime, timedelta, timezone
from typing import Any
from urllib.parse import urlencode

import httpx

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError, ValidationError
from app.integrations.base_provider import (
    ContentProvider,
    NormalizedExternalItem,
    OAuthTokenBundle,
    ProviderAuthType,
    ProviderCapability,
    ProviderDescriptor,
)

logger = logging.getLogger("sleepflow.integrations.youtube")

YouTubeTokenExchanger = Callable[[str, str], Awaitable[OAuthTokenBundle]]
YouTubeSearchFetcher = Callable[
    [str, str | None, int, str], Awaitable[list[NormalizedExternalItem]]
]

_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
_TOKEN_URL = "https://oauth2.googleapis.com/token"
_SEARCH_URL = "https://www.googleapis.com/youtube/v3/search"
_VIDEOS_URL = "https://www.googleapis.com/youtube/v3/videos"
_SCOPES = ("https://www.googleapis.com/auth/youtube.readonly",)
_ISO_DURATION_RE = re.compile(r"^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$")


def parse_iso8601_duration(raw: str | None) -> int | None:
    """Parse an ISO-8601 YouTube duration (e.g. PT1H12M30S) into seconds."""
    if not raw or not isinstance(raw, str):
        return None
    match = _ISO_DURATION_RE.match(raw.strip().upper())
    if not match:
        return None
    days = int(match.group(1) or 0)
    hours = int(match.group(2) or 0)
    minutes = int(match.group(3) or 0)
    seconds = int(match.group(4) or 0)
    total = days * 86400 + hours * 3600 + minutes * 60 + seconds
    return total if total > 0 else None


def build_smart_search_url(query: str) -> str:
    """Build an official YouTube search results URL for graceful fallback handoff."""
    return f"https://www.youtube.com/results?{urlencode({'search_query': query.strip()})}"


async def _default_exchange_code(code: str, redirect_uri: str) -> OAuthTokenBundle:
    async with httpx.AsyncClient(timeout=15.0) as client:
        response = await client.post(
            _TOKEN_URL,
            data={
                "code": code,
                "client_id": settings.youtube_client_id.strip(),
                "client_secret": settings.youtube_client_secret.strip(),
                "redirect_uri": redirect_uri,
                "grant_type": "authorization_code",
            },
        )
        if response.status_code >= 400:
            raise ValidationError("YouTube OAuth token exchange failed.")
        data = response.json()
    access_token = data.get("access_token")
    if not access_token:
        raise ValidationError("YouTube OAuth response did not include an access token.")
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


async def _default_search_videos(
    query: str,
    access_token: str | None,
    limit: int,
    language_code: str,
) -> list[NormalizedExternalItem]:
    api_key = settings.youtube_api_key.strip()
    if not access_token and not api_key:
        return []

    headers: dict[str, str] = {}
    base_params: dict[str, Any] = {}
    if access_token:
        headers["Authorization"] = f"Bearer {access_token}"
    else:
        base_params["key"] = api_key

    search_params = {
        **base_params,
        "part": "snippet",
        "type": "video",
        "videoEmbeddable": "true",
        "safeSearch": "moderate",
        "relevanceLanguage": (language_code or "en").split("-")[0].lower()[:10],
        "maxResults": max(1, min(15, limit)),
        "q": query.strip(),
    }

    try:
        async with httpx.AsyncClient(timeout=12.0) as client:
            search_resp = await client.get(_SEARCH_URL, params=search_params, headers=headers)
            if search_resp.status_code >= 400:
                logger.warning("YouTube search API returned HTTP %d", search_resp.status_code)
                return []
            search_data = search_resp.json()

            raw_items = search_data.get("items") or []
            video_ids: list[str] = []
            for entry in raw_items:
                vid = (entry.get("id") or {}).get("videoId")
                if isinstance(vid, str) and vid:
                    video_ids.append(vid)

            durations: dict[str, int | None] = {}
            if video_ids:
                details_resp = await client.get(
                    _VIDEOS_URL,
                    params={
                        **base_params,
                        "part": "contentDetails,snippet",
                        "id": ",".join(video_ids),
                    },
                    headers=headers,
                )
                if details_resp.status_code < 400:
                    for v_entry in details_resp.json().get("items") or []:
                        vid = v_entry.get("id")
                        iso = (v_entry.get("contentDetails") or {}).get("duration")
                        if isinstance(vid, str):
                            durations[vid] = parse_iso8601_duration(iso)
    except httpx.HTTPError as exc:
        logger.warning("YouTube Data API v3 request failed: %s", exc)
        return []

    results: list[NormalizedExternalItem] = []
    for entry in raw_items:
        video_id = (entry.get("id") or {}).get("videoId")
        snippet = entry.get("snippet") or {}
        title = str(snippet.get("title") or "").strip()
        if not video_id or not title:
            continue
        thumbs = snippet.get("thumbnails") or {}
        thumb_url = (
            (thumbs.get("high") or {}).get("url")
            or (thumbs.get("medium") or {}).get("url")
            or (thumbs.get("default") or {}).get("url")
        )
        results.append(
            NormalizedExternalItem(
                provider="youtube",
                provider_content_id=str(video_id),
                title=title[:240],
                description=str(snippet.get("description") or "").strip()[:500] or None,
                content_type="video",
                category="educational_podcasts",
                topics=[],
                language=(language_code or "en").split("-")[0].lower()[:10],
                duration_seconds=durations.get(str(video_id)),
                creator=str(snippet.get("channelTitle") or "").strip() or None,
                thumbnail_url=thumb_url,
                external_url=f"https://www.youtube.com/watch?v={video_id}",
                playback_capability="external_handoff",
                metadata={
                    "channel_id": snippet.get("channelId"),
                    "published_at": snippet.get("publishedAt"),
                },
            )
        )
    return results


class YouTubeProvider(ContentProvider):
    """Official YouTube Data API v3 adapter honoring YouTube ToS limitations."""

    _DESCRIPTOR = ProviderDescriptor(
        provider="youtube",
        display_name="YouTube",
        category="video",
        auth_type=ProviderAuthType.OAUTH2,
        capabilities=(
            ProviderCapability.AUTHENTICATION,
            ProviderCapability.CONTENT_SEARCH,
            ProviderCapability.METADATA_RETRIEVAL,
            ProviderCapability.PLAYLIST_ACCESS,
            ProviderCapability.DEEP_LINKING,
            ProviderCapability.CONTENT_SHARING,
        ),
        limitations=(
            "YouTube Terms of Service prohibit background audio extraction and third-party audio playback.",
            "SleepFlow opens YouTube content via external app handoff / deep link only.",
            "Watch history is not exposed by the YouTube Data API v3.",
        ),
        playback_mode="external_handoff",
        description="Read-only playlist & video search with safe external YouTube handoff.",
        supports_connect=True,
        oauth_scopes=_SCOPES,
        setup_hint=(
            "Set YOUTUBE_API_KEY (for Exhausted Mode search) or "
            "YOUTUBE_CLIENT_ID and YOUTUBE_CLIENT_SECRET (for OAuth) in backend/.env."
        ),
    )

    def __init__(
        self,
        token_exchanger: YouTubeTokenExchanger | None = None,
        search_fetcher: YouTubeSearchFetcher | None = None,
    ) -> None:
        self._token_exchanger = token_exchanger or _default_exchange_code
        self._search_fetcher = search_fetcher

    @property
    def descriptor(self) -> ProviderDescriptor:
        return self._DESCRIPTOR

    def is_configured(self) -> bool:
        return settings.is_youtube_configured

    def has_search_capability(self, *, access_token: str | None = None) -> bool:
        return bool(
            self._search_fetcher is not None
            or access_token
            or settings.is_youtube_search_configured
        )

    async def build_authorization_url(self, *, state: str, redirect_uri: str) -> str:
        if not self.is_configured():
            raise ServiceUnavailableError(
                "YouTube OAuth is not configured on this server. "
                "Set YOUTUBE_CLIENT_ID and YOUTUBE_CLIENT_SECRET in backend/.env."
            )
        params = {
            "client_id": settings.youtube_client_id.strip(),
            "redirect_uri": redirect_uri,
            "response_type": "code",
            "scope": " ".join(_SCOPES),
            "access_type": "offline",
            "prompt": "consent",
            "state": state,
        }
        return f"{_AUTH_URL}?{urlencode(params)}"

    async def exchange_code(self, *, code: str, redirect_uri: str) -> OAuthTokenBundle:
        if not self.is_configured():
            raise ServiceUnavailableError(
                "YouTube OAuth is not configured on this server."
            )
        return await self._token_exchanger(code, redirect_uri)

    async def search_content(
        self,
        query: str,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
        limit: int = 10,
    ) -> list[NormalizedExternalItem]:
        cleaned_query = query.strip()
        if not cleaned_query:
            return []
        lang = str((provider_config or {}).get("language_code") or "en")
        if self._search_fetcher is not None:
            return await self._search_fetcher(cleaned_query, access_token, limit, lang)
        return await _default_search_videos(cleaned_query, access_token, limit, lang)
