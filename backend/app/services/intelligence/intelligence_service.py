from typing import Any
from uuid import UUID

from fastapi import Depends

from app.repositories.feedback_repository import FeedbackRepository, get_feedback_repository
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.intelligence import (
    AnalyzeContentRequest,
    AnalyzeContentResponse,
    BedtimeReasonRequest,
    BedtimeReasonResponse,
    ConstellationResponse,
    ContentSignalResponse,
    IntelligenceFeedbackRequest,
    InterestHorizon,
    InterestProfileItemResponse,
    InterestProfilePatchRequest,
    InterestProfileResetResponse,
    InterestSource,
    SignalType,
    UserInterestProfileResponse,
)
from app.services.content.shared_content_service import classify_shared_content
from app.services.intelligence.bedtime_reasoner import reason_bedtime_night
from app.services.intelligence.embeddings import EmbeddingProvider, get_embedding_provider
from app.services.intelligence.interest_graph import build_user_constellation


def _to_profile_item(doc: dict[str, Any]) -> InterestProfileItemResponse:
    return InterestProfileItemResponse(
        topic=doc["topic"],
        category=doc.get("category"),
        score=float(doc["score"]),
        confidence=float(doc["confidence"]),
        source=InterestSource(doc["source"]),
        horizon=InterestHorizon(doc["horizon"]),
        is_avoided=bool(doc.get("is_avoided", False)),
        signal_count=int(doc.get("signal_count", 0)),
        updated_at=doc["updated_at"],
    )


def _to_signal_item(doc: dict[str, Any]) -> ContentSignalResponse:
    return ContentSignalResponse(
        signal_id=UUID(doc["_id"]),
        provider=doc["provider"],
        content_id=UUID(doc["content_id"]) if doc.get("content_id") else None,
        topic=doc.get("topic"),
        category=doc.get("category"),
        signal_type=SignalType(doc["signal_type"]),
        signal_strength=float(doc["signal_strength"]),
        consent_context=doc["consent_context"],
        observed_at=doc["observed_at"],
    )


