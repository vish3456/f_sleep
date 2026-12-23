from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.exceptions import NotFoundError, ServiceUnavailableError, ValidationError
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.user_repository import UserRepository, get_user_repository
from app.schemas.common import ContentCategory, NarrationStyle
from app.schemas.content import (
    ContentChunkResponse,
    ContentDetailResponse,
    ContentGenerateRequest,
    ContentGenerateResponse,
    ContentItemResponse,
    ContentListResponse,
    ContentSearchRequest,
)
from app.services.ai.factory import get_ai_provider
from app.services.ai.prompts import PROMPT_VERSION
from app.services.ai.provider import AIProvider, ContentGenerationRequest
from app.services.generation.safety import validate_generated_draft

_VALID_CATEGORIES = {cat.value for cat in ContentCategory}


def _to_item_response(doc: dict[str, Any]) -> ContentItemResponse:
    return ContentItemResponse(
        content_id=UUID(doc["_id"]),
        title=doc["title"],
        description=doc.get("description"),
        category=doc["category"],
        content_type=doc["content_type"],
        source_type=doc["source_type"],
        duration_seconds=doc.get("duration_seconds"),
        language_code=doc.get("language_code", "en"),
        narration_style=doc.get("narration_style"),
        intensity_level=doc.get("intensity_level", "low"),
        session_stage_fit=list(doc.get("session_stage_fit", [])),
        source_name=doc.get("source_name"),
        source_url=doc.get("source_url"),
        attribution=doc.get("attribution"),
        generation_model=doc.get("generation_model"),
        is_published=bool(doc.get("is_published", True)),
        created_at=doc["created_at"],
    )


def _to_chunk_response(doc: dict[str, Any]) -> ContentChunkResponse:
    return ContentChunkResponse(
        chunk_index=int(doc["chunk_index"]),
        chunk_text=doc["chunk_text"],
        audio_storage_key=doc.get("audio_storage_key"),
        safety_status=doc.get("safety_status", "approved"),
    )


