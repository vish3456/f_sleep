"""Zero-OAuth RSS 2.0 / Atom podcast feed provider with SSRF and XXE protection."""

import hashlib
import html
import re
import xml.etree.ElementTree as ET
from collections.abc import Awaitable, Callable
from typing import Any
from urllib.parse import urlparse

import httpx

from app.core.exceptions import ValidationError
from app.integrations.base_provider import (
    ContentProvider,
    NormalizedExternalItem,
    ProviderAuthType,
    ProviderCapability,
    ProviderDescriptor,
)
from app.services.content.shared_content_service import is_safe_public_url

FeedFetcher = Callable[[str], Awaitable[str]]

_MAX_FEED_BYTES = 2 * 1024 * 1024
_DANGEROUS_XML_DECL = re.compile(r"<!\s*(DOCTYPE|ENTITY)\b", re.IGNORECASE)
_HTML_TAG_RE = re.compile(r"<[^>]+>")
_SPACE_RE = re.compile(r"\s+")


def _strip_html(raw: str | None) -> str | None:
    if not raw:
        return None
    cleaned = _HTML_TAG_RE.sub(" ", raw)
    cleaned = html.unescape(cleaned)
    cleaned = _SPACE_RE.sub(" ", cleaned).strip()
    return cleaned[:500] if cleaned else None


def _local_name(tag: str) -> str:
    return tag.split("}", 1)[-1].lower() if "}" in tag else tag.lower()


def _parse_duration_seconds(raw: str | None) -> int | None:
    if not raw:
        return None
    text = raw.strip()
    if text.isdigit():
        value = int(text)
        return value if value > 0 else None
    parts = text.split(":")
    if all(p.isdigit() for p in parts) and len(parts) in (2, 3):
        nums = [int(p) for p in parts]
        if len(nums) == 2:
            total = nums[0] * 60 + nums[1]
        else:
            total = nums[0] * 3600 + nums[1] * 60 + nums[2]
        return total if total > 0 else None
    return None


def _child_text(elem: ET.Element, *names: str) -> str | None:
    targets = {n.lower() for n in names}
    for child in elem:
        if _local_name(child.tag) in targets and child.text and child.text.strip():
            return child.text.strip()
    return None


def parse_podcast_feed_xml(xml_text: str, feed_url: str) -> tuple[str, list[NormalizedExternalItem]]:
    """Parse RSS 2.0 or Atom XML safely (rejecting DTD/ENTITY declarations)."""
    if not xml_text or not xml_text.strip():
        raise ValidationError("Podcast feed returned empty XML content.")
    if _DANGEROUS_XML_DECL.search(xml_text):
        raise ValidationError("Podcast feed XML contains forbidden DTD or entity declarations.")

    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError as exc:
        raise ValidationError(f"Podcast feed is not valid XML: {exc}") from exc

    root_name = _local_name(root.tag)
    items: list[NormalizedExternalItem] = []

    if root_name == "rss" or any(_local_name(c.tag) == "channel" for c in root):
        channel = next((c for c in root if _local_name(c.tag) == "channel"), root)
        feed_title = _strip_html(_child_text(channel, "title")) or urlparse(feed_url).netloc or "Podcast Feed"
        feed_lang = (_child_text(channel, "language") or "en").split("-")[0].lower()[:10] or "en"

        for entry in channel:
            if _local_name(entry.tag) != "item":
                continue
            title = _strip_html(_child_text(entry, "title"))
            if not title:
                continue
            description = _strip_html(_child_text(entry, "description", "summary", "encoded"))
            link = _child_text(entry, "link")
            guid = _child_text(entry, "guid") or link or title
            author = _strip_html(_child_text(entry, "author", "creator"))
            duration_s = _parse_duration_seconds(_child_text(entry, "duration"))

            audio_url: str | None = None
            thumb_url: str | None = None
            for child in entry:
                cname = _local_name(child.tag)
                if cname == "enclosure":
                    enc_url = child.attrib.get("url", "").strip()
                    enc_type = child.attrib.get("type", "").lower()
                    if enc_url.startswith(("http://", "https://")) and (
                        not enc_type or "audio" in enc_type or enc_url.lower().endswith((".mp3", ".m4a", ".ogg", ".wav"))
                    ):
                        audio_url = enc_url
                elif cname == "image":
                    href = child.attrib.get("href", "").strip()
                    if href.startswith(("http://", "https://")):
                        thumb_url = href

            stable_id = hashlib.sha256(f"{feed_url}::{guid}".encode("utf-8")).hexdigest()[:24]
            items.append(
                NormalizedExternalItem(
                    provider="rss_podcast",
                    provider_content_id=stable_id,
                    title=title[:240],
                    description=description,
                    content_type="podcast",
                    category="educational_podcasts",
                    topics=["podcast", "audio"],
                    language=feed_lang,
                    duration_seconds=duration_s,
                    creator=author or feed_title,
                    thumbnail_url=thumb_url,
                    external_url=link or audio_url or feed_url,
                    audio_url=audio_url,
                    playback_capability="native_audio" if audio_url else "external_handoff",
                    metadata={"feed_title": feed_title, "feed_url": feed_url},
                )
            )
        return feed_title[:120], items

    if root_name == "feed":
        feed_title = _strip_html(_child_text(root, "title")) or urlparse(feed_url).netloc or "Atom Feed"
        for entry in root:
            if _local_name(entry.tag) != "entry":
                continue
            title = _strip_html(_child_text(entry, "title"))
            if not title:
                continue
            description = _strip_html(_child_text(entry, "summary", "content"))
            entry_id = _child_text(entry, "id") or title
            link: str | None = None
            audio_url = None
            for child in entry:
                if _local_name(child.tag) == "link":
                    href = child.attrib.get("href", "").strip()
                    rel = child.attrib.get("rel", "alternate").lower()
                    ltype = child.attrib.get("type", "").lower()
                    if rel == "enclosure" and href.startswith(("http://", "https://")) and "audio" in ltype:
                        audio_url = href
                    elif not link and href.startswith(("http://", "https://")):
                        link = href

            stable_id = hashlib.sha256(f"{feed_url}::{entry_id}".encode("utf-8")).hexdigest()[:24]
            items.append(
                NormalizedExternalItem(
                    provider="rss_podcast",
                    provider_content_id=stable_id,
                    title=title[:240],
                    description=description,
                    content_type="podcast" if audio_url else "article",
                    category="educational_podcasts" if audio_url else "general_knowledge",
                    topics=["podcast" if audio_url else "feed"],
                    language="en",
                    duration_seconds=None,
                    creator=feed_title,
                    external_url=link or audio_url or feed_url,
                    audio_url=audio_url,
                    playback_capability="native_audio" if audio_url else "external_handoff",
                    metadata={"feed_title": feed_title, "feed_url": feed_url},
                )
            )
        return feed_title[:120], items

    raise ValidationError("URL does not appear to be a valid RSS 2.0 or Atom feed.")


