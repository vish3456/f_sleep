import re
from dataclasses import dataclass
from typing import Any

from app.schemas.common import ContentCategory, normalize_language_code
from app.schemas.voice import VoiceIntent

_VALID_CATEGORIES: frozenset[str] = frozenset(cat.value for cat in ContentCategory)

_CATEGORY_KEYWORDS: list[tuple[tuple[str, ...], str]] = [
    (("space", "astronomy", "stars", "star", "galaxy", "moon", "planet", "cosmos", "अंतरिक्ष", "तारे", "चाँद", "चांद", "ब्रह्मांड", "ग्रह"), "space_and_astronomy"),
    (("mystery", "mysterious", "puzzle", "secret", "रहस्य", "रहस्यमय", "पहेली"), "mystery"),
    (("history", "ancient", "historical", "past", "इतिहास", "प्राचीन", "पुराना"), "history"),
    (("nature", "wildlife", "forest", "ocean", "rain", "river", "mountains", "प्रकृति", "जंगल", "बारिश", "नदी", "पहाड़", "समुद्र"), "nature_and_wildlife"),
    (("mythology", "myth", "legend", "folklore", "पौराणिक", "लोककथा", "कथा"), "mythology"),
    (("science", "technology", "tech", "physics", "biology", "विज्ञान", "तकनीक"), "science_and_technology"),
    (("philosophy", "stoic", "wisdom", "philosophical", "दर्शन", "चिंतन"), "philosophy"),
    (("psychology", "mind", "breathing", "calm mind", "thoughts", "मनोविज्ञान", "मन", "साँस", "सांस"), "psychology"),
    (("podcast", "educational podcast", "पॉडकास्ट"), "educational_podcasts"),
    (("fact", "facts", "general knowledge", "trivia", "तथ्य", "सामान्य ज्ञान"), "general_knowledge"),
    (("fiction", "bedtime story", "story", "tale", "कहानी", "किस्सा"), "fiction_and_storytelling"),
]

_INTENT_ALIASES: dict[str, VoiceIntent] = {
    "start_night": VoiceIntent.START_NIGHT,
    "start": VoiceIntent.START_NIGHT,
    "resume": VoiceIntent.START_NIGHT,
    "play": VoiceIntent.START_NIGHT,
    "pause": VoiceIntent.PAUSE,
    "stop": VoiceIntent.STOP,
    "end": VoiceIntent.STOP,
    "next_story": VoiceIntent.NEXT_STORY,
    "next": VoiceIntent.NEXT_STORY,
    "skip": VoiceIntent.NEXT_STORY,
    "previous_chunk": VoiceIntent.PREVIOUS_CHUNK,
    "previous": VoiceIntent.PREVIOUS_CHUNK,
    "back": VoiceIntent.PREVIOUS_CHUNK,
    "repeat": VoiceIntent.REPEAT,
    "replay": VoiceIntent.REPEAT,
    "shorter": VoiceIntent.SHORTER,
    "longer": VoiceIntent.LONGER,
    "extend": VoiceIntent.LONGER,
    "calmer": VoiceIntent.CALMER,
    "softer": VoiceIntent.CALMER,
    "whisper": VoiceIntent.CALMER,
    "deep_sleep": VoiceIntent.CALMER,
    "slower": VoiceIntent.SLOWER,
    "faster": VoiceIntent.FASTER,
    "change_language": VoiceIntent.CHANGE_LANGUAGE,
    "language": VoiceIntent.CHANGE_LANGUAGE,
    "change_topic": VoiceIntent.CHANGE_TOPIC,
    "topic": VoiceIntent.CHANGE_TOPIC,
    "unknown": VoiceIntent.UNKNOWN,
}

