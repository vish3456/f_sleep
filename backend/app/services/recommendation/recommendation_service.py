from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.exceptions import NotFoundError
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.feedback_repository import FeedbackRepository, get_feedback_repository
from app.repositories.intelligence_repository import (
    IntelligenceRepository,
    get_intelligence_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.common import ContentMode, SessionStage
from app.schemas.content import ContentChunkResponse, ContentGenerateRequest
from app.schemas.recommendation import (
    BanditPickRequest,
    BanditPickResponse,
    RecommendationQueueResponse,
    RecommendationRequest,
    RecommendedItemResponse,
    ScoreBreakdown,
    SleepArcRequest,
    SleepArcResponse,
)
from app.services.generation.generation_service import (
    GenerationService,
    _to_chunk_response,
    _to_item_response,
    get_generation_service,
)
from app.services.intelligence.embeddings import (
    EmbeddingProvider,
    cosine_similarity,
    get_embedding_provider,
)
from app.services.recommendation.contextual_bandit import run_contextual_bandit
from app.services.recommendation.sleep_arc_optimizer import optimize_sleep_arc

# Normalized weighted scoring constants combining metadata + semantic retrieval.
_W_INTEREST = 0.28
_W_SEMANTIC = 0.15
_W_DURATION = 0.17
_W_FEEDBACK = 0.18
_W_NOVELTY = 0.12
_W_STAGE_STYLE = 0.10
_AVOIDED_PENALTY = 0.65


def _target_seconds_for_stage(stage: SessionStage, configured_minutes: int) -> int:
    if stage == SessionStage.FINAL:
        return 240
    if stage == SessionStage.WIND_DOWN:
        return 420
    if stage == SessionStage.MIDDLE:
        return min(900, max(540, configured_minutes * 12))
    return 540


def _duration_fit_score(duration_seconds: int | None, target_seconds: int) -> float:
    if not duration_seconds or duration_seconds <= 0:
        return 0.5
    diff_ratio = abs(duration_seconds - target_seconds) / max(target_seconds, 120)
    return round(max(0.0, min(1.0, 1.0 - (diff_ratio * 0.65))), 3)


def _format_category(key: str) -> str:
    return key.replace("_", " ").title()


def score_candidate(
    item_doc: dict[str, Any],
    *,
    interest_scores: dict[str, float],
    item_feedback: dict[str, list[dict[str, Any]]],
    category_feedback_avg: dict[str, float],
    recent_ids: set[str],
    narration_style: str,
    preferred_intensity: str,
    session_stage: SessionStage,
    target_duration_seconds: int,
    semantic_similarity: float = 0.0,
    avoided_topics: set[str] | None = None,
) -> tuple[ScoreBreakdown, str]:
    category = item_doc.get("category", "")
    item_id = item_doc["_id"]

    interest_sim = float(interest_scores.get(category, 0.25))
    semantic_sim = round(max(0.0, min(1.0, float(semantic_similarity))), 4)
    duration_fit = _duration_fit_score(item_doc.get("duration_seconds"), target_duration_seconds)

    fb_entries = item_feedback.get(item_id, [])
    disliked = False
    if fb_entries:
        latest = fb_entries[0]
        fb_type = latest.get("feedback_type")
        if fb_type == "like":
            feedback_score = 0.95
        elif fb_type == "dislike":
            feedback_score = 0.05
            disliked = True
        elif fb_type == "skip":
            feedback_score = 0.25
        elif fb_type == "rating" and latest.get("rating") is not None:
            feedback_score = float(latest["rating"]) / 5.0
        else:
            feedback_score = 0.55
    else:
        feedback_score = float(category_feedback_avg.get(category, 0.55))

    if disliked:
        novelty = 0.0
    elif fb_entries or item_id in recent_ids:
        novelty = 0.25
    else:
        novelty = 1.0

    stage_fit = 1.0 if session_stage.value in item_doc.get("session_stage_fit", []) else 0.4
    intensity = item_doc.get("intensity_level", "low")
    if session_stage in {SessionStage.WIND_DOWN, SessionStage.FINAL}:
        intensity_fit = 1.0 if intensity == "very_low" else (0.75 if intensity == "low" else 0.25)
    else:
        intensity_fit = 1.0 if intensity == preferred_intensity else 0.7
    style_fit = 1.0 if item_doc.get("narration_style") == narration_style else 0.6
    stage_and_style = round((0.45 * stage_fit) + (0.35 * intensity_fit) + (0.20 * style_fit), 3)

    avoided_set = avoided_topics or set()
    title_lower = str(item_doc.get("title", "")).lower()
    is_avoided_match = (category in avoided_set) or any(
        topic in title_lower for topic in avoided_set if topic
    )
    avoided_penalty = _AVOIDED_PENALTY if is_avoided_match else 0.0

    raw_total = (
        (_W_INTEREST * interest_sim)
        + (_W_SEMANTIC * semantic_sim)
        + (_W_DURATION * duration_fit)
        + (_W_FEEDBACK * feedback_score)
        + (_W_NOVELTY * novelty)
        + (_W_STAGE_STYLE * stage_and_style)
        - avoided_penalty
    )
    total = round(max(0.0, min(1.0, raw_total)), 4)

    reason_parts: list[str] = []
    if category in interest_scores and interest_scores[category] >= 0.5:
        reason_parts.append(f"Matches your {_format_category(category)} interest")
    elif item_doc.get("source_type") == "external_curated":
        reason_parts.append(f"Curated public-domain pick ({item_doc.get('source_name', 'Verified')})")
    else:
        reason_parts.append(f"Calm {_format_category(category)} listening")

    if semantic_sim >= 0.35:
        reason_parts.append("Semantic match")
    elif session_stage in {SessionStage.WIND_DOWN, SessionStage.FINAL} and intensity == "very_low":
        reason_parts.append("Extra calm pacing")
    elif novelty == 1.0:
        reason_parts.append("Fresh for tonight")

    return (
        ScoreBreakdown(
            interest_similarity=round(interest_sim, 3),
            semantic_similarity=semantic_sim,
            duration_fit=duration_fit,
            feedback_score=round(feedback_score, 3),
            novelty=novelty,
            stage_and_style_fit=stage_and_style,
            avoided_penalty=avoided_penalty,
            total_score=total,
        ),
        " · ".join(reason_parts),
    )


def _chunks_from_item_doc(item_doc: dict[str, Any]) -> list[ContentChunkResponse]:
    raw_text = (item_doc.get("content_text") or "").strip()
    if not raw_text:
        return []
    parts = [p.strip() for p in raw_text.split("\n\n") if p.strip()]
    return [
        ContentChunkResponse(
            chunk_index=idx,
            chunk_text=part,
            audio_storage_key=None,
            safety_status="approved",
        )
        for idx, part in enumerate(parts)
    ]


class RecommendationService:
    """Metadata-filtered, deterministic weighted-scoring recommendation engine."""

    def __init__(
        self,
        *,
        user_repo: UserRepository,
        content_repo: ContentRepository,
        feedback_repo: FeedbackRepository,
        generation_service: GenerationService,
        intel_repo: IntelligenceRepository | None = None,
        embedding_provider: EmbeddingProvider | None = None,
    ) -> None:
        self._user_repo = user_repo
        self._content_repo = content_repo
        self._feedback_repo = feedback_repo
        self._generation_service = generation_service
        self._intel_repo = intel_repo
        self._embedding_provider = embedding_provider or get_embedding_provider()

    async def build_queue(
        self,
        user_id: UUID,
        payload: RecommendationRequest,
    ) -> RecommendationQueueResponse:
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        prefs_doc = await self._user_repo.get_preferences(user_id) or {}
        interest_docs = await self._user_repo.get_interests(user_id)
        feedback_docs = await self._feedback_repo.list_user_feedback(user_id, limit=100)
        recent_ids_list, _ = await self._content_repo.get_recent_user_content_history(
            user_id, limit=25
        )
        recent_ids = set(recent_ids_list)

        content_mode = payload.content_mode or ContentMode(
            prefs_doc.get("preferred_content_mode", "hybrid")
        )
        language_code = settings_doc.get("language_code", "en")
        narration_style = settings_doc.get("narration_style", "calm")
        preferred_intensity = prefs_doc.get("preferred_intensity", "low")
        excluded_categories = list(prefs_doc.get("excluded_categories", []))
        configured_minutes = payload.target_duration_minutes or int(
            settings_doc.get("default_session_minutes", 60)
        )
        target_seconds = _target_seconds_for_stage(payload.session_stage, configured_minutes)
        exclude_ids = [str(cid) for cid in payload.exclude_content_ids]

        if content_mode in {ContentMode.CURATED, ContentMode.HYBRID}:
            await self._content_repo.ensure_curated_catalog_seeded()

        candidates = await self._content_repo.list_candidates_for_recommendation(
            language_code=language_code,
            content_mode=content_mode.value,
            excluded_categories=excluded_categories or None,
            exclude_content_ids=exclude_ids or None,
            limit=100,
        )

        # Ensure AI-only or empty queues always deliver a fresh generated story.
        if (not candidates or (content_mode == ContentMode.AI_GENERATED and len(candidates) < payload.limit)) and content_mode != ContentMode.CURATED:
            generated = await self._generation_service.generate_content(
                user_id,
                ContentGenerateRequest(
                    session_stage=payload.session_stage,
                    allow_cache=False,
                    exclude_content_ids=payload.exclude_content_ids,
                ),
            )
            gen_id = str(generated.content.content_id)
            if gen_id not in {doc["_id"] for doc in candidates}:
                gen_doc = await self._content_repo.get_published_content_by_id(
                    generated.content.content_id
                )
                if gen_doc is not None:
                    candidates.append(gen_doc)

        interest_scores = {
            doc["interest_key"]: float(doc.get("preference_score", 0.7))
            for doc in interest_docs
        }

        avoided_topics: set[str] = set()
        query_terms: list[str] = list(interest_scores.keys())
        if self._intel_repo is not None:
            profile_docs = await self._intel_repo.list_profiles(user_id)
            for pdoc in profile_docs:
                topic_key = str(pdoc["topic"]).strip().lower()
                if pdoc.get("is_avoided"):
                    avoided_topics.add(topic_key)
                    if pdoc.get("category"):
                        avoided_topics.add(str(pdoc["category"]).strip().lower())
                else:
                    query_terms.append(topic_key.replace("_", " "))
                    if pdoc.get("category") and pdoc["category"] not in interest_scores:
                        interest_scores[str(pdoc["category"])] = float(pdoc.get("score", 0.6))

        user_query_vector = (
            await self._embedding_provider.embed_text(" ".join(query_terms))
            if query_terms
            else []
        )

        item_feedback: dict[str, list[dict[str, Any]]] = {}
        category_scores: dict[str, list[float]] = {}
        candidate_cat_map = {doc["_id"]: doc.get("category", "") for doc in candidates}
        for fb in feedback_docs:
            cid = fb.get("content_id")
            if isinstance(cid, str):
                item_feedback.setdefault(cid, []).append(fb)
                cat = candidate_cat_map.get(cid)
                if cat:
                    fb_val = (
                        0.9 if fb.get("feedback_type") == "like"
                        else 0.1 if fb.get("feedback_type") == "dislike"
                        else 0.3 if fb.get("feedback_type") == "skip"
                        else (float(fb["rating"]) / 5.0 if fb.get("rating") else 0.55)
                    )
                    category_scores.setdefault(cat, []).append(fb_val)

        category_feedback_avg = {
            cat: sum(vals) / len(vals) for cat, vals in category_scores.items() if vals
        }

        scored: list[tuple[float, str, dict[str, Any], ScoreBreakdown, str]] = []
        for doc in candidates:
            semantic_sim = 0.0
            if user_query_vector:
                cid = doc["_id"]
                vec: list[float] | None = None
                if self._intel_repo is not None:
                    vec = await self._intel_repo.get_embedding(
                        cid, self._embedding_provider.model_name
                    )
                if vec is None:
                    embed_text = " ".join(
                        p
                        for p in (
                            str(doc.get("title", "")),
                            str(doc.get("description") or ""),
                            str(doc.get("category", "")).replace("_", " "),
                        )
                        if p
                    )
                    vec = await self._embedding_provider.embed_text(embed_text)
                    if self._intel_repo is not None:
                        await self._intel_repo.upsert_embedding(
                            cid, self._embedding_provider.model_name, vec
                        )
                semantic_sim = cosine_similarity(user_query_vector, vec)

            breakdown, reason = score_candidate(
                doc,
                interest_scores=interest_scores,
                item_feedback=item_feedback,
                category_feedback_avg=category_feedback_avg,
                recent_ids=recent_ids,
                narration_style=narration_style,
                preferred_intensity=preferred_intensity,
                session_stage=payload.session_stage,
                target_duration_seconds=target_seconds,
                semantic_similarity=semantic_sim,
                avoided_topics=avoided_topics,
            )
            scored.append((breakdown.total_score, doc.get("title", ""), doc, breakdown, reason))

        scored.sort(key=lambda entry: (-entry[0], entry[1]))
        top_entries = scored[: payload.limit]

        items: list[RecommendedItemResponse] = []
        for total_score, _, doc, breakdown, reason in top_entries:
            chunks: list[ContentChunkResponse] = []
            if payload.include_chunks:
                stored_chunks = await self._content_repo.get_chunks_for_content(UUID(doc["_id"]))
                chunks = (
                    [_to_chunk_response(c) for c in stored_chunks]
                    if stored_chunks
                    else _chunks_from_item_doc(doc)
                )
            items.append(
                RecommendedItemResponse(
                    content=_to_item_response(doc),
                    chunks=chunks,
                    score=total_score,
                    breakdown=breakdown,
                    reason=reason,
                )
            )

        return RecommendationQueueResponse(
            items=items,
            total=len(items),
            session_stage=payload.session_stage,
            content_mode=content_mode,
        )

    async def get_next(
        self,
        user_id: UUID,
        *,
        session_stage: SessionStage = SessionStage.BEGINNING,
        content_mode: ContentMode | None = None,
        exclude_content_ids: list[UUID] | None = None,
    ) -> RecommendedItemResponse:
        queue = await self.build_queue(
            user_id,
            RecommendationRequest(
                session_stage=session_stage,
                content_mode=content_mode,
                limit=1,
                exclude_content_ids=exclude_content_ids or [],
                include_chunks=True,
            ),
        )
        if not queue.items:
            raise NotFoundError("No matching content items available for recommendation.")
        return queue.items[0]

    async def build_sleep_arc(
        self,
        user_id: UUID,
        payload: SleepArcRequest,
    ) -> SleepArcResponse:
        queue = await self.build_queue(
            user_id,
            RecommendationRequest(
                session_stage=SessionStage.BEGINNING,
                content_mode=payload.content_mode,
                target_duration_minutes=payload.target_duration_minutes,
                limit=20,
                exclude_content_ids=payload.exclude_content_ids,
                include_chunks=False,
            ),
        )
        candidates = list(queue.items)
        if payload.seed_topic and payload.seed_topic.strip():
            needle = payload.seed_topic.strip().lower().replace("_", " ")
            boosted: list[RecommendedItemResponse] = []
            for item in candidates:
                hay = f"{item.content.title} {item.content.category.replace('_', ' ')} {item.content.description or ''}".lower()
                if needle in hay:
                    boosted_score = round(min(1.0, item.score + 0.18), 4)
                    boosted.append(
                        item.model_copy(
                            update={
                                "score": boosted_score,
                                "reason": f"Matches '{payload.seed_topic.strip()}' · {item.reason}",
                            }
                        )
                    )
                else:
                    boosted.append(item)
            candidates = boosted

        arc = optimize_sleep_arc(
            candidates,
            target_duration_minutes=payload.target_duration_minutes,
            calmness_slope=payload.calmness_slope,
        )

        if payload.include_chunks and arc.slots:
            hydrated_slots = []
            for slot in arc.slots:
                stored_chunks = await self._content_repo.get_chunks_for_content(
                    slot.item.content.content_id
                )
                chunks = [_to_chunk_response(c) for c in stored_chunks] if stored_chunks else []
                if not chunks:
                    doc = await self._content_repo.get_published_content_by_id(
                        slot.item.content.content_id
                    )
                    if doc is not None:
                        chunks = _chunks_from_item_doc(doc)
                hydrated_item = slot.item.model_copy(update={"chunks": chunks})
                hydrated_slots.append(slot.model_copy(update={"item": hydrated_item}))
            arc = arc.model_copy(update={"slots": hydrated_slots})

        return arc

    async def bandit_pick(
        self,
        user_id: UUID,
        payload: BanditPickRequest,
    ) -> BanditPickResponse:
        interest_docs = await self._user_repo.get_interests(user_id)
        feedback_docs = await self._feedback_repo.list_user_feedback(user_id, limit=120)
        interest_scores = {
            doc["interest_key"]: float(doc.get("preference_score", 0.7))
            for doc in interest_docs
        }
        avoided_topics: set[str] = set()
        if self._intel_repo is not None:
            for pdoc in await self._intel_repo.list_profiles(user_id):
                if pdoc.get("is_avoided"):
                    avoided_topics.add(str(pdoc["topic"]).strip().lower())
                    if pdoc.get("category"):
                        avoided_topics.add(str(pdoc["category"]).strip().lower())

        queue = await self.build_queue(
            user_id,
            RecommendationRequest(
                session_stage=SessionStage.BEGINNING,
                limit=15,
                include_chunks=False,
            ),
        )
        content_cat_map = {
            str(item.content.content_id): item.content.category for item in queue.items
        }
        selected_cat, decision_mode, arms, explanation = run_contextual_bandit(
            interest_scores=interest_scores,
            feedback_docs=feedback_docs,
            content_category_map=content_cat_map,
            avoided_topics=avoided_topics,
            context=payload.context,
            exploration_temperature=payload.exploration_temperature,
            seed=payload.seed,
        )

        chosen = next(
            (item for item in queue.items if item.content.category == selected_cat),
            queue.items[0] if queue.items else None,
        )
        if chosen is not None and payload.include_chunks:
            stored_chunks = await self._content_repo.get_chunks_for_content(
                chosen.content.content_id
            )
            chunks = [_to_chunk_response(c) for c in stored_chunks] if stored_chunks else []
            if not chunks:
                doc = await self._content_repo.get_published_content_by_id(chosen.content.content_id)
                if doc is not None:
                    chunks = _chunks_from_item_doc(doc)
            chosen = chosen.model_copy(update={"chunks": chunks})

        return BanditPickResponse(
            context=payload.context,
            exploration_temperature=payload.exploration_temperature,
            selected_category=selected_cat,
            decision_mode=decision_mode,
            explanation=explanation,
            arms=arms,
            recommended_item=chosen,
        )


def get_recommendation_service(
    user_repo: UserRepository = Depends(get_user_repository),
    content_repo: ContentRepository = Depends(get_content_repository),
    feedback_repo: FeedbackRepository = Depends(get_feedback_repository),
    generation_service: GenerationService = Depends(get_generation_service),
    intel_repo: IntelligenceRepository = Depends(get_intelligence_repository),
    embedding_provider: EmbeddingProvider = Depends(get_embedding_provider),
) -> RecommendationService:
    return RecommendationService(
        user_repo=user_repo,
        content_repo=content_repo,
        feedback_repo=feedback_repo,
        generation_service=generation_service,
        intel_repo=intel_repo,
        embedding_provider=embedding_provider,
    )