class GenerationService:
    """Orchestrates user context -> caching -> AI generation -> safety checks -> persistence."""

    def __init__(
        self,
        *,
        user_repo: UserRepository,
        content_repo: ContentRepository,
        ai_provider: AIProvider,
    ) -> None:
        self._user_repo = user_repo
        self._content_repo = content_repo
        self._ai_provider = ai_provider

    async def _build_user_context(self, user_id: UUID) -> dict[str, Any]:
        user_doc = await self._user_repo.find_user_by_id(user_id) or {}
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        prefs_doc = await self._user_repo.get_preferences(user_id) or {}
        interest_docs = await self._user_repo.get_interests(user_id)
        return {
            "display_name": user_doc.get("display_name"),
            "language_code": settings_doc.get("language_code", "en"),
            "narration_style": settings_doc.get("narration_style", "calm"),
            "default_session_minutes": int(settings_doc.get("default_session_minutes", 60)),
            "preferred_intensity": prefs_doc.get("preferred_intensity", "low"),
            "excluded_categories": list(prefs_doc.get("excluded_categories", [])),
            "interests": [doc["interest_key"] for doc in interest_docs],
        }

    def _pick_category(
        self,
        requested: ContentCategory | None,
        interests: list[str],
        excluded: list[str],
        variation_index: int = 0,
    ) -> str:
        if requested is not None:
            return requested.value
        excluded_set = set(excluded)
        eligible = [key for key in interests if key in _VALID_CATEGORIES and key not in excluded_set]
        if eligible:
            return eligible[variation_index % len(eligible)]
        return ContentCategory.SPACE_AND_ASTRONOMY.value

    async def generate_content(
        self,
        user_id: UUID,
        payload: ContentGenerateRequest,
    ) -> ContentGenerateResponse:
        context = await self._build_user_context(user_id)
        excluded_ids: list[str] = [str(cid) for cid in payload.exclude_content_ids]
        excluded_titles: list[str] = [t.strip() for t in payload.exclude_titles if t.strip()]

        if not payload.allow_cache:
            recent_ids, recent_titles = await self._content_repo.get_recent_user_content_history(
                user_id, limit=25
            )
            excluded_ids = list(dict.fromkeys([*excluded_ids, *recent_ids]))
            excluded_titles = list(dict.fromkeys([*excluded_titles, *recent_titles]))

        variation_index = max(len(excluded_ids), len(excluded_titles))
        category = self._pick_category(
            payload.category,
            context["interests"],
            context["excluded_categories"],
            variation_index=variation_index,
        )
        style_value = (
            payload.narration_style.value
            if payload.narration_style is not None
            else context["narration_style"]
        )
        narration_style = NarrationStyle(style_value)
        language_code = payload.language_code or context["language_code"]
        intensity_level = context["preferred_intensity"]
        target_minutes = payload.target_duration_minutes or min(18, max(10, context["default_session_minutes"] // 4))
        target_seconds = int(target_minutes * 60)
        chunk_count = 5 if target_minutes <= 6 else (7 if target_minutes <= 12 else 9)
        custom_topic = (payload.topic or "").strip()

        if payload.allow_cache and not custom_topic:
            cached = await self._content_repo.find_cached_content(
                category=category,
                content_type=payload.content_type.value,
                language_code=language_code,
                narration_style=narration_style.value,
                session_stage=payload.session_stage.value,
                exclude_content_ids=excluded_ids or None,
                prompt_version=PROMPT_VERSION,
            )
            if cached is not None:
                item_doc, chunk_docs = cached
                return ContentGenerateResponse(
                    job_id=None,
                    cache_hit=True,
                    provider=item_doc.get("source_name") or "cache",
                    model_name=item_doc.get("generation_model") or "cached",
                    latency_ms=0,
                    content=_to_item_response(item_doc),
                    chunks=[_to_chunk_response(doc) for doc in chunk_docs],
                )

        gen_request = ContentGenerationRequest(
            topic=custom_topic,
            category=category,
            content_type=payload.content_type.value,
            language_code=language_code,
            target_duration_seconds=target_seconds,
            chunk_count=chunk_count,
            narration_style=narration_style,
            session_stage=payload.session_stage,
            intensity_level=intensity_level,
            excluded_categories=context["excluded_categories"],
            exclude_titles=excluded_titles,
            variation_index=variation_index,
            user_context={"display_name": context["display_name"]},
        )

        job_doc = await self._content_repo.create_generation_job(
            user_id=user_id,
            provider=self._ai_provider.provider_name,
            model_name="pending",
            prompt_version=PROMPT_VERSION,
            request_params={
                "category": category,
                "content_type": payload.content_type.value,
                "language_code": language_code,
                "topic": custom_topic,
                "narration_style": narration_style.value,
                "session_stage": payload.session_stage.value,
                "target_duration_seconds": target_seconds,
            },
        )
        job_id = UUID(job_doc["_id"])

        try:
            draft = await self._ai_provider.generate_content(gen_request)
        except ServiceUnavailableError as exc:
            await self._content_repo.complete_generation_job(
                user_id=user_id,
                job_id=job_id,
                status="failed",
                error_message=exc.message,
            )
            raise
        except Exception as exc:
            await self._content_repo.complete_generation_job(
                user_id=user_id,
                job_id=job_id,
                status="failed",
                error_message=str(exc),
            )
            raise ServiceUnavailableError("Failed to generate bedtime content.") from exc

        safety = validate_generated_draft(draft)
        safety_report = {
            "approved": safety.approved,
            "reasons": safety.reasons,
            "word_count": safety.word_count,
            "estimated_duration_seconds": safety.estimated_duration_seconds,
        }
        chunks = [c.strip() for c in draft.chunks if c.strip()] or (
            [draft.body_text.strip()] if draft.body_text.strip() else []
        )

        if not safety.approved:
            await self._content_repo.save_generated_content_and_item(
                user_id=user_id,
                job_id=job_id,
                title=draft.title or "Rejected draft",
                description=draft.description,
                category=category,
                content_type=payload.content_type.value,
                language_code=language_code,
                narration_style=narration_style.value,
                intensity_level=intensity_level,
                session_stage=payload.session_stage.value,
                duration_seconds=safety.estimated_duration_seconds,
                provider_name=draft.provider_name,
                model_name=draft.model_name,
                model_version=draft.model_version,
                chunks=chunks or [""],
                safety_status="rejected",
                safety_report=safety_report,
                prompt_version=PROMPT_VERSION,
            )
            await self._content_repo.complete_generation_job(
                user_id=user_id,
                job_id=job_id,
                status="failed",
                model_version=draft.model_version,
                input_tokens=draft.input_tokens,
                output_tokens=draft.output_tokens,
                estimated_cost_usd=draft.estimated_cost_usd,
                latency_ms=draft.latency_ms,
                error_message="; ".join(safety.reasons),
            )
            raise ValidationError(
                message="Generated content did not pass bedtime safety checks.",
                details={"reasons": safety.reasons},
            )

        item_doc, chunk_docs = await self._content_repo.save_generated_content_and_item(
            user_id=user_id,
            job_id=job_id,
            title=draft.title,
            description=draft.description,
            category=draft.category or category,
            content_type=payload.content_type.value,
            language_code=language_code,
            narration_style=narration_style.value,
            intensity_level=intensity_level,
            session_stage=payload.session_stage.value,
            duration_seconds=draft.estimated_duration_seconds or safety.estimated_duration_seconds,
            provider_name=draft.provider_name,
            model_name=draft.model_name,
            model_version=draft.model_version,
            chunks=chunks,
            safety_status="approved",
            safety_report=safety_report,
            prompt_version=PROMPT_VERSION,
        )
        assert item_doc is not None

        await self._content_repo.complete_generation_job(
            user_id=user_id,
            job_id=job_id,
            status="succeeded",
            model_version=draft.model_version,
            input_tokens=draft.input_tokens,
            output_tokens=draft.output_tokens,
            estimated_cost_usd=draft.estimated_cost_usd,
            latency_ms=draft.latency_ms,
        )

        return ContentGenerateResponse(
            job_id=job_id,
            cache_hit=False,
            provider=draft.provider_name,
            model_name=draft.model_name,
            latency_ms=draft.latency_ms or 0,
            content=_to_item_response(item_doc),
            chunks=[_to_chunk_response(doc) for doc in chunk_docs],
        )

    async def get_content_detail(self, content_id: UUID) -> ContentDetailResponse:
        item_doc = await self._content_repo.get_published_content_by_id(content_id)
        if item_doc is None:
            raise NotFoundError("Content item not found.")
        chunk_docs = await self._content_repo.get_chunks_for_content(content_id)
        chunks = [_to_chunk_response(doc) for doc in chunk_docs]
        full_text = item_doc.get("content_text") or "\n\n".join(c.chunk_text for c in chunks)
        return ContentDetailResponse(
            content=_to_item_response(item_doc),
            chunks=chunks,
            full_text=full_text,
        )

    async def list_content(
        self,
        *,
        category: str | None = None,
        content_type: str | None = None,
        limit: int = 20,
    ) -> ContentListResponse:
        docs = await self._content_repo.list_published_content(
            category=category,
            content_type=content_type,
            limit=limit,
        )
        items = [_to_item_response(doc) for doc in docs]
        return ContentListResponse(items=items, total=len(items))

    async def search_content(self, payload: ContentSearchRequest) -> ContentListResponse:
        docs = await self._content_repo.list_published_content(
            category=payload.category.value if payload.category else None,
            content_type=payload.content_type.value if payload.content_type else None,
            intensity_level=payload.intensity_level.value if payload.intensity_level else None,
            max_duration_seconds=payload.max_duration_seconds,
            query_text=payload.query,
            limit=payload.limit,
        )
        items = [_to_item_response(doc) for doc in docs]
        return ContentListResponse(items=items, total=len(items))


def get_generation_service(
    user_repo: UserRepository = Depends(get_user_repository),
    content_repo: ContentRepository = Depends(get_content_repository),
    ai_provider: AIProvider = Depends(get_ai_provider),
) -> GenerationService:
    return GenerationService(
        user_repo=user_repo,
        content_repo=content_repo,
        ai_provider=ai_provider,
    )