_STOP_PHRASES = (
    "stop everything",
    "end session",
    "turn off",
    "good night stop",
    "बंद करो",
    "सब बंद",
    "सत्र बंद",
    "बंद कर दो",
)
_PAUSE_PHRASES = (
    "pause",
    "hold on",
    "wait a moment",
    "पॉज़",
    "थोड़ा रुको",
    "रुक जाओ",
)
_START_PHRASES = (
    "start my night",
    "start session",
    "resume",
    "continue playing",
    "keep playing",
    "शुरू करो",
    "रात शुरू",
    "चलाओ",
    "फिर से चलाओ",
)
_REPEAT_PHRASES = (
    "repeat that",
    "repeat",
    "say that again",
    "replay",
    "दोहराओ",
    "फिर से सुनाओ",
    "फिर से बोलो",
    "फिर से",
)
_NEXT_PHRASES = (
    "next story",
    "another story",
    "play the next story",
    "play next",
    "different story",
    "skip this",
    "skip",
    "अगली कहानी",
    "दूसरी कहानी",
    "आगे बढ़ो",
    "अगला",
)
_PREVIOUS_PHRASES = (
    "previous",
    "go back",
    "last part",
    "पिछला",
    "पिछली",
    "वापस जाओ",
)
_CALMER_PHRASES = (
    "make it calmer",
    "calmer",
    "softer",
    "quieter",
    "whisper",
    "deep sleep",
    "sleepier",
    "more peaceful",
    "और शांत",
    "शांत करो",
    "धीमी आवाज़",
    "धीमी आवाज",
    "गहरी नींद",
)
_SLOWER_PHRASES = (
    "slower",
    "slow down",
    "speak slower",
    "धीमा",
    "धीरे बोलो",
    "और धीरे",
)
_FASTER_PHRASES = (
    "faster",
    "speed up",
    "speak faster",
    "तेज़ करो",
    "तेज करो",
    "जल्दी बोलो",
)
_HINDI_LANG_PHRASES = (
    "switch to hindi",
    "in hindi",
    "speak hindi",
    "change to hindi",
    "हिन्दी में",
    "हिंदी में",
    "हिन्दी",
    "हिंदी",
)
_ENGLISH_LANG_PHRASES = (
    "switch to english",
    "in english",
    "speak english",
    "change to english",
    "अंग्रेजी में",
    "अंग्रेज़ी में",
    "इंग्लिश में",
)

_EN_TOPIC_PATTERNS = (
    re.compile(r"(?:tell me|play|read|give me)\s+(?:a|an|something)?\s*(?:about|on)?\s*(.+)", re.IGNORECASE),
    re.compile(r"(?:story|something)\s+(?:about|on)\s+(.+)", re.IGNORECASE),
    re.compile(r"switch\s+topic\s+to\s+(.+)", re.IGNORECASE),
)
_HI_TOPIC_PATTERNS = (
    re.compile(r"(.+?)\s+(?:की|पर)\s+कहानी"),
    re.compile(r"(.+?)\s+के\s+बारे\s+में"),
    re.compile(r"(.+?)\s+सुनाओ"),
)
_ADD_MIN_PATTERN = re.compile(r"(?:add|extend|plus)\s+(\d{1,3})\s*(?:min|minute|minutes)?", re.IGNORECASE)
_SET_MIN_PATTERN = re.compile(r"(?:set\s+timer\s+to|timer\s+to|for)?\s*(\d{1,3})\s*(?:min|minute|minutes|मिनट)", re.IGNORECASE)


@dataclass(frozen=True)
class RuleMatch:
    intent: VoiceIntent
    parameters: dict[str, Any]
    confidence: float = 0.95


def _clamp_int(value: int, low: int, high: int) -> int:
    return max(low, min(high, value))


def _match_category(text: str) -> str | None:
    lowered = text.lower()
    for keywords, category in _CATEGORY_KEYWORDS:
        if any(kw in lowered for kw in keywords):
            return category
    return None


def _clean_topic(raw: str) -> str:
    cleaned = re.sub(r"[.!?।,]+$", "", raw.strip())
    cleaned = re.sub(r"^(?:a|an|the|some|me|please|story|calm|bedtime)\s+", "", cleaned, flags=re.IGNORECASE)
    return cleaned.strip()[:120]


