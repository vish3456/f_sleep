"""Gemini REST adapter for generating AI chapter illustrations for story videos."""

import base64
import logging
from typing import Any

import httpx

logger = logging.getLogger("sleepflow.video.images")

_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"


def _extract_inline_image(raw_response: dict[str, Any]) -> tuple[bytes, str] | None:
    for candidate in raw_response.get("candidates") or []:
        parts = ((candidate or {}).get("content") or {}).get("parts") or []
        for part in parts:
            if not isinstance(part, dict):
                continue
            inline = part.get("inlineData") or part.get("inline_data")
            if not isinstance(inline, dict):
                continue
            b64_data = inline.get("data")
            mime_type = str(inline.get("mimeType") or inline.get("mime_type") or "image/jpeg").strip()
            if isinstance(b64_data, str) and b64_data.strip():
                try:
                    return base64.b64decode(b64_data), mime_type
                except Exception:
                    logger.warning("Failed to base64-decode Gemini inline image payload.")
                    return None
    return None


class GeminiSceneImageGenerator:
    """Generates low-glare nocturnal scene artwork via Gemini native image generation."""

    def __init__(
        self,
        *,
        api_key: str,
        model_name: str = "gemini-2.5-flash-image",
        fallback_models: tuple[str, ...] = ("gemini-2.0-flash-exp-image-generation",),
        timeout_seconds: float = 30.0,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self._api_key = api_key.strip()
        primary = model_name.strip().removeprefix("models/").strip() or "gemini-2.5-flash-image"
        candidates: list[str] = [primary]
        for fm in fallback_models:
            clean = fm.strip().removeprefix("models/").strip()
            if clean and clean not in candidates:
                candidates.append(clean)
        self._models = tuple(candidates)
        self._timeout_seconds = timeout_seconds
        self._transport = transport

    @property
    def is_configured(self) -> bool:
        return bool(self._api_key)

    async def generate_scene_image(self, prompt: str) -> tuple[bytes, str] | None:
        """Return ``(image_bytes, mime_type)`` or ``None`` on quota/model/network failure."""
        if not self._api_key or not prompt.strip():
            return None

        headers = {
            "x-goog-api-key": self._api_key,
            "Content-Type": "application/json",
        }
        payload = {
            "contents": [
                {
                    "parts": [
                        {
                            "text": (
                                "Create a serene, painted, ultra-low-glare nocturnal 16:9 bedtime "
                                f"storybook illustration with no text or watermarks. {prompt.strip()}"
                            )
                        }
                    ]
                }
            ],
            "generationConfig": {
                "responseModalities": ["TEXT", "IMAGE"],
            },
        }

        async with httpx.AsyncClient(
            timeout=self._timeout_seconds,
            transport=self._transport,
        ) as client:
            for model in self._models:
                url = f"{_GEMINI_BASE_URL}/{model}:generateContent"
                try:
                    response = await client.post(url, headers=headers, json=payload)
                except httpx.HTTPError as exc:
                    logger.warning("Scene image request failed for model=%s: %s", model, exc)
                    return None

                if response.status_code == 404:
                    logger.info("Scene image model %s returned 404; trying fallback.", model)
                    continue

                if response.status_code >= 400:
                    logger.warning(
                        "Scene image generation failed (model=%s, HTTP %d).",
                        model,
                        response.status_code,
                    )
                    return None

                extracted = _extract_inline_image(response.json())
                if extracted is not None:
                    return extracted
                logger.warning("Scene image model %s returned 200 without inlineData.", model)

        return None
