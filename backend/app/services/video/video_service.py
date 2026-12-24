"""Orchestrates story-based video generation with caching, Veo polling & ambient fallback."""

import logging
import re
from typing import Any
from uuid import UUID

from fastapi import Depends

from app.core.config import settings
from app.core.exceptions import NotFoundError, ServiceUnavailableError
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.video_repository import VideoRepository, get_video_repository
from app.schemas.video import (
    StoryVideoGenerateRequest,
    StoryVideoListResponse,
    StoryVideoResponse,
    StoryVideoSceneResponse,
    VideoRenderMode,
)
from app.services.video.ambient_provider import AmbientCinemaVideoProvider
from app.services.video.provider import StoryVideoProvider, StoryVideoSceneDraft
from app.services.video.storyboard import build_story_scenes
from app.services.video.veo_provider import VeoVideoProvider

logger = logging.getLogger("sleepflow.video")

_PARAGRAPH_SPLIT_RE = re.compile(r"\n\s*\n+")


def _scene_draft_to_dict(scene: StoryVideoSceneDraft) -> dict[str, Any]:
    return {
        "chunk_index": scene.chunk_index,
        "scene_title": scene.scene_title,
        "caption": scene.caption,
        "visual_prompt": scene.visual_prompt,
        "atmosphere": scene.atmosphere.value,
        "palette": list(scene.palette),
        "motion_style": scene.motion_style.value,
        "duration_seconds": scene.duration_seconds,
    }


def _doc_to_response(doc: dict[str, Any]) -> StoryVideoResponse:
    scenes = [StoryVideoSceneResponse(**s) for s in (doc.get("scenes") or [])]
    return StoryVideoResponse(
        video_id=UUID(str(doc["_id"])),
        content_id=UUID(str(doc["content_id"])),
        title=str(doc["title"]),
        language_code=str(doc.get("language_code") or "en"),
        provider=str(doc["provider"]),
        model_name=str(doc["model_name"]),
        render_mode=str(doc["render_mode"]),
        status=str(doc["status"]),
        aspect_ratio=str(doc["aspect_ratio"]),
        total_duration_seconds=int(doc.get("total_duration_seconds") or 60),
        video_url=doc.get("video_url"),
        scenes=scenes,
        disclosure=doc.get("disclosure"),
        created_at=doc["created_at"],
        updated_at=doc["updated_at"],
    )


def _split_curated_text(content_text: str | None) -> list[str]:
    if not content_text or not content_text.strip():
        return []
    blocks = [b.strip() for b in _PARAGRAPH_SPLIT_RE.split(content_text.strip()) if b.strip()]
    return blocks[:12]


