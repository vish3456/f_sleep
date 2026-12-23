import asyncio
import json
import logging
import time
from typing import Any

import httpx

from app.core.exceptions import ServiceUnavailableError
from app.services.ai.prompts import PROMPT_VERSION, build_bedtime_story_prompt
from app.services.ai.provider import (
    AIProvider,
    ContentGenerationRequest,
    GeneratedContentDraft,
)

logger = logging.getLogger("sleepflow.ai.gemini")

_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
_INPUT_COST_PER_1K = 0.0001
_OUTPUT_COST_PER_1K = 0.0004


_DEFAULT_MODEL = "gemini-3.5-flash-lite"


def _extract_response_text(raw_response: dict[str, Any]) -> str:
    parts = raw_response["candidates"][0]["content"]["parts"]
    non_thought_texts = [
        p["text"]
        for p in parts
        if isinstance(p, dict) and isinstance(p.get("text"), str) and not p.get("thought")
    ]
    if non_thought_texts:
        return non_thought_texts[-1]
    raise ValueError("No non-thought text part found in Gemini response.")


def _extract_error_message(response: httpx.Response) -> str:
    try:
        data = response.json()
        message = data.get("error", {}).get("message")
        if isinstance(message, str) and message.strip():
            return message.strip()[:240]
    except Exception:
        pass
    return ""


def _strip_code_fences(raw_text: str) -> str:
    text = raw_text.strip()
    if text.startswith("```"):
        lines = text.splitlines()
        if len(lines) >= 2:
            lines = lines[1:]
        if lines and lines[-1].strip().startswith("```"):
            lines = lines[:-1]
        text = "\n".join(lines).strip()
    return text