class IntelligenceService:
    """Manages content analysis, provenance-tracked interest profiles, and signal learning."""

    def __init__(
        self,
        *,
        intel_repo: IntelligenceRepository,
        user_repo: UserRepository,
        embedding_provider: EmbeddingProvider,
        feedback_repo: FeedbackRepository | None = None,
    ) -> None:
        self._intel_repo = intel_repo
        self._user_repo = user_repo
        self._embedding_provider = embedding_provider
        self._feedback_repo = feedback_repo

    async def analyze_content(self, payload: AnalyzeContentRequest) -> AnalyzeContentResponse:
        category, topics, language, suitability, note = classify_shared_content(
            title=payload.title,
            description=payload.description,
            raw_text=payload.text,
            provider=payload.provider,
        )
        combined = " ".join(p for p in (payload.title, payload.description or "", payload.text or "") if p)
        vector = await self._embedding_provider.embed_text(combined)
        return AnalyzeContentResponse(
            category=category,
            topics=topics,
            language=language,
            bedtime_suitability=suitability,
            suitability_note=note,
            embedding_model=self._embedding_provider.model_name,
            embedding_dimensions=len(vector),
        )

    async def _hydrate_from_onboarding_if_empty(self, user_id: UUID) -> list[dict[str, Any]]:
        profiles = await self._intel_repo.list_profiles(user_id)
        if profiles:
            return profiles
        onboarding_interests = await self._user_repo.get_interests(user_id)
        for doc in onboarding_interests:
            key = doc["interest_key"]
            score = float(doc.get("preference_score", 0.7))
            await self._intel_repo.upsert_profile(
                user_id=user_id,
                topic=key,
                category=key,
                score=score,
                confidence=0.80,
                source=InterestSource.ONBOARDING.value,
                horizon=InterestHorizon.LONG_TERM.value,
                is_avoided=False,
                signal_count=1,
            )
        return await self._intel_repo.list_profiles(user_id)

    async def get_interest_profile(self, user_id: UUID) -> UserInterestProfileResponse:
        profiles = await self._hydrate_from_onboarding_if_empty(user_id)
        signals = await self._intel_repo.list_signals(user_id, limit=20)

        long_term: list[InterestProfileItemResponse] = []
        emerging: list[InterestProfileItemResponse] = []
        avoided: list[InterestProfileItemResponse] = []

        for doc in profiles:
            item = _to_profile_item(doc)
            if item.is_avoided:
                avoided.append(item)
            elif item.horizon == InterestHorizon.EMERGING:
                emerging.append(item)
            else:
                long_term.append(item)

        return UserInterestProfileResponse(
            long_term=long_term,
            emerging=emerging,
            avoided=avoided,
            recent_signals=[_to_signal_item(s) for s in signals],
            total_topics=len(profiles),
        )

    async def record_feedback(
        self, user_id: UUID, payload: IntelligenceFeedbackRequest
    ) -> InterestProfileItemResponse:
        topic = payload.topic.strip().lower()[:64]
        await self._intel_repo.record_signal(
            user_id=user_id,
            provider=payload.provider,
            signal_type=payload.signal_type.value,
            signal_strength=payload.signal_strength,
            consent_context=payload.consent_context,
            content_id=payload.content_id,
            topic=topic,
            category=payload.category,
        )

        existing = await self._intel_repo.get_profile(user_id, topic)
        prev_score = float(existing["score"]) if existing else 0.50
        prev_count = int(existing.get("signal_count", 0)) if existing else 0
        prev_conf = float(existing.get("confidence", 0.45)) if existing else 0.45
        new_count = prev_count + 1

        delta = payload.signal_strength * 0.15
        new_score = round(max(0.05, min(1.0, prev_score + delta)), 3)
        new_conf = round(min(1.0, prev_conf + 0.10), 3)
        is_avoided = (
            bool(existing.get("is_avoided", False))
            if existing
            else False
        )
        if payload.signal_type == SignalType.EXPLICIT_DISLIKE and payload.signal_strength <= -0.8:
            is_avoided = True
        elif payload.signal_type == SignalType.EXPLICIT_LIKE:
            is_avoided = False

        horizon = (
            InterestHorizon.LONG_TERM.value
            if new_count >= 3 or (existing and existing.get("horizon") == InterestHorizon.LONG_TERM.value)
            else InterestHorizon.EMERGING.value
        )
        source = (
            InterestSource.SHARED_OPT_IN.value
            if payload.signal_type == SignalType.SHARED_CONTENT
            else InterestSource.SESSION_HISTORY.value
            if payload.signal_type in {SignalType.SESSION_COMPLETED, SignalType.SESSION_SKIPPED}
            else InterestSource.EXPLICIT_FEEDBACK.value
        )

        doc = await self._intel_repo.upsert_profile(
            user_id=user_id,
            topic=topic,
            category=payload.category or (existing.get("category") if existing else None),
            score=new_score,
            confidence=new_conf,
            source=source,
            horizon=horizon,
            is_avoided=is_avoided,
            signal_count=new_count,
        )
        return _to_profile_item(doc)

    async def patch_topic(
        self,
        user_id: UUID,
        topic: str,
        payload: InterestProfilePatchRequest,
    ) -> InterestProfileItemResponse:
        normalized = topic.strip().lower()[:64]
        existing = await self._intel_repo.get_profile(user_id, normalized)
        score = (
            float(payload.score)
            if payload.score is not None
            else (float(existing["score"]) if existing else 0.5)
        )
        is_avoided = (
            bool(payload.is_avoided)
            if payload.is_avoided is not None
            else (bool(existing.get("is_avoided", False)) if existing else False)
        )
        horizon = (
            payload.horizon.value
            if payload.horizon is not None
            else (existing.get("horizon", InterestHorizon.LONG_TERM.value) if existing else InterestHorizon.LONG_TERM.value)
        )
        count = int(existing.get("signal_count", 0)) + 1 if existing else 1
        doc = await self._intel_repo.upsert_profile(
            user_id=user_id,
            topic=normalized,
            category=existing.get("category") if existing else normalized,
            score=score,
            confidence=1.0,
            source=InterestSource.MANUAL_EDIT.value,
            horizon=horizon,
            is_avoided=is_avoided,
            signal_count=count,
        )
        return _to_profile_item(doc)

    async def reset_profile(self, user_id: UUID) -> InterestProfileResetResponse:
        removed_p, removed_s = await self._intel_repo.reset_user_intelligence(user_id)
        return InterestProfileResetResponse(
            reset=True,
            removed_profiles=removed_p,
            removed_signals=removed_s,
        )

    async def get_constellation(
        self,
        user_id: UUID,
        *,
        source_topic: str | None = None,
        target_topic: str | None = None,
    ) -> ConstellationResponse:
        profiles = await self._hydrate_from_onboarding_if_empty(user_id)
        onboarding_interests = await self._user_repo.get_interests(user_id)
        return build_user_constellation(
            profiles=profiles,
            onboarding_interests=onboarding_interests,
            source_topic=source_topic,
            target_topic=target_topic,
        )

    async def reason_night(
        self,
        user_id: UUID,
        payload: BedtimeReasonRequest,
    ) -> BedtimeReasonResponse:
        profiles = await self._hydrate_from_onboarding_if_empty(user_id)
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        language_code = str(settings_doc.get("language_code") or "en")
        avoided_topics: set[str] = set()
        interests: list[str] = []
        for pdoc in profiles:
            key = str(pdoc["topic"]).strip().lower()
            if pdoc.get("is_avoided"):
                avoided_topics.add(key)
            else:
                interests.append(key)

        skip_rate = 0.0
        if self._feedback_repo is not None:
            fb_docs = await self._feedback_repo.list_user_feedback(user_id, limit=30)
            if fb_docs:
                skips = sum(1 for fb in fb_docs if fb.get("feedback_type") == "skip")
                skip_rate = skips / len(fb_docs)

        return reason_bedtime_night(
            mood=payload.mood,
            energy_level=payload.energy_level,
            available_minutes=payload.available_minutes,
            hour_of_day=payload.hour_of_day,
            requested_topic=payload.requested_topic,
            exploration_temperature=payload.exploration_temperature,
            language_code=language_code,
            user_interests=interests,
            avoided_topics=avoided_topics,
            recent_skip_rate=skip_rate,
        )


def get_intelligence_service(
    intel_repo: IntelligenceRepository = Depends(get_intelligence_repository),
    user_repo: UserRepository = Depends(get_user_repository),
    embedding_provider: EmbeddingProvider = Depends(get_embedding_provider),
    feedback_repo: FeedbackRepository = Depends(get_feedback_repository),
) -> IntelligenceService:
    return IntelligenceService(
        intel_repo=intel_repo,
        user_repo=user_repo,
        embedding_provider=embedding_provider,
        feedback_repo=feedback_repo,
    )
