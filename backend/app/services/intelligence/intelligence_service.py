from typing import Any
from uuid import UUID

from fastapi import Depends

from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.intelligence import (
    AnalyzeContentRequest,
    AnalyzeContentResponse,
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
from app.services.intelligence.embeddings import EmbeddingProvider, get_embedding_provider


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
    ) -> None:
        self._intel_repo = intel_repo
        self._user_repo = user_repo
        self._embedding_provider = embedding_provider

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


def get_intelligence_service(
    intel_repo: IntelligenceRepository = Depends(get_intelligence_repository),
    user_repo: UserRepository = Depends(get_user_repository),
    embedding_provider: EmbeddingProvider = Depends(get_embedding_provider),
) -> IntelligenceService:
    return IntelligenceService(
        intel_repo=intel_repo,
        user_repo=user_repo,
        embedding_provider=embedding_provider,
    )