def route_rule_based(transcript: str) -> RuleMatch | None:
    """Fast deterministic router for common English and Hindi bedtime voice commands."""
    raw = transcript.strip()
    lowered = raw.lower()
    compact = re.sub(r"[.!?,।॥]+", " ", lowered).strip()
    compact = re.sub(r"\s+", " ", compact)

    if any(p in compact for p in _STOP_PHRASES) or compact == "stop" or compact == "रुको":
        return RuleMatch(VoiceIntent.STOP, {}, 0.98)

    if any(p in compact for p in _PAUSE_PHRASES):
        return RuleMatch(VoiceIntent.PAUSE, {}, 0.95)

    if any(p in compact for p in _HINDI_LANG_PHRASES):
        if "about" not in compact and "की कहानी" not in raw:
            return RuleMatch(VoiceIntent.CHANGE_LANGUAGE, {"language_code": "hi"}, 0.96)
    if any(p in compact for p in _ENGLISH_LANG_PHRASES):
        if "about" not in compact and "की कहानी" not in raw:
            return RuleMatch(VoiceIntent.CHANGE_LANGUAGE, {"language_code": "en"}, 0.96)

    if any(p in compact for p in _REPEAT_PHRASES):
        return RuleMatch(VoiceIntent.REPEAT, {}, 0.96)

    if any(p in compact for p in _NEXT_PHRASES):
        return RuleMatch(VoiceIntent.NEXT_STORY, {}, 0.95)

    if any(p in compact for p in _PREVIOUS_PHRASES):
        return RuleMatch(VoiceIntent.PREVIOUS_CHUNK, {}, 0.95)

    if any(p in compact for p in _CALMER_PHRASES):
        return RuleMatch(VoiceIntent.CALMER, {}, 0.94)

    if any(p in compact for p in _SLOWER_PHRASES):
        return RuleMatch(VoiceIntent.SLOWER, {}, 0.94)

    if any(p in compact for p in _FASTER_PHRASES):
        return RuleMatch(VoiceIntent.FASTER, {}, 0.93)

    if any(p in compact for p in _START_PHRASES):
        return RuleMatch(VoiceIntent.START_NIGHT, {}, 0.96)

    # Timer duration extensions / adjustments
    add_match = _ADD_MIN_PATTERN.search(compact)
    if add_match:
        minutes = _clamp_int(int(add_match.group(1)), 5, 60)
        return RuleMatch(VoiceIntent.LONGER, {"add_minutes": minutes}, 0.93)
    if any(p in compact for p in ("make it longer", "longer", "extend", "बढ़ाओ", "और देर")):
        return RuleMatch(VoiceIntent.LONGER, {"add_minutes": 15}, 0.91)

    if any(p in compact for p in ("make it shorter", "shorter", "छोटा करो", "कम करो")):
        set_match = _SET_MIN_PATTERN.search(compact)
        params: dict[str, Any] = {}
        if set_match:
            params["duration_minutes"] = _clamp_int(int(set_match.group(1)), 5, 240)
        return RuleMatch(VoiceIntent.SHORTER, params, 0.92)

    set_match = _SET_MIN_PATTERN.search(compact)
    if set_match:
        minutes = _clamp_int(int(set_match.group(1)), 5, 240)
        return RuleMatch(VoiceIntent.SHORTER, {"duration_minutes": minutes}, 0.92)

    # Topic / category changes (English + Hindi)
    for pattern in (*_HI_TOPIC_PATTERNS, *_EN_TOPIC_PATTERNS):
        match = pattern.search(raw)
        if match:
            extracted = _clean_topic(match.group(1))
            if extracted:
                category = _match_category(raw) or _match_category(extracted)
                params = {"topic": extracted}
                if category:
                    params["category"] = category
                return RuleMatch(VoiceIntent.CHANGE_TOPIC, params, 0.90)

    return None


def validate_llm_intent(raw: dict[str, Any]) -> tuple[VoiceIntent, dict[str, Any]]:
    """Strictly validate and sanitize LLM-extracted intent and parameters."""
    if not isinstance(raw, dict):
        return VoiceIntent.UNKNOWN, {}

    raw_intent = str(raw.get("intent", "unknown")).strip().lower().replace("-", "_").replace(" ", "_")
    intent = _INTENT_ALIASES.get(raw_intent, VoiceIntent.UNKNOWN)

    raw_params = raw.get("parameters")
    if not isinstance(raw_params, dict):
        return intent, {}

    clean_params: dict[str, Any] = {}

    category = raw_params.get("category")
    if isinstance(category, str):
        cat_clean = category.strip().lower().replace(" ", "_").replace("-", "_")
        if cat_clean in _VALID_CATEGORIES:
            clean_params["category"] = cat_clean

    topic = raw_params.get("topic")
    if isinstance(topic, str):
        topic_clean = _clean_topic(topic)
        if topic_clean:
            clean_params["topic"] = topic_clean

    lang = raw_params.get("language_code")
    if isinstance(lang, str):
        try:
            normalized = normalize_language_code(lang)
            if normalized:
                clean_params["language_code"] = normalized
        except ValueError:
            pass

    duration_minutes = raw_params.get("duration_minutes")
    if isinstance(duration_minutes, (int, float)) and not isinstance(duration_minutes, bool):
        clean_params["duration_minutes"] = _clamp_int(int(duration_minutes), 5, 240)

    add_minutes = raw_params.get("add_minutes")
    if isinstance(add_minutes, (int, float)) and not isinstance(add_minutes, bool):
        clean_params["add_minutes"] = _clamp_int(int(add_minutes), 5, 60)

    return intent, clean_params