class GeminiAIProvider(AIProvider):
    """Gemini REST adapter using httpx with header-based auth and bounded retries."""

    def __init__(
        self,
        *,
        api_key: str,
        model_name: str = _DEFAULT_MODEL,
        timeout_seconds: float = 60.0,
        max_retries: int = 2,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self._api_key = api_key.strip()
        normalized_model = model_name.strip().removeprefix("models/").strip()
        self._model_name = normalized_model or _DEFAULT_MODEL
        self._timeout_seconds = timeout_seconds
        self._max_retries = max(0, max_retries)
        self._transport = transport

    @property
    def provider_name(self) -> str:
        return "gemini"

    async def _post_json(self, body: dict[str, Any]) -> tuple[dict[str, Any], int]:
        url = f"{_GEMINI_BASE_URL}/{self._model_name}:generateContent"
        headers = {
            "x-goog-api-key": self._api_key,
            "Content-Type": "application/json",
        }
        start = time.perf_counter()
        last_error: str = "Unknown provider error."

        async with httpx.AsyncClient(
            timeout=self._timeout_seconds,
            transport=self._transport,
        ) as client:
            for attempt in range(self._max_retries + 1):
                try:
                    response = await client.post(url, headers=headers, json=body)
                except httpx.TransportError as exc:
                    last_error = f"Transport error: {exc}"
                    if attempt < self._max_retries:
                        await asyncio.sleep(0.15 * (attempt + 1))
                        continue
                    raise ServiceUnavailableError(
                        "AI generation service could not be reached.",
                        details={"provider": self.provider_name},
                    ) from exc

                if response.status_code == 200:
                    latency_ms = int((time.perf_counter() - start) * 1000)
                    return response.json(), latency_ms

                if response.status_code in {429, 500, 502, 503, 504}:
                    last_error = f"HTTP {response.status_code}"
                    if attempt < self._max_retries:
                        await asyncio.sleep(0.15 * (attempt + 1))
                        continue
                    break

                error_detail = _extract_error_message(response)
                logger.warning(
                    "Gemini returned non-retryable HTTP %s%s",
                    response.status_code,
                    f": {error_detail}" if error_detail else "",
                )
                raise ServiceUnavailableError(
                    f"AI provider rejected request (HTTP {response.status_code}).",
                    details={"provider": self.provider_name},
                )

        raise ServiceUnavailableError(
            f"AI provider unavailable after retries ({last_error}).",
            details={"provider": self.provider_name},
        )

    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        system_instruction, user_prompt = build_bedtime_story_prompt(request)
        payload: dict[str, Any] = {
            "system_instruction": {"parts": [{"text": system_instruction}]},
            "contents": [{"role": "user", "parts": [{"text": user_prompt}]}],
            "generationConfig": {
                "temperature": 0.65,
                "maxOutputTokens": 6144,
                "responseMimeType": "application/json",
            },
        }

        raw_response, latency_ms = await self._post_json(payload)

        try:
            text = _extract_response_text(raw_response)
            parsed = json.loads(_strip_code_fences(text))
            title = str(parsed["title"]).strip()
            description = str(parsed.get("description", "")).strip()
            chunks = [str(c).strip() for c in parsed["chunks"] if str(c).strip()]
            if not chunks:
                raise ValueError("Empty chunks list.")
        except (KeyError, IndexError, TypeError, ValueError) as exc:
            raise ServiceUnavailableError(
                "AI provider returned malformed content output.",
                details={"provider": self.provider_name},
            ) from exc

        usage = raw_response.get("usageMetadata") or {}
        in_tokens = usage.get("promptTokenCount")
        out_tokens = usage.get("candidatesTokenCount")
        cost: float | None = None
        if isinstance(in_tokens, int) and isinstance(out_tokens, int):
            cost = round(
                (in_tokens / 1000.0) * _INPUT_COST_PER_1K
                + (out_tokens / 1000.0) * _OUTPUT_COST_PER_1K,
                6,
            )

        body_text = "\n\n".join(chunks)
        return GeneratedContentDraft(
            title=title,
            description=description,
            body_text=body_text,
            chunks=chunks,
            category=request.category,
            provider_name=self.provider_name,
            model_name=self._model_name,
            model_version=str(raw_response.get("modelVersion", self._model_name)),
            prompt_version=PROMPT_VERSION,
            input_tokens=in_tokens if isinstance(in_tokens, int) else None,
            output_tokens=out_tokens if isinstance(out_tokens, int) else None,
            estimated_cost_usd=cost,
            latency_ms=latency_ms,
        )

    async def classify_intent(self, transcript: str) -> dict[str, Any]:
        payload: dict[str, Any] = {
            "system_instruction": {
                "parts": [
                    {
                        "text": (
                            "Classify the English, Hinglish, or Hindi bedtime voice command into strict JSON: "
                            '{"intent": string, "parameters": object}. '
                            "Users may speak casually or have speech-to-text typos/phonetic errors "
                            "(e.g. 'make it karma' -> calmer, 'agli kahani' -> next_story, "
                            "'koi kahani sunao' -> next_story, 'hindi me bolo' -> change_language hi). "
                            "Map any topic, mood, or bedtime story request to change_topic, calmer, or next_story "
                            "instead of unknown. "
                            "Allowed intents: start_night, pause, stop, next_story, previous_chunk, "
                            "repeat, shorter, longer, calmer, slower, faster, change_language, "
                            "change_topic, unknown. "
                            "Allowed optional parameters: category (one of science_and_technology, "
                            "history, mystery, space_and_astronomy, psychology, philosophy, mythology, "
                            "fiction_and_storytelling, general_knowledge, nature_and_wildlife, "
                            "educational_podcasts), topic (short string), language_code ('en' or 'hi'), "
                            "duration_minutes (5..240), add_minutes (5..60)."
                        )
                    }
                ]
            },
            "contents": [{"role": "user", "parts": [{"text": transcript}]}],
            "generationConfig": {
                "temperature": 0.0,
                "maxOutputTokens": 256,
                "responseMimeType": "application/json",
            },
        }
        raw_response, _ = await self._post_json(payload)
        try:
            text = _extract_response_text(raw_response)
            parsed = json.loads(_strip_code_fences(text))
            return {
                "intent": str(parsed.get("intent", "unknown")),
                "parameters": parsed.get("parameters") or {},
            }
        except (KeyError, IndexError, TypeError, ValueError):
            return {"intent": "unknown", "parameters": {}}
