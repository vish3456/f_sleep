import logging
from typing import Any
from uuid import UUID

from fastapi import Depends

from app.repositories.user_repository import UserRepository, get_user_repository
from app.repositories.voice_repository import VoiceRepository, get_voice_repository
from app.schemas.voice import (
    ExecutionStatus,
    RoutingMode,
    VoiceCommandHistoryResponse,
    VoiceCommandRequest,
    VoiceCommandResponse,
    VoiceIntent,
)
from app.services.ai.factory import get_ai_provider
from app.services.ai.provider import AIProvider
from app.services.voice.intent_router import route_rule_based, validate_llm_intent

logger = logging.getLogger("sleepflow.voice")


def _assistant_message(intent: VoiceIntent, params: dict[str, Any], language_code: str) -> str:
    if language_code == "hi":
        hi_messages: dict[VoiceIntent, str] = {
            VoiceIntent.START_NIGHT: "चलिए, आपकी शांत रात शुरू करते हैं।",
            VoiceIntent.PAUSE: "अभी कहानी रोक दी है।",
            VoiceIntent.STOP: "ठीक है, सत्र बंद कर दिया है। शुभ रात्रि।",
            VoiceIntent.NEXT_STORY: "आपके लिए अगली शांत कहानी ला रहे हैं।",
            VoiceIntent.PREVIOUS_CHUNK: "पिछले हिस्से पर वापस जा रहे हैं।",
            VoiceIntent.REPEAT: "यह हिस्सा फिर से सुना रहे हैं।",
            VoiceIntent.SHORTER: "टाइमर छोटा कर दिया है।",
            VoiceIntent.LONGER: "टाइमर थोड़ा और बढ़ा दिया है।",
            VoiceIntent.CALMER: "आवाज़ को और धीमा व शांत कर दिया है।",
            VoiceIntent.SLOWER: "बोलने की गति धीमी कर दी है।",
            VoiceIntent.FASTER: "बोलने की गति थोड़ी बढ़ा दी है।",
            VoiceIntent.CHANGE_LANGUAGE: (
                "भाषा हिन्दी में बदल दी है।"
                if params.get("language_code") == "hi"
                else "Language switched to English."
            ),
            VoiceIntent.CHANGE_TOPIC: "इस विषय पर एक शांत कहानी तैयार कर रहे हैं।",
            VoiceIntent.UNKNOWN: "माफ़ कीजिए, मैं समझ नहीं पाया। आप 'अगली कहानी' या 'और शांत' कह सकते हैं।",
        }
        return hi_messages[intent]

    en_messages: dict[VoiceIntent, str] = {
        VoiceIntent.START_NIGHT: "Starting your calm evening session.",
        VoiceIntent.PAUSE: "Paused for now.",
        VoiceIntent.STOP: "Stopped playback and ended tonight's session. Good night.",
        VoiceIntent.NEXT_STORY: "Loading the next calm story for you.",
        VoiceIntent.PREVIOUS_CHUNK: "Going back to the previous section.",
        VoiceIntent.REPEAT: "Repeating this section.",
        VoiceIntent.SHORTER: (
            f"Timer updated to {params['duration_minutes']} minutes."
            if "duration_minutes" in params
            else "Shortening tonight's timer."
        ),
        VoiceIntent.LONGER: f"Added {params.get('add_minutes', 15)} minutes to tonight's timer.",
        VoiceIntent.CALMER: "Switching to Deep Sleep — softer, slower, and calmer.",
        VoiceIntent.SLOWER: "Slowing the narration down.",
        VoiceIntent.FASTER: "Slightly increasing the narration pace.",
        VoiceIntent.CHANGE_LANGUAGE: (
            "हिन्दी में बदल रहे हैं।"
            if params.get("language_code") == "hi"
            else "Switching to English."
        ),
        VoiceIntent.CHANGE_TOPIC: (
            f"Finding a calm story about {params['topic']}."
            if params.get("topic")
            else "Changing tonight's story topic."
        ),
        VoiceIntent.UNKNOWN: "I didn't catch that command. Try 'make it calmer', 'next story', or 'stop'.",
    }
    return en_messages[intent]


