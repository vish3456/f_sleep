"""Google Veo cloud MP4 adapter via Gemini API (long-running REST operations)."""

import logging
from typing import Any

import httpx

from app.core.exceptions import ServiceUnavailableError
from app.services.video.provider import (
    StoryVideoProvider,
    StoryVideoRenderResult,
    StoryVideoSceneDraft,
)

logger = logging.getLogger("sleepflow.video.veo")

_GEMINI_API_ROOT = "https://generativelanguage.googleapis.com/v1beta"
_DEFAULT_VEO_MODEL = "veo-2.0-generate-001"


def _extract_video_uri(operation_data: dict[str, Any]) -> str | None:
    response = operation_data.get("response") or {}
    # Support both generateVideoResponse.generatedSamples and generatedVideos shapes.
    gen_resp = response.get("generateVideoResponse") or {}
    samples = gen_resp.get("generatedSamples") or response.get("generatedVideos") or []
    for sample in samples:
        video = sample.get("video") if isinstance(sample, dict) else None
        if isinstance(video, dict):
            uri = video.get("uri")
            if isinstance(uri, str) and uri.strip():
                return uri.strip()
    return None


class VeoVideoProvider(StoryVideoProvider):
    """Calls Gemini API Veo predictLongRunning endpoint when billed API key is enabled."""

    def __init__(
        self,
        *,
        api_key: str,
        model_name: str = _DEFAULT_VEO_MODEL,
        timeout_seconds: float = 30.0,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self._api_key = api_key.strip()
        self._model_name = model_name.strip().removeprefix("models/").strip() or _DEFAULT_VEO_MODEL
        self._timeout_seconds = timeout_seconds
        self._transport = transport

    @property
    def provider_name(self) -> str:
        return "veo"

    @property
    def model_name(self) -> str:
        return self._model_name

    def _headers(self) -> dict[str, str]:
        return {
            "x-goog-api-key": self._api_key,
            "Content-Type": "application/json",
        }

    async def render_story_video(
        self,
        *,
        title: str,
        scenes: list[StoryVideoSceneDraft],
        aspect_ratio: str,
    ) -> StoryVideoRenderResult:
        if not self._api_key:
            raise ServiceUnavailableError("GEMINI_API_KEY is not configured for Veo video generation.")

        lead_prompt = scenes[0].visual_prompt if scenes else f"Calm night sky inspired by {title}."
        url = f"{_GEMINI_API_ROOT}/models/{self._model_name}:predictLongRunning"
        payload = {
            "instances": [{"prompt": lead_prompt}],
            "parameters": {
                "aspectRatio": aspect_ratio,
                "personGeneration": "dont_allow",
                "sampleCount": 1,
            },
        }
        try:
            async with httpx.AsyncClient(
                timeout=self._timeout_seconds,
                transport=self._transport,
            ) as client:
                response = await client.post(url, headers=self._headers(), json=payload)
        except httpx.HTTPError as exc:
            raise ServiceUnavailableError(f"Veo video service unreachable: {exc}") from exc

        if response.status_code >= 400:
            logger.warning("Veo predictLongRunning returned HTTP %d", response.status_code)
            raise ServiceUnavailableError(
                f"Veo video generation unavailable (HTTP {response.status_code})."
            )

        data = response.json()
        op_name = str(data.get("name") or "").strip()
        if not op_name:
            raise ServiceUnavailableError("Veo response did not include an operation name.")

        if data.get("done"):
            uri = _extract_video_uri(data)
            if uri:
                return StoryVideoRenderResult(
                    provider=self.provider_name,
                    model_name=self.model_name,
                    render_mode="veo_clip",
                    status="ready",
                    video_url=uri,
                    external_operation_name=op_name,
                    disclosure="Rendered as a calming looping MP4 clip via Google Veo.",
                )

        return StoryVideoRenderResult(
            provider=self.provider_name,
            model_name=self.model_name,
            render_mode="veo_clip",
            status="rendering",
            video_url=None,
            external_operation_name=op_name,
            disclosure="Cloud MP4 clip is rendering via Google Veo; Ambient Cinema plays while ready.",
        )

    async def poll_operation(self, operation_name: str) -> StoryVideoRenderResult:
        if not self._api_key:
            raise ServiceUnavailableError("GEMINI_API_KEY is not configured for Veo polling.")
        clean_op = operation_name.strip().lstrip("/")
        url = f"{_GEMINI_API_ROOT}/{clean_op}"
        try:
            async with httpx.AsyncClient(
                timeout=self._timeout_seconds,
                transport=self._transport,
            ) as client:
                response = await client.get(url, headers=self._headers())
        except httpx.HTTPError as exc:
            raise ServiceUnavailableError(f"Veo polling failed: {exc}") from exc

        if response.status_code >= 400:
            raise ServiceUnavailableError(f"Veo status check failed (HTTP {response.status_code}).")

        data = response.json()
        if not data.get("done"):
            return StoryVideoRenderResult(
                provider=self.provider_name,
                model_name=self.model_name,
                render_mode="veo_clip",
                status="rendering",
                external_operation_name=clean_op,
                disclosure="Cloud MP4 clip is still rendering via Google Veo.",
            )

        if data.get("error"):
            err_msg = str((data.get("error") or {}).get("message") or "Veo rendering failed.")
            return StoryVideoRenderResult(
                provider=self.provider_name,
                model_name=self.model_name,
                render_mode="veo_clip",
                status="failed",
                external_operation_name=clean_op,
                error_message=err_msg,
            )

        video_url = _extract_video_uri(data)
        if not video_url:
            return StoryVideoRenderResult(
                provider=self.provider_name,
                model_name=self.model_name,
                render_mode="veo_clip",
                status="failed",
                external_operation_name=clean_op,
                error_message="Veo completed without returning a playable video URL.",
            )

        return StoryVideoRenderResult(
            provider=self.provider_name,
            model_name=self.model_name,
            render_mode="veo_clip",
            status="ready",
            video_url=video_url,
            external_operation_name=clean_op,
            disclosure="Rendered as a calming looping MP4 clip via Google Veo.",
        )
