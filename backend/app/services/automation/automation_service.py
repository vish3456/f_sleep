"""Universal Automation Engine — Exhausted Mode auto-YouTube picker & orchestrator."""

import logging
from dataclasses import dataclass
from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.exceptions import NotFoundError
from app.core.token_crypto import TokenCipher
from app.integrations.base_provider import NormalizedExternalItem
from app.integrations.registry import ProviderRegistry, get_provider_registry
from app.integrations.youtube.provider import YouTubeProvider, build_smart_search_url
from app.repositories.automation_repository import (
    AutomationRepository,
    get_automation_repository,
)
from app.repositories.integration_repository import (
    IntegrationRepository,
    get_integration_repository,
)
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.saved_content_repository import (
    SavedContentRepository,
    get_saved_content_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.automation import (
    AutomationCandidateResponse,
    AutomationEventItemResponse,
    AutomationEventsListResponse,
    AutomationExecuteRequest,
    AutomationExecuteResponse,
    AutomationMode,
    AutomationPlanRequest,
    AutomationPlanResponse,
    AutomationPreferencesResponse,
    AutomationPreferencesUpdateRequest,
    AutomationPreferredProvider,
    AutomationStatusResponse,
    AutomationStopResponse,
)
from app.services.intelligence.embeddings import (
    DeterministicHashEmbeddingProvider,
    EmbeddingProvider,
    cosine_similarity,
)

logger = logging.getLogger("sleepflow.automation")

_YOUTUBE_DISCLOSURE = (
    "YouTube opens in the YouTube app per YouTube Terms of Service. "
    "Switch to SleepFlow Native anytime for background audio with sleep timer fade."
)

_CALM_KEYWORDS = (
    "calm",
    "relax",
    "relaxing",
    "sleep",
    "bedtime",
    "ambient",
    "documentary",
    "peaceful",
    "gentle",
    "quiet",
    "soft",
    "rain",
    "nature",
    "space",
    "astronomy",
    "history",
    "story",
    "guided",
    "deep dive",
    "slow",
    "soothing",
    "शांत",
    "नींद",
    "सुकून",
    "कहानी",
)

_STIMULATING_KEYWORDS = (
    "breaking news",
    "shocking",
    "horror",
    "gore",
    "murder",
    "jumpscare",
    "prank",
    "screaming",
    "fight",
    "drama",
    "roast",
    "debate",
    "clickbait",
    "top 10 scary",
    "terrifying",
    "nightmare",
    "hiit",
    "extreme workout",
)

_UNSAFE_BLOCKLIST = ("gore", "murder tutorial", "self harm", "terrifying horror")

_SETUP_HINT = (
    "Add YOUTUBE_API_KEY in backend/.env (or connect YouTube OAuth in Connected Apps) "
    "to auto-pick a single video directly from YouTube."
)


@dataclass
class _UserInterestContext:
    language_code: str
    default_session_minutes: int
    max_video_duration_minutes: int
    top_topics: list[str]
    avoided_topics: list[str]
    preferred_creators: set[str]
    profile_vector: list[float]
    recent_picked_ids: set[str]
    profile_summary: str


def _humanize_topic(topic: str) -> str:
    return topic.replace("_", " ").replace("-", " ").strip()


def _prefs_to_response(doc: dict[str, Any]) -> AutomationPreferencesResponse:
    return AutomationPreferencesResponse(
        exhausted_mode_enabled=bool(doc.get("exhausted_mode_enabled", False)),
        automation_mode=AutomationMode(doc.get("automation_mode", "smart_hybrid")),
        preferred_provider=AutomationPreferredProvider(
            doc.get("preferred_provider", "youtube")
        ),
        auto_handoff_youtube=bool(doc.get("auto_handoff_youtube", True)),
        max_video_duration_minutes=int(doc.get("max_video_duration_minutes", 45)),
        allow_native_fallback=bool(doc.get("allow_native_fallback", True)),
        updated_at=doc.get("updated_at"),
    )


def _event_to_response(doc: dict[str, Any]) -> AutomationEventItemResponse:
    return AutomationEventItemResponse(
        event_id=UUID(str(doc["_id"])),
        automation_mode=AutomationMode(doc.get("automation_mode", "smart_hybrid")),
        trigger=str(doc.get("trigger", "exhausted_mode")),
        search_query=doc.get("search_query"),
        selected_provider=doc.get("selected_provider"),
        selected_content_id=doc.get("selected_content_id"),
        selected_title=doc.get("selected_title"),
        handoff_url=doc.get("handoff_url"),
        status=str(doc.get("status", "planned")),
        reason=doc.get("reason"),
        metadata=dict(doc.get("metadata") or {}),
        created_at=doc["created_at"],
    )


class AutomationService:
    """Builds user context, searches YouTube, ranks bedtime candidates, and orchestrates handoff."""

    def __init__(
        self,
        *,
        automation_repo: AutomationRepository,
        user_repo: UserRepository,
        intelligence_repo: IntelligenceRepository,
        saved_content_repo: SavedContentRepository,
        integration_repo: IntegrationRepository,
        registry: ProviderRegistry,
        embedding_provider: EmbeddingProvider | None = None,
        cipher: TokenCipher | None = None,
    ) -> None:
        self._automation_repo = automation_repo
        self._user_repo = user_repo
        self._intelligence_repo = intelligence_repo
        self._saved_content_repo = saved_content_repo
        self._integration_repo = integration_repo
        self._registry = registry
        self._embeddings = embedding_provider or DeterministicHashEmbeddingProvider()
        self._cipher = cipher or TokenCipher()

    def _get_youtube_provider(self) -> YouTubeProvider | None:
        try:
            provider = self._registry.get("youtube")
        except NotFoundError:
            return None
        return provider if isinstance(provider, YouTubeProvider) else None

    async def _resolve_youtube_access_token(self, user_id: UUID) -> tuple[str | None, bool]:
        conn = await self._integration_repo.get_connection(user_id, "youtube")
        if conn is None or conn.get("connection_status") != "connected":
            return None, False
        enc = conn.get("encrypted_access_token")
        if isinstance(enc, str) and enc:
            try:
                return self._cipher.decrypt(enc), True
            except Exception:
                logger.warning("Failed to decrypt YouTube token for user_id=%s", user_id)
                return None, False
        return None, True

    async def _build_user_interest_context(
        self, user_id: UUID, prefs_doc: dict[str, Any]
    ) -> _UserInterestContext:
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        language_code = str(settings_doc.get("language_code") or "en").lower()
        default_minutes = int(settings_doc.get("default_session_minutes") or 45)
        max_video_minutes = int(prefs_doc.get("max_video_duration_minutes") or default_minutes)

        profiles = await self._intelligence_repo.list_profiles(user_id, limit=50)
        explicit_interests = await self._user_repo.get_interests(user_id)
        saved_items = await self._saved_content_repo.list_saved(user_id, limit=40)
        recent_picked_ids = await self._automation_repo.get_recent_picked_content_ids(
            user_id, limit=15
        )

        topic_scores: dict[str, float] = {}
        avoided_topics: list[str] = []
        for prof in profiles:
            topic = str(prof.get("topic") or "").strip().lower()
            if not topic:
                continue
            if prof.get("is_avoided"):
                avoided_topics.append(topic)
            else:
                topic_scores[topic] = max(
                    topic_scores.get(topic, 0.0), float(prof.get("score") or 0.5)
                )

        for item in explicit_interests:
            key = str(item.get("interest_key") or "").strip().lower()
            if key and key not in avoided_topics:
                topic_scores[key] = max(
                    topic_scores.get(key, 0.0), float(item.get("preference_score") or 0.7)
                )

        preferred_creators: set[str] = set()
        saved_titles_text: list[str] = []
        for saved in saved_items:
            if saved.get("provider") == "youtube":
                creator = str(saved.get("creator") or "").strip().lower()
                if creator:
                    preferred_creators.add(creator)
                title = str(saved.get("title") or "").strip()
                if title:
                    saved_titles_text.append(title)
            if saved.get("influence_recommendations"):
                cat = str(saved.get("category") or "").strip().lower()
                if cat and cat not in avoided_topics:
                    topic_scores[cat] = max(topic_scores.get(cat, 0.0), 0.72)

        ranked_topics = [
            t for t, _ in sorted(topic_scores.items(), key=lambda kv: kv[1], reverse=True)
        ][:5]
        if not ranked_topics:
            ranked_topics = ["space_and_astronomy", "nature_and_wildlife"]

        profile_text = " ".join(
            [_humanize_topic(t) for t in ranked_topics] + saved_titles_text[:5]
        )
        profile_vector = await self._embeddings.embed_text(profile_text)

        top_labels = ", ".join(_humanize_topic(t) for t in ranked_topics[:2])
        summary = f"Based on your favorite topics ({top_labels}) and {max_video_minutes}-min calm fit."
        return _UserInterestContext(
            language_code=language_code,
            default_session_minutes=default_minutes,
            max_video_duration_minutes=max_video_minutes,
            top_topics=ranked_topics,
            avoided_topics=sorted(set(avoided_topics)),
            preferred_creators=preferred_creators,
            profile_vector=profile_vector,
            recent_picked_ids=recent_picked_ids,
            profile_summary=summary,
        )

    def _build_search_query(
        self, ctx: _UserInterestContext, custom_hint: str | None = None
    ) -> str:
        hint = (custom_hint or "").strip()
        if hint:
            topic_part = hint
        else:
            topic_part = " ".join(_humanize_topic(t) for t in ctx.top_topics[:2])

        if ctx.language_code.startswith("hi"):
            return f"{topic_part} शांत कहानी सोने के लिए relaxing hindi".strip()
        return f"{topic_part} calm relaxing bedtime documentary".strip()

    def _score_candidate(
        self,
        *,
        title: str,
        description: str | None,
        creator: str | None,
        duration_seconds: int | None,
        topics: list[str],
        content_id: str,
        item_vector: list[float],
        ctx: _UserInterestContext,
    ) -> tuple[float, str]:
        text_blob = f"{title} {description or ''} {' '.join(topics)}".lower()

        # 1. Semantic + keyword interest match (0.34)
        semantic = max(0.0, min(1.0, cosine_similarity(ctx.profile_vector, item_vector)))
        matched_topic_labels = [
            _humanize_topic(t)
            for t in ctx.top_topics
            if any(tok in text_blob for tok in _humanize_topic(t).split() if len(tok) >= 3)
        ]
        keyword_boost = min(1.0, 0.35 + 0.35 * len(matched_topic_labels))
        interest_score = 0.55 * semantic + 0.45 * keyword_boost

        # 2. Bedtime suitability (0.24)
        calm_hits = sum(1 for kw in _CALM_KEYWORDS if kw in text_blob)
        stim_hits = sum(1 for kw in _STIMULATING_KEYWORDS if kw in text_blob)
        suitability = max(0.0, min(1.0, 0.50 + 0.14 * calm_hits - 0.30 * stim_hits))

        # 3. Duration fit (0.18)
        if duration_seconds is None:
            duration_score = 0.65
        else:
            target_s = max(600, ctx.max_video_duration_minutes * 60)
            ratio = duration_seconds / target_s
            if 0.45 <= ratio <= 1.25:
                duration_score = 1.0
            elif 0.25 <= ratio <= 1.65:
                duration_score = 0.72
            else:
                duration_score = 0.40

        # 4. Novelty (0.14)
        novelty = 0.25 if content_id in ctx.recent_picked_ids else 1.0

        # 5. Creator affinity (0.10)
        creator_norm = (creator or "").strip().lower()
        creator_score = (
            1.0 if creator_norm and creator_norm in ctx.preferred_creators else 0.40
        )

        # Avoided topic penalty
        avoid_penalty = 0.0
        for avoided in ctx.avoided_topics:
            tokens = [tok for tok in _humanize_topic(avoided).split() if len(tok) >= 3]
            if any(tok in text_blob for tok in tokens):
                avoid_penalty = 0.40
                break

        total = (
            0.34 * interest_score
            + 0.24 * suitability
            + 0.18 * duration_score
            + 0.14 * novelty
            + 0.10 * creator_score
            - avoid_penalty
        )
        clamped = round(max(0.0, min(1.0, total)), 3)

        parts: list[str] = []
        if matched_topic_labels:
            parts.append(f"Matches your interest in {matched_topic_labels[0]}")
        else:
            parts.append("Matches your calm bedtime profile")
        if creator_norm and creator_norm in ctx.preferred_creators:
            parts.append("saved creator")
        if duration_seconds is not None:
            mins = max(1, round(duration_seconds / 60))
            parts.append(f"{mins} min fit")
        elif calm_hits > 0:
            parts.append("calm tone")
        return clamped, " · ".join(parts)

    async def _rank_candidates(
        self,
        *,
        user_id: UUID,
        ctx: _UserInterestContext,
        search_query: str,
        exclude_ids: set[str],
        limit: int,
    ) -> tuple[list[AutomationCandidateResponse], bool]:
        yt_provider = self._get_youtube_provider()
        access_token, _ = await self._resolve_youtube_access_token(user_id)
        live_search_available = bool(
            yt_provider is not None
            and yt_provider.has_search_capability(access_token=access_token)
        )

        raw_candidates: list[tuple[str, NormalizedExternalItem]] = []
        if live_search_available and yt_provider is not None:
            live_items = await yt_provider.search_content(
                search_query,
                access_token=access_token,
                provider_config={"language_code": ctx.language_code},
                limit=10,
            )
            for item in live_items:
                raw_candidates.append(("youtube_live_api", item))

        # Also pull saved YouTube videos from the user's own library.
        saved_items = await self._saved_content_repo.list_saved(
            user_id, provider="youtube", limit=15
        )
        for saved in saved_items:
            ext_url = saved.get("external_url")
            cid = str(saved.get("provider_content_id") or saved.get("_id"))
            if not ext_url:
                continue
            raw_candidates.append(
                (
                    "saved_youtube_library",
                    NormalizedExternalItem(
                        provider="youtube",
                        provider_content_id=cid,
                        title=str(saved.get("title") or "Saved YouTube Video"),
                        description=saved.get("description"),
                        content_type=str(saved.get("content_type") or "video"),
                        category=str(saved.get("category") or "educational_podcasts"),
                        topics=list(saved.get("topics") or []),
                        language=str(saved.get("language_code") or ctx.language_code),
                        duration_seconds=saved.get("duration_seconds"),
                        creator=saved.get("creator"),
                        thumbnail_url=saved.get("thumbnail_url"),
                        external_url=str(ext_url),
                        playback_capability="external_handoff",
                    ),
                )
            )

        seen_ids: set[str] = set()
        scored: list[AutomationCandidateResponse] = []
        for origin, item in raw_candidates:
            if item.provider_content_id in exclude_ids or item.provider_content_id in seen_ids:
                continue
            # Filter out YouTube Shorts (< 3 min) when duration is known.
            if item.duration_seconds is not None and item.duration_seconds < 180:
                continue
            lower_title = item.title.lower()
            if any(bad in lower_title for bad in _UNSAFE_BLOCKLIST):
                continue

            seen_ids.add(item.provider_content_id)
            item_vec = await self._embeddings.embed_text(
                f"{item.title} {item.description or ''} {' '.join(item.topics)}"
            )
            score, reason = self._score_candidate(
                title=item.title,
                description=item.description,
                creator=item.creator,
                duration_seconds=item.duration_seconds,
                topics=item.topics,
                content_id=item.provider_content_id,
                item_vector=item_vec,
                ctx=ctx,
            )
            scored.append(
                AutomationCandidateResponse(
                    provider=item.provider,
                    content_id=item.provider_content_id,
                    title=item.title,
                    description=item.description,
                    creator=item.creator,
                    thumbnail_url=item.thumbnail_url,
                    duration_seconds=item.duration_seconds,
                    external_url=item.external_url,
                    playback_capability=item.playback_capability,
                    source_origin=origin,
                    score=score,
                    match_percent=int(round(score * 100)),
                    reason=reason,
                    topics=list(item.topics),
                )
            )

        scored.sort(key=lambda c: c.score, reverse=True)
        if scored:
            return scored[:limit], live_search_available

        # Graceful fallback when neither live YouTube API nor saved YouTube videos exist.
        smart_url = build_smart_search_url(search_query)
        fallback_pick = AutomationCandidateResponse(
            provider="youtube",
            content_id=f"smart-search:{search_query[:48]}",
            title=f"Search YouTube: {search_query}",
            description=(
                "Opens a personalized calm YouTube search tailored to your favorite topics."
            ),
            creator="YouTube Smart Search",
            thumbnail_url=None,
            duration_seconds=None,
            external_url=smart_url,
            playback_capability="external_handoff",
            source_origin="youtube_smart_search",
            score=0.65,
            match_percent=65,
            reason=f"Personalized search query from your top interests ({', '.join(_humanize_topic(t) for t in ctx.top_topics[:2])})",
            topics=ctx.top_topics[:3],
        )
        return [fallback_pick], live_search_available

    async def get_status(self, user_id: UUID) -> AutomationStatusResponse:
        prefs_doc = await self._automation_repo.get_or_create_preferences(user_id)
        ctx = await self._build_user_interest_context(user_id, prefs_doc)
        access_token, oauth_connected = await self._resolve_youtube_access_token(user_id)
        yt_provider = self._get_youtube_provider()
        live_available = bool(
            yt_provider is not None
            and yt_provider.has_search_capability(access_token=access_token)
        )
        events = await self._automation_repo.list_events(user_id, limit=10)
        event_items = [_event_to_response(e) for e in events]
        return AutomationStatusResponse(
            preferences=_prefs_to_response(prefs_doc),
            youtube_live_search_available=live_available,
            youtube_oauth_connected=oauth_connected,
            setup_hint=None if live_available else _SETUP_HINT,
            top_topics=ctx.top_topics,
            avoided_topics=ctx.avoided_topics,
            last_event=event_items[0] if event_items else None,
            recent_events=event_items,
        )

    async def update_preferences(
        self, user_id: UUID, payload: AutomationPreferencesUpdateRequest
    ) -> AutomationPreferencesResponse:
        updates = payload.model_dump(exclude_none=True)
        for enum_key in ("automation_mode", "preferred_provider"):
            if enum_key in updates and hasattr(updates[enum_key], "value"):
                updates[enum_key] = updates[enum_key].value
        doc = await self._automation_repo.update_preferences(user_id, updates)
        return _prefs_to_response(doc)

    async def plan(
        self, user_id: UUID, payload: AutomationPlanRequest
    ) -> AutomationPlanResponse:
        prefs_doc = await self._automation_repo.get_or_create_preferences(user_id)
        ctx = await self._build_user_interest_context(user_id, prefs_doc)
        query = self._build_search_query(ctx, payload.custom_hint)
        candidates, live_available = await self._rank_candidates(
            user_id=user_id,
            ctx=ctx,
            search_query=query,
            exclude_ids=set(payload.exclude_content_ids),
            limit=payload.limit,
        )
        return AutomationPlanResponse(
            automation_mode=AutomationMode(prefs_doc.get("automation_mode", "smart_hybrid")),
            exhausted_mode_enabled=bool(prefs_doc.get("exhausted_mode_enabled", False)),
            search_query=query,
            profile_summary=ctx.profile_summary,
            top_topics=ctx.top_topics,
            avoided_topics=ctx.avoided_topics,
            youtube_live_search_available=live_available,
            setup_hint=None if live_available else _SETUP_HINT,
            recommended_pick=candidates[0] if candidates else None,
            alternatives=candidates[1:],
            native_fallback_available=bool(prefs_doc.get("allow_native_fallback", True)),
        )

    async def execute(
        self, user_id: UUID, payload: AutomationExecuteRequest
    ) -> AutomationExecuteResponse:
        prefs_doc = await self._automation_repo.get_or_create_preferences(user_id)
        mode = AutomationMode(prefs_doc.get("automation_mode", "smart_hybrid"))
        auto_handoff = bool(prefs_doc.get("auto_handoff_youtube", True))
        ctx = await self._build_user_interest_context(user_id, prefs_doc)
        query = self._build_search_query(ctx, payload.custom_hint)
        candidates, live_available = await self._rank_candidates(
            user_id=user_id,
            ctx=ctx,
            search_query=query,
            exclude_ids=set(payload.exclude_content_ids),
            limit=5,
        )

        selected = candidates[0]
        if payload.selected_content_id:
            for c in candidates:
                if c.content_id == payload.selected_content_id:
                    selected = c
                    break
        alternatives = [c for c in candidates if c.content_id != selected.content_id]

        # Decide whether to auto-launch YouTube or ask for 1-tap confirmation.
        if mode == AutomationMode.ASSISTED and not payload.confirm_handoff:
            should_auto_open = False
            requires_confirmation = True
            event_status = "planned"
        else:
            should_auto_open = bool(auto_handoff and selected.external_url)
            requires_confirmation = False
            event_status = "handed_off"

        event_doc = await self._automation_repo.record_event(
            user_id=user_id,
            automation_mode=mode.value,
            trigger=payload.trigger,
            status=event_status,
            search_query=query,
            selected_provider=selected.provider,
            selected_content_id=selected.content_id,
            selected_title=selected.title,
            handoff_url=selected.external_url,
            reason=selected.reason,
            metadata={"source_origin": selected.source_origin, "score": selected.score},
        )

        await self._intelligence_repo.record_signal(
            user_id=user_id,
            provider=selected.provider,
            signal_type="automation_pick",
            signal_strength=0.35 if event_status == "handed_off" else 0.15,
            consent_context="exhausted_mode",
            topic=ctx.top_topics[0] if ctx.top_topics else None,
            category=ctx.top_topics[0] if ctx.top_topics else None,
        )

        return AutomationExecuteResponse(
            event_id=UUID(str(event_doc["_id"])),
            status=event_status,
            automation_mode=mode,
            should_auto_open_handoff=should_auto_open,
            requires_confirmation=requires_confirmation,
            search_query=query,
            selected_pick=selected,
            alternatives=alternatives,
            handoff_url=selected.external_url,
            youtube_live_search_available=live_available,
            disclosure=_YOUTUBE_DISCLOSURE,
            setup_hint=None if live_available else _SETUP_HINT,
        )

    async def stop(self, user_id: UUID) -> AutomationStopResponse:
        prefs_doc = await self._automation_repo.update_preferences(
            user_id, {"exhausted_mode_enabled": False}
        )
        mode = AutomationMode(prefs_doc.get("automation_mode", "smart_hybrid"))
        event_doc = await self._automation_repo.record_event(
            user_id=user_id,
            automation_mode=mode.value,
            trigger="manual_stop",
            status="stopped",
            reason="Exhausted mode turned off by user.",
        )
        return AutomationStopResponse(
            exhausted_mode_enabled=False,
            event_id=UUID(str(event_doc["_id"])),
            status="stopped",
            message="Exhausted mode turned off.",
        )

    async def list_events(self, user_id: UUID, limit: int = 20) -> AutomationEventsListResponse:
        docs = await self._automation_repo.list_events(user_id, limit=limit)
        items = [_event_to_response(d) for d in docs]
        return AutomationEventsListResponse(items=items, total=len(items))


def get_automation_service(
    automation_repo: AutomationRepository = Depends(get_automation_repository),
    user_repo: UserRepository = Depends(get_user_repository),
    intelligence_repo: IntelligenceRepository = Depends(get_intelligence_repository),
    saved_content_repo: SavedContentRepository = Depends(get_saved_content_repository),
    integration_repo: IntegrationRepository = Depends(get_integration_repository),
    registry: ProviderRegistry = Depends(get_provider_registry),
) -> AutomationService:
    return AutomationService(
        automation_repo=automation_repo,
        user_repo=user_repo,
        intelligence_repo=intelligence_repo,
        saved_content_repo=saved_content_repo,
        integration_repo=integration_repo,
        registry=registry,
    )