def _to_response(doc: dict[str, Any], message: str) -> VoiceCommandResponse:
    return VoiceCommandResponse(
        command_id=UUID(doc["_id"]),
        session_id=UUID(doc["session_id"]),
        transcript=doc["transcript"],
        detected_intent=VoiceIntent(doc["detected_intent"]),
        intent_parameters=dict(doc.get("intent_parameters") or {}),
        routing_mode=RoutingMode(doc["routing_mode"]),
        confidence=doc.get("confidence"),
        execution_status=ExecutionStatus(doc["execution_status"]),
        assistant_message=message,
        created_at=doc["created_at"],
    )


class VoiceService:
    """Hybrid voice intent orchestration (rule-based first, validated LLM fallback)."""

    def __init__(
        self,
        *,
        voice_repo: VoiceRepository,
        user_repo: UserRepository,
        ai_provider: AIProvider,
    ) -> None:
        self._voice_repo = voice_repo
        self._user_repo = user_repo
        self._ai_provider = ai_provider

    async def handle_command(
        self,
        user_id: UUID,
        session_id: UUID,
        payload: VoiceCommandRequest,
    ) -> VoiceCommandResponse:
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        language_code = payload.language_code or settings_doc.get("language_code", "en")

        match = route_rule_based(payload.transcript)
        if match is None and payload.alternatives:
            for alt in payload.alternatives:
                alt_match = route_rule_based(alt)
                if alt_match is not None:
                    match = alt_match
                    break

        if match is not None:
            intent = match.intent
            params = match.parameters
            routing_mode = RoutingMode.RULE_BASED
            confidence: float | None = match.confidence
        else:
            llm_input = payload.transcript
            if payload.alternatives:
                alts = " | ".join(payload.alternatives[:4])
                llm_input = f"Transcript: {payload.transcript} | Alternatives: {alts}"
            try:
                raw_llm = await self._ai_provider.classify_intent(llm_input)
                intent, params = validate_llm_intent(raw_llm)
                if intent == VoiceIntent.UNKNOWN:
                    routing_mode = RoutingMode.FALLBACK
                    confidence = 0.0
                else:
                    routing_mode = RoutingMode.LLM
                    confidence = 0.78
            except Exception as exc:
                logger.warning("LLM intent classification degraded to fallback: %s", exc)
                intent = VoiceIntent.UNKNOWN
                params = {}
                routing_mode = RoutingMode.FALLBACK
                confidence = 0.0

        logger.info(
            "Voice command session=%s mode=%s intent=%s transcript=%r params=%s",
            session_id,
            routing_mode.value,
            intent.value,
            payload.transcript,
            params,
        )

        execution_status = (
            ExecutionStatus.EXECUTED if intent != VoiceIntent.UNKNOWN else ExecutionStatus.IGNORED
        )
        msg_lang = params.get("language_code") if intent == VoiceIntent.CHANGE_LANGUAGE else language_code
        message = _assistant_message(intent, params, str(msg_lang or "en"))

        doc = await self._voice_repo.create_command(
            user_id=user_id,
            session_id=session_id,
            transcript=payload.transcript,
            detected_intent=intent.value,
            intent_parameters=params,
            routing_mode=routing_mode.value,
            confidence=confidence,
            execution_status=execution_status.value,
        )
        return _to_response(doc, message)

    async def list_session_commands(
        self,
        user_id: UUID,
        session_id: UUID,
        limit: int = 30,
    ) -> VoiceCommandHistoryResponse:
        settings_doc = await self._user_repo.get_settings(user_id) or {}
        language_code = settings_doc.get("language_code", "en")
        docs = await self._voice_repo.list_session_commands(user_id, session_id, limit=limit)
        items = [
            _to_response(
                doc,
                _assistant_message(
                    VoiceIntent(doc["detected_intent"]),
                    dict(doc.get("intent_parameters") or {}),
                    language_code,
                ),
            )
            for doc in docs
        ]
        return VoiceCommandHistoryResponse(items=items, total=len(items))


def get_voice_service(
    voice_repo: VoiceRepository = Depends(get_voice_repository),
    user_repo: UserRepository = Depends(get_user_repository),
    ai_provider: AIProvider = Depends(get_ai_provider),
) -> VoiceService:
    return VoiceService(
        voice_repo=voice_repo,
        user_repo=user_repo,
        ai_provider=ai_provider,
    )
