import html
import ipaddress
import logging
import re
from collections.abc import Awaitable, Callable
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any
from urllib.parse import parse_qsl, urlencode, urlparse, urlunparse
from uuid import UUID, uuid4

import httpx
from fastapi import Depends

from app.core.exceptions import NotFoundError, ValidationError
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.saved_content_repository import (
    SavedContentRepository,
    get_saved_content_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.shared_content import (
    BedtimeSuitability,
    PlaybackCapability,
    SavedContentCreateRequest,
    SavedContentDeleteResponse,
    SavedContentItemResponse,
    SavedContentListResponse,
    SavedContentUpdateRequest,
    SharedContentCreateRequest,
)

logger = logging.getLogger("sleepflow.shared_content")

_TRACKING_PARAMS: frozenset[str] = frozenset(
    {
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "si", "feature", "ref", "ref_src", "fbclid", "gclid", "igsh", "s", "t",
    }
)
_URL_REGEX = re.compile(r"(https?://[^\s<>\"']+)", re.IGNORECASE)
_FORBIDDEN_SCHEME_REGEX = re.compile(r"\b(file|javascript|ftp|data|vbscript)://|\bjavascript:", re.IGNORECASE)

_CATEGORY_KEYWORDS: list[tuple[tuple[str, ...], str]] = [
    (("space", "astronomy", "nasa", "galaxy", "planet", "cosmos", "stars", "moon", "black hole", "अंतरिक्ष", "तारे"), "space_and_astronomy"),
    (("science", "physics", "biology", "quantum", "chemistry", "tech", "ai ", "programming", "विज्ञान"), "science_and_technology"),
    (("history", "ancient", "century", "archaeology", "empire", "civilization", "इतिहास"), "history"),
    (("mystery", "unsolved", "puzzle", "detective", "enigma", "रहस्य"), "mystery"),
    (("nature", "wildlife", "forest", "ocean", "bird", "rain", "national park", "earth", "प्रकृति", "जंगल"), "nature_and_wildlife"),
    (("philosophy", "stoic", "ethics", "wisdom", "marcus aurelius", "meditation", "mindfulness", "दर्शन"), "philosophy"),
    (("psychology", "sleep", "brain", "anxiety", "habits", "calm", "breathing", "therapy", "मनोविज्ञान"), "psychology"),
    (("mythology", "myth", "folklore", "legend", "greek myth", "norse", "पौराणिक"), "mythology"),
    (("podcast", "episode", "show", "listen", "पॉडकास्ट"), "educational_podcasts"),
    (("story", "fiction", "novel", "tale", "chapter", "audiobook", "book", "कहानी"), "fiction_and_storytelling"),
]

_LOW_SUITABILITY_KEYWORDS = (
    "breaking news", "shocking", "horror", "gore", "murder", "jumpscare",
    "screaming", "debate", "argument", "election war", "crash", "extreme workout",
    "hiit", "disaster", "terrifying", "nightmare",
)
_HIGH_SUITABILITY_KEYWORDS = (
    "sleep", "bedtime", "calm", "relax", "soothing", "ambient", "rain", "gentle",
    "quiet", "meditation", "nature", "stars", "astronomy", "history", "peaceful",
    "शांत", "नींद", "सुकून",
)


@dataclass(frozen=True)
class FetchedMetadata:
    title: str | None = None
    description: str | None = None
    creator: str | None = None
    thumbnail_url: str | None = None
    duration_seconds: int | None = None
    accessible: bool = True
    extra: dict[str, Any] = field(default_factory=dict)


MetadataFetcher = Callable[[str, str], Awaitable[FetchedMetadata]]


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


def extract_url(url: str | None, shared_text: str | None) -> str | None:
    """Extract and validate an http/https URL; reject dangerous schemes."""
    candidate = (url or "").strip()
    raw_text = (shared_text or "").strip()

    if candidate:
        if _FORBIDDEN_SCHEME_REGEX.match(candidate):
            raise ValidationError("Only http and https URLs are supported.")
        parsed = urlparse(candidate)
        if parsed.scheme not in {"http", "https"} or not parsed.netloc:
            raise ValidationError("Invalid shared URL. Provide a valid http or https link.")
        return candidate

    if raw_text:
        if _FORBIDDEN_SCHEME_REGEX.search(raw_text) and not _URL_REGEX.search(raw_text):
            raise ValidationError("Only http and https URLs are supported.")
        match = _URL_REGEX.search(raw_text)
        if match:
            found = match.group(1).rstrip(").,;!?")
            parsed = urlparse(found)
            if parsed.scheme in {"http", "https"} and parsed.netloc:
                return found
    return None


def is_safe_public_url(url: str) -> bool:
    """SSRF guard blocking loopback, private RFC1918, link-local, and .local hosts."""
    try:
        parsed = urlparse(url)
        host = (parsed.hostname or "").strip().lower()
        if not host or host == "localhost" or host.endswith(".local") or host.endswith(".internal"):
            return False
        try:
            ip = ipaddress.ip_address(host)
            return not (ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved or ip.is_multicast)
        except ValueError:
            # Domain name (not raw IP literal)
            return "." in host
    except Exception:
        return False


def normalize_url_and_detect_provider(url: str) -> tuple[str, str, str | None, str, PlaybackCapability]:
    """Strip tracking params and detect provider/content_type/playback_capability."""
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower().removeprefix("www.").removeprefix("m.")
    kept_query = [
        (k, v)
        for k, v in parse_qsl(parsed.query, keep_blank_values=False)
        if k.lower() not in _TRACKING_PARAMS
    ]
    kept_query.sort()
    clean_path = parsed.path.rstrip("/") or "/"
    normalized_url = urlunparse(
        (parsed.scheme.lower(), parsed.netloc.lower(), clean_path, "", urlencode(kept_query), "")
    )

    query_map = dict(kept_query)
    provider = "web"
    provider_content_id: str | None = None
    content_type = "article"
    capability = PlaybackCapability.READ_ALOUD

    if host in {"youtube.com", "youtu.be", "music.youtube.com"}:
        provider = "youtube"
        content_type = "video"
        capability = PlaybackCapability.EXTERNAL_HANDOFF
        if host == "youtu.be":
            provider_content_id = clean_path.lstrip("/").split("/")[0] or None
        elif clean_path == "/watch":
            provider_content_id = query_map.get("v")
        elif "/shorts/" in clean_path or "/live/" in clean_path:
            provider_content_id = clean_path.split("/")[-1] or None
    elif host in {"open.spotify.com", "spotify.link"}:
        provider = "spotify"
        capability = PlaybackCapability.EXTERNAL_HANDOFF
        parts = [p for p in clean_path.split("/") if p]
        if len(parts) >= 2:
            kind, pid = parts[0], parts[1]
            provider_content_id = pid
            content_type = "podcast" if kind in {"episode", "show"} else "audio"
        else:
            content_type = "audio"
    elif host in {"reddit.com", "old.reddit.com", "redd.it"}:
        provider = "reddit"
        content_type = "post"
        capability = PlaybackCapability.READ_ALOUD
        if "/comments/" in clean_path:
            after = clean_path.split("/comments/")[1]
            provider_content_id = after.split("/")[0] or None
        elif host == "redd.it":
            provider_content_id = clean_path.lstrip("/") or None
    elif "audible." in host:
        provider = "audible"
        content_type = "audiobook"
        capability = PlaybackCapability.EXTERNAL_HANDOFF
    elif "kindle." in host or ("amazon." in host and "/dp/" in clean_path):
        provider = "kindle"
        content_type = "article"
        capability = PlaybackCapability.EXTERNAL_HANDOFF
    elif clean_path.endswith((".rss", ".xml", ".atom")) or "podcasts.apple.com" in host or "pocketcasts" in host:
        provider = "podcast"
        content_type = "podcast"
        capability = PlaybackCapability.EXTERNAL_HANDOFF
    elif clean_path.endswith((".mp3", ".m4a", ".wav", ".ogg")):
        provider = "podcast"
        content_type = "audio"
        capability = PlaybackCapability.EXTERNAL_HANDOFF

    return normalized_url, provider, provider_content_id, content_type, capability


def _extract_meta_tag(page_html: str, name: str) -> str | None:
    pattern = re.compile(
        rf'<meta[^>]+(?:property|name)=["\']{re.escape(name)}["\'][^>]+content=["\']([^"\']+)["\']',
        re.IGNORECASE,
    )
    match = pattern.search(page_html)
    if match:
        return html.unescape(match.group(1)).strip()[:500]
    rev_pattern = re.compile(
        rf'<meta[^>]+content=["\']([^"\']+)["\'][^>]+(?:property|name)=["\']{re.escape(name)}["\']',
        re.IGNORECASE,
    )
    rev_match = rev_pattern.search(page_html)
    return html.unescape(rev_match.group(1)).strip()[:500] if rev_match else None


async def default_fetch_url_metadata(url: str, provider: str) -> FetchedMetadata:
    """Safely fetch public oEmbed or OpenGraph metadata with strict SSRF & size caps."""
    if not is_safe_public_url(url):
        return FetchedMetadata(accessible=False, extra={"reason": "blocked_non_public_host"})

    try:
        async with httpx.AsyncClient(timeout=4.0, follow_redirects=True) as client:
            if provider == "youtube":
                resp = await client.get(
                    "https://www.youtube.com/oembed", params={"url": url, "format": "json"}
                )
                if resp.status_code == 200:
                    data = resp.json()
                    return FetchedMetadata(
                        title=str(data.get("title") or "").strip()[:240] or None,
                        creator=str(data.get("author_name") or "").strip()[:120] or None,
                        thumbnail_url=data.get("thumbnail_url"),
                        accessible=True,
                        extra={"source": "youtube_oembed"},
                    )
                return FetchedMetadata(accessible=False, extra={"http_status": resp.status_code})

            if provider == "spotify":
                resp = await client.get("https://open.spotify.com/oembed", params={"url": url})
                if resp.status_code == 200:
                    data = resp.json()
                    return FetchedMetadata(
                        title=str(data.get("title") or "").strip()[:240] or None,
                        creator=str(data.get("provider_name") or "Spotify").strip()[:120] or None,
                        thumbnail_url=data.get("thumbnail_url"),
                        accessible=True,
                        extra={"source": "spotify_oembed"},
                    )
                return FetchedMetadata(accessible=False, extra={"http_status": resp.status_code})

            resp = await client.get(url, headers={"User-Agent": "SleepFlowMetadataBot/1.0"})
            if resp.status_code != 200:
                return FetchedMetadata(accessible=False, extra={"http_status": resp.status_code})

            chunk = resp.text[:65536]
            og_title = _extract_meta_tag(chunk, "og:title") or _extract_meta_tag(chunk, "twitter:title")
            if not og_title:
                title_match = re.search(r"<title[^>]*>(.*?)</title>", chunk, re.IGNORECASE | re.DOTALL)
                if title_match:
                    og_title = html.unescape(re.sub(r"\s+", " ", title_match.group(1))).strip()[:240]
            og_desc = _extract_meta_tag(chunk, "og:description") or _extract_meta_tag(chunk, "description")
            og_image = _extract_meta_tag(chunk, "og:image")
            og_author = _extract_meta_tag(chunk, "author") or _extract_meta_tag(chunk, "og:site_name")
            return FetchedMetadata(
                title=og_title or None,
                description=og_desc or None,
                creator=og_author or None,
                thumbnail_url=og_image or None,
                accessible=bool(og_title or og_desc),
                extra={"source": "opengraph"},
            )
    except Exception as exc:
        logger.debug("Shared URL metadata unavailable for %s: %s", url, exc)
        return FetchedMetadata(accessible=False, extra={"reason": "fetch_unavailable"})


def classify_shared_content(
    *,
    title: str,
    description: str | None,
    raw_text: str | None,
    provider: str,
) -> tuple[str, list[str], str, BedtimeSuitability, str | None]:
    """Deterministic classification into category, topics, language, and bedtime suitability."""
    combined = " ".join(p for p in (title, description or "", raw_text or "") if p).strip()
    lowered = combined.lower()

    language = "hi" if any("\u0900" <= ch <= "\u097f" for ch in combined) else "en"

    matched_category = "educational_podcasts" if provider == "podcast" else "general_knowledge"
    topics: list[str] = []
    for keywords, category in _CATEGORY_KEYWORDS:
        hits = [kw.strip() for kw in keywords if kw in lowered]
        if hits:
            if matched_category in {"general_knowledge", "educational_podcasts"}:
                matched_category = category
            for h in hits:
                if h not in topics:
                    topics.append(h)

    if not topics:
        topics = [matched_category.replace("_", " ")]
    topics = topics[:6]

    if any(kw in lowered for kw in _LOW_SUITABILITY_KEYWORDS):
        suitability = BedtimeSuitability.LOW
        note = "This item looks stimulating or tense — consider saving it for daytime instead of bedtime."
    elif any(kw in lowered for kw in _HIGH_SUITABILITY_KEYWORDS) or provider in {"podcast", "audible"}:
        suitability = BedtimeSuitability.HIGH
        note = "Looks calm and well-suited for unwinding before sleep."
    else:
        suitability = BedtimeSuitability.MEDIUM
        note = "Moderate tone — confirm topics if you want it to guide bedtime picks."

    return matched_category, topics, language, suitability, note


def _to_response(doc: dict[str, Any], *, is_duplicate: bool = False) -> SavedContentItemResponse:
    meta = dict(doc.get("provider_metadata") or {})
    return SavedContentItemResponse(
        saved_id=UUID(doc["_id"]),
        provider=doc["provider"],
        provider_content_id=doc.get("provider_content_id"),
        external_url=doc.get("external_url"),
        title=doc["title"],
        description=doc.get("description"),
        creator=doc.get("creator"),
        thumbnail_url=doc.get("thumbnail_url"),
        content_type=doc["content_type"],
        category=doc["category"],
        topics=list(doc.get("topics") or []),
        language=doc.get("language_code", "en"),
        duration_seconds=doc.get("duration_seconds"),
        bedtime_suitability=BedtimeSuitability(doc.get("bedtime_suitability", "medium")),
        suitability_note=doc.get("suitability_note"),
        playback_capability=PlaybackCapability(doc.get("playback_capability", "external_handoff")),
        influence_recommendations=bool(doc.get("influence_recommendations", False)),
        user_confirmed_topics=bool(doc.get("user_confirmed_topics", False)),
        is_duplicate=is_duplicate,
        metadata_accessible=bool(meta.get("metadata_accessible", True)),
        provider_metadata=meta,
        created_at=doc["created_at"],
        updated_at=doc["updated_at"],
    )


class SharedContentService:
    """Orchestrates Share-to-SleepFlow URL normalization, classification, dedup & Saved Library."""

    def __init__(
        self,
        *,
        saved_repo: SavedContentRepository,
        content_repo: ContentRepository,
        user_repo: UserRepository,
        metadata_fetcher: MetadataFetcher | None = None,
    ) -> None:
        self._saved_repo = saved_repo
        self._content_repo = content_repo
        self._user_repo = user_repo
        self._metadata_fetcher = metadata_fetcher or default_fetch_url_metadata

    async def _nudge_interest(self, user_id: UUID, category: str, delta: float = 0.05) -> None:
        docs = await self._user_repo.get_interests(user_id)
        current_map = {d["interest_key"]: float(d.get("preference_score", 0.7)) for d in docs}
        if category not in current_map:
            current_map[category] = 0.65
            await self._user_repo.replace_interests(user_id, sorted(current_map.keys()))
            return
        # Gently reinforce existing consented interest via direct collection update
        new_score = round(max(0.05, min(1.0, current_map[category] + delta)), 3)
        await self._user_repo._db["user_interests"].update_one(
            self._user_repo._interests_guard.scoped_filter(user_id, {"interest_key": category}),
            {"$set": {"preference_score": new_score}},
        )

    async def ingest_shared(
        self, user_id: UUID, payload: SharedContentCreateRequest
    ) -> SavedContentItemResponse:
        extracted_url = extract_url(payload.url, payload.shared_text)
        now = _utc_now()

        if extracted_url:
            normalized_url, provider, provider_content_id, content_type, capability = (
                normalize_url_and_detect_provider(extracted_url)
            )
            existing = await self._saved_repo.find_by_normalized_url(user_id, normalized_url)
            if existing is None and provider_content_id:
                existing = await self._saved_repo.find_by_provider_content_id(
                    user_id, provider, provider_content_id
                )
            if existing is not None:
                return _to_response(existing, is_duplicate=True)

            fetched = await self._metadata_fetcher(extracted_url, provider)
            resolved_title = (
                (payload.title or "").strip()
                or fetched.title
                or f"Shared from {provider.title()}"
            )[:240]
            category, topics, language, suitability, note = classify_shared_content(
                title=resolved_title,
                description=fetched.description,
                raw_text=payload.shared_text,
                provider=provider,
            )
            metadata_accessible = fetched.accessible
            provider_meta = {**fetched.extra, "metadata_accessible": metadata_accessible}
            doc: dict[str, Any] = {
                "_id": str(uuid4()),
                "provider": provider,
                "provider_content_id": provider_content_id,
                "external_url": extracted_url,
                "normalized_url": normalized_url,
                "title": resolved_title,
                "description": fetched.description,
                "creator": fetched.creator,
                "thumbnail_url": fetched.thumbnail_url,
                "content_type": content_type,
                "category": category,
                "topics": topics,
                "language_code": language,
                "duration_seconds": fetched.duration_seconds,
                "bedtime_suitability": suitability.value,
                "suitability_note": note,
                "playback_capability": capability.value,
                "influence_recommendations": bool(payload.influence_recommendations),
                "user_confirmed_topics": False,
                "raw_shared_text": (payload.shared_text or "").strip() or None,
                "provider_metadata": provider_meta,
                "created_at": now,
                "updated_at": now,
            }
        else:
            raw_text = (payload.shared_text or "").strip()
            resolved_title = (payload.title or raw_text.splitlines()[0])[:240]
            category, topics, language, suitability, note = classify_shared_content(
                title=resolved_title,
                description=raw_text[:500] if raw_text else None,
                raw_text=raw_text,
                provider="shared_note",
            )
            doc = {
                "_id": str(uuid4()),
                "provider": "shared_note",
                "provider_content_id": None,
                "external_url": None,
                "normalized_url": None,
                "title": resolved_title or "Shared bedtime note",
                "description": raw_text[:500] or None,
                "creator": None,
                "thumbnail_url": None,
                "content_type": "article",
                "category": category,
                "topics": topics,
                "language_code": language,
                "duration_seconds": None,
                "bedtime_suitability": suitability.value,
                "suitability_note": note,
                "playback_capability": PlaybackCapability.READ_ALOUD.value,
                "influence_recommendations": bool(payload.influence_recommendations),
                "user_confirmed_topics": False,
                "raw_shared_text": raw_text,
                "provider_metadata": {"metadata_accessible": True, "source": "plain_text"},
                "created_at": now,
                "updated_at": now,
            }

        saved_doc = await self._saved_repo.create_saved(user_id, doc)
        if payload.influence_recommendations:
            await self._nudge_interest(user_id, saved_doc["category"])
        return _to_response(saved_doc, is_duplicate=False)

    async def save_item(
        self, user_id: UUID, payload: SavedContentCreateRequest
    ) -> SavedContentItemResponse:
        if payload.content_id is not None:
            existing = await self._saved_repo.find_by_provider_content_id(
                user_id, "sleepflow", str(payload.content_id)
            )
            if existing is not None:
                return _to_response(existing, is_duplicate=True)

            item_doc = await self._content_repo.get_published_content_by_id(payload.content_id)
            if item_doc is None:
                raise NotFoundError("Content item not found.")

            now = _utc_now()
            doc = {
                "_id": str(uuid4()),
                "provider": "sleepflow",
                "provider_content_id": str(payload.content_id),
                "external_url": None,
                "normalized_url": None,
                "title": item_doc["title"],
                "description": item_doc.get("description"),
                "creator": item_doc.get("source_name") or "SleepFlow",
                "thumbnail_url": None,
                "content_type": item_doc.get("content_type", "story"),
                "category": item_doc["category"],
                "topics": [item_doc["category"].replace("_", " ")],
                "language_code": item_doc.get("language_code", "en"),
                "duration_seconds": item_doc.get("duration_seconds"),
                "bedtime_suitability": BedtimeSuitability.HIGH.value,
                "suitability_note": "Created specifically for calm bedtime listening.",
                "playback_capability": PlaybackCapability.NATIVE_AUDIO.value,
                "influence_recommendations": bool(payload.influence_recommendations),
                "user_confirmed_topics": True,
                "raw_shared_text": None,
                "provider_metadata": {
                    "metadata_accessible": True,
                    "source_type": item_doc.get("source_type"),
                },
                "created_at": now,
                "updated_at": now,
            }
            saved_doc = await self._saved_repo.create_saved(user_id, doc)
            if payload.influence_recommendations:
                await self._nudge_interest(user_id, saved_doc["category"])
            return _to_response(saved_doc, is_duplicate=False)

        shared_req = SharedContentCreateRequest(
            url=payload.url,
            shared_text=payload.shared_text or payload.title,
            title=payload.title,
            influence_recommendations=payload.influence_recommendations,
        )
        saved = await self.ingest_shared(user_id, shared_req)
        if payload.category is not None or payload.topics:
            return await self.update_saved(
                user_id,
                saved.saved_id,
                SavedContentUpdateRequest(
                    category=payload.category,
                    topics=payload.topics or None,
                    user_confirmed_topics=True,
                ),
            )
        return saved

    async def list_saved(
        self,
        user_id: UUID,
        *,
        provider: str | None = None,
        category: str | None = None,
        limit: int = 50,
    ) -> SavedContentListResponse:
        docs = await self._saved_repo.list_saved(
            user_id, provider=provider, category=category, limit=limit
        )
        items = [_to_response(doc) for doc in docs]
        return SavedContentListResponse(items=items, total=len(items))

    async def update_saved(
        self,
        user_id: UUID,
        saved_id: UUID,
        payload: SavedContentUpdateRequest,
    ) -> SavedContentItemResponse:
        existing = await self._saved_repo.get_saved(user_id, saved_id)
        if existing is None:
            raise NotFoundError("Saved item not found.")

        updates: dict[str, Any] = {}
        if payload.title is not None:
            updates["title"] = payload.title.strip()
        if payload.category is not None:
            updates["category"] = payload.category.value
        if payload.topics is not None:
            updates["topics"] = [t.strip().lower()[:64] for t in payload.topics if t.strip()][:10]
        if payload.influence_recommendations is not None:
            updates["influence_recommendations"] = bool(payload.influence_recommendations)
        if payload.user_confirmed_topics is not None:
            updates["user_confirmed_topics"] = bool(payload.user_confirmed_topics)

        prev_consent = bool(existing.get("influence_recommendations", False))
        updated = await self._saved_repo.update_saved(user_id, saved_id, updates) if updates else existing
        assert updated is not None

        if not prev_consent and bool(updated.get("influence_recommendations", False)):
            await self._nudge_interest(user_id, updated["category"])

        return _to_response(updated)

    async def delete_saved(self, user_id: UUID, saved_id: UUID) -> SavedContentDeleteResponse:
        deleted = await self._saved_repo.delete_saved(user_id, saved_id)
        if not deleted:
            raise NotFoundError("Saved item not found.")
        return SavedContentDeleteResponse(deleted=True, saved_id=saved_id)


def get_shared_content_service(
    saved_repo: SavedContentRepository = Depends(get_saved_content_repository),
    content_repo: ContentRepository = Depends(get_content_repository),
    user_repo: UserRepository = Depends(get_user_repository),
) -> SharedContentService:
    return SharedContentService(
        saved_repo=saved_repo,
        content_repo=content_repo,
        user_repo=user_repo,
    )