class StoryVideoService:
    """Builds story-synced bedtime videos using Ambient Cinema or Google Veo."""

    def __init__(
        self,
        *,
        content_repo: ContentRepository,
        video_repo: VideoRepository,
        ambient_provider: StoryVideoProvider | None = None,
        veo_provider: StoryVideoProvider | None = None,
    ) -> None:
        self._content_repo = content_repo
        self._video_repo = video_repo
        self._ambient = ambient_provider or AmbientCinemaVideoProvider()
        self._veo = veo_provider or VeoVideoProvider(
            api_key=settings.gemini_api_key,
            model_name=settings.video_model_name,
        )

    async def _load_story_chunks(self, content_id: UUID) -> tuple[dict[str, Any], list[str]]:
        item = await self._content_repo.get_published_content_by_id(content_id)
        if item is None:
            raise NotFoundError("Story content not found.")
        chunk_docs = await self._content_repo.get_chunks_for_content(content_id)
        if chunk_docs:
            texts = [str(c.get("chunk_text") or "").strip() for c in chunk_docs]
            return item, [t for t in texts if t]
        # Curated items store prose inside content_items.content_text.
        return item, _split_curated_text(item.get("content_text"))

    def _should_use_veo(self, requested_mode: VideoRenderMode) -> bool:
        if requested_mode == VideoRenderMode.AMBIENT_CINEMA:
            return False
        if requested_mode == VideoRenderMode.VEO_CLIP:
            return True
        return settings.video_provider.lower() in {"veo", "hybrid"} and bool(
            settings.gemini_api_key.strip()
        )

    async def generate_or_get_video(
        self,
        user_id: UUID,
        content_id: UUID,
        payload: StoryVideoGenerateRequest,
    ) -> StoryVideoResponse:
        if not payload.force_regenerate:
            cached = await self._video_repo.get_by_content(user_id, content_id)
            if cached is not None and cached.get("aspect_ratio") == payload.aspect_ratio.value:
                if payload.render_mode == VideoRenderMode.AUTO or (
                    cached.get("render_mode") == payload.render_mode.value
                ):
                    return _doc_to_response(cached)

        item, chunk_texts = await self._load_story_chunks(content_id)
        title = str(item.get("title") or "Bedtime Story")
        category = str(item.get("category") or "fiction_and_storytelling")
        language_code = str(item.get("language_code") or "en")
        duration_seconds = int(item.get("duration_seconds") or max(120, len(chunk_texts) * 60))

        scenes = build_story_scenes(
            title=title,
            category=category,
            language_code=language_code,
            chunk_texts=chunk_texts or [item.get("description") or title],
            total_duration_seconds=duration_seconds,
        )

        use_veo = self._should_use_veo(payload.render_mode)
        render_result = None
        if use_veo:
            try:
                render_result = await self._veo.render_story_video(
                    title=title,
                    scenes=scenes,
                    aspect_ratio=payload.aspect_ratio.value,
                )
            except ServiceUnavailableError as exc:
                logger.warning("Veo unavailable, checking fallback: %s", exc.message)
                if not settings.video_allow_storyboard_fallback:
                    raise
                fallback = await self._ambient.render_story_video(
                    title=title,
                    scenes=scenes,
                    aspect_ratio=payload.aspect_ratio.value,
                )
                render_result = type(fallback)(
                    provider=fallback.provider,
                    model_name=fallback.model_name,
                    render_mode=fallback.render_mode,
                    status=fallback.status,
                    video_url=None,
                    disclosure=(
                        f"Cloud MP4 video is unavailable ({exc.message}) — playing interactive "
                        "Ambient Story Cinema synchronized to every chapter instead."
                    ),
                )

        if render_result is None:
            render_result = await self._ambient.render_story_video(
                title=title,
                scenes=scenes,
                aspect_ratio=payload.aspect_ratio.value,
            )

        total_duration = max(1, sum(s.duration_seconds for s in scenes))
        saved = await self._video_repo.upsert_video(
            user_id,
            content_id,
            {
                "title": title[:240],
                "language_code": language_code,
                "provider": render_result.provider,
                "model_name": render_result.model_name,
                "render_mode": render_result.render_mode,
                "status": render_result.status,
                "aspect_ratio": payload.aspect_ratio.value,
                "total_duration_seconds": total_duration,
                "video_url": render_result.video_url,
                "external_operation_name": render_result.external_operation_name,
                "scenes": [_scene_draft_to_dict(s) for s in scenes],
                "disclosure": render_result.disclosure,
                "error_message": render_result.error_message,
            },
        )
        return _doc_to_response(saved)

    async def get_video(self, user_id: UUID, content_id: UUID) -> StoryVideoResponse:
        doc = await self._video_repo.get_by_content(user_id, content_id)
        if doc is None:
            raise NotFoundError("No generated video found for this story yet.")

        if doc.get("status") == "rendering" and doc.get("external_operation_name"):
            try:
                polled = await self._veo.poll_operation(str(doc["external_operation_name"]))
                if polled.status != "rendering":
                    doc = await self._video_repo.upsert_video(
                        user_id,
                        content_id,
                        {
                            "title": doc["title"],
                            "language_code": doc.get("language_code", "en"),
                            "provider": polled.provider,
                            "model_name": polled.model_name,
                            "render_mode": polled.render_mode,
                            "status": polled.status,
                            "aspect_ratio": doc["aspect_ratio"],
                            "total_duration_seconds": int(doc.get("total_duration_seconds") or 60),
                            "video_url": polled.video_url,
                            "external_operation_name": polled.external_operation_name,
                            "scenes": doc.get("scenes") or [],
                            "disclosure": polled.disclosure or doc.get("disclosure"),
                            "error_message": polled.error_message,
                        },
                    )
            except ServiceUnavailableError as exc:
                logger.warning("Veo poll skipped: %s", exc.message)

        return _doc_to_response(doc)

    async def list_videos(self, user_id: UUID, limit: int = 20) -> StoryVideoListResponse:
        docs = await self._video_repo.list_videos(user_id, limit=limit)
        items = [_doc_to_response(d) for d in docs]
        return StoryVideoListResponse(items=items, total=len(items))


def get_story_video_service(
    content_repo: ContentRepository = Depends(get_content_repository),
    video_repo: VideoRepository = Depends(get_video_repository),
) -> StoryVideoService:
    return StoryVideoService(content_repo=content_repo, video_repo=video_repo)