async def default_feed_fetcher(url: str) -> str:
    if not is_safe_public_url(url):
        raise ValidationError("Only public http/https RSS feed URLs are allowed.")
    async with httpx.AsyncClient(timeout=10.0, follow_redirects=True) as client:
        response = await client.get(
            url,
            headers={"User-Agent": "SleepFlow/1.0 (Podcast Feed Reader)"},
        )
        if not is_safe_public_url(str(response.url)):
            raise ValidationError("RSS feed redirected to a non-public address.")
        response.raise_for_status()
        if len(response.content) > _MAX_FEED_BYTES:
            raise ValidationError("Podcast feed exceeds maximum allowed size (2 MB).")
        return response.text


class RssPodcastProvider(ContentProvider):
    """Connects any public RSS 2.0 or Atom podcast feed with zero OAuth required."""

    _DESCRIPTOR = ProviderDescriptor(
        provider="rss_podcast",
        display_name="RSS & Podcasts",
        category="podcast",
        auth_type=ProviderAuthType.RSS_URL,
        capabilities=(
            ProviderCapability.CONTENT_DISCOVERY,
            ProviderCapability.CONTENT_SEARCH,
            ProviderCapability.METADATA_RETRIEVAL,
            ProviderCapability.DEEP_LINKING,
            ProviderCapability.CONTENT_SHARING,
        ),
        limitations=(
            "Supports public, unauthenticated RSS 2.0 and Atom feeds only (no paywalled feeds).",
            "Episodes with public audio enclosures can be opened directly; feed parsing caps at 2 MB.",
        ),
        playback_mode="audio_stream_or_handoff",
        description="Subscribe to any public bedtime podcast or calm educational RSS feed.",
        supports_connect=True,
        setup_hint="Paste a public https:// RSS or Atom feed URL to connect immediately.",
    )

    def __init__(self, feed_fetcher: FeedFetcher | None = None) -> None:
        self._feed_fetcher = feed_fetcher or default_feed_fetcher

    @property
    def descriptor(self) -> ProviderDescriptor:
        return self._DESCRIPTOR

    def is_configured(self) -> bool:
        return True

    def _validate_url(self, feed_url: str) -> str:
        cleaned = feed_url.strip()
        parsed = urlparse(cleaned)
        if parsed.scheme not in {"http", "https"} or not parsed.netloc:
            raise ValidationError("Provide a valid http or https RSS feed URL.")
        if not is_safe_public_url(cleaned):
            raise ValidationError(
                "Private, loopback, and local network RSS feed URLs are blocked for security."
            )
        return cleaned

    async def validate_feed(self, feed_url: str) -> tuple[str, int]:
        cleaned = self._validate_url(feed_url)
        try:
            xml_text = await self._feed_fetcher(cleaned)
        except ValidationError:
            raise
        except httpx.HTTPError as exc:
            raise ValidationError(f"Could not fetch RSS feed: {exc}") from exc
        title, items = parse_podcast_feed_xml(xml_text, cleaned)
        return title, len(items)

    async def discover_content(
        self,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
        limit: int = 10,
    ) -> list[NormalizedExternalItem]:
        feed_url = str((provider_config or {}).get("feed_url") or "").strip()
        if not feed_url:
            return []
        cleaned = self._validate_url(feed_url)
        try:
            xml_text = await self._feed_fetcher(cleaned)
        except ValidationError:
            raise
        except httpx.HTTPError as exc:
            raise ValidationError(f"Could not fetch RSS feed: {exc}") from exc
        _, items = parse_podcast_feed_xml(xml_text, cleaned)
        return items[: max(1, min(50, limit))]

    async def search_content(
        self,
        query: str,
        *,
        access_token: str | None = None,
        provider_config: dict[str, Any] | None = None,
        limit: int = 10,
    ) -> list[NormalizedExternalItem]:
        items = await self.discover_content(
            access_token=access_token,
            provider_config=provider_config,
            limit=50,
        )
        needle = query.strip().lower()
        if not needle:
            return items[: max(1, min(50, limit))]
        matched = [
            item
            for item in items
            if needle in item.title.lower() or needle in (item.description or "").lower()
        ]
        return matched[: max(1, min(50, limit))]
