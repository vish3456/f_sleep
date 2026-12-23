import re
from dataclasses import dataclass
from typing import Any

from app.schemas.common import ContentCategory, normalize_language_code
from app.schemas.voice import VoiceIntent

_VALID_CATEGORIES: frozenset[str] = frozenset(cat.value for cat in ContentCategory)

_CATEGORY_KEYWORDS: list[tuple[tuple[str, ...], str]] = [
    (
        (
            "space", "astronomy", "stars", "star", "galaxy", "moon", "planet", "cosmos",
            "universe", "night sky", "अंतरिक्ष", "तारे", "चाँद", "चांद", "ब्रह्मांड", "ग्रह", "स्पेस",
        ),
        "space_and_astronomy",
    ),
    (
        ("mystery", "mysterious", "puzzle", "secret", "रहस्य", "रहस्यमय", "पहेली", "मिस्ट्री"),
        "mystery",
    ),
    (
        ("history", "ancient", "historical", "empire", "इतिहास", "प्राचीन", "हिस्ट्री"),
        "history",
    ),
    (
        (
            "nature", "wildlife", "forest", "forests", "ocean", "sea", "rain", "river",
            "mountain", "mountains", "jungle", "garden", "प्रकृति", "जंगल", "बारिश", "नदी",
            "पहाड़", "समुद्र", "नेचर",
        ),
        "nature_and_wildlife",
    ),
    (
        ("mythology", "myth", "legend", "folklore", "पौराणिक", "लोककथा", "कथा"),
        "mythology",
    ),
    (
        ("science", "technology", "tech", "physics", "biology", "विज्ञान", "तकनीक", "साइंस"),
        "science_and_technology",
    ),
    (
        ("philosophy", "stoic", "wisdom", "philosophical", "दर्शन", "चिंतन"),
        "philosophy",
    ),
    (
        ("psychology", "mind", "breathing", "calm mind", "thoughts", "मनोविज्ञान", "मन", "साँस", "सांस"),
        "psychology",
    ),
    (
        ("podcast", "educational podcast", "पॉडकास्ट"),
        "educational_podcasts",
    ),
    (
        ("fact", "facts", "general knowledge", "trivia", "तथ्य", "सामान्य ज्ञान"),
        "general_knowledge",
    ),
    (
        ("fiction", "bedtime story", "story", "tale", "kahani", "कहानी", "किस्सा"),
        "fiction_and_storytelling",
    ),
]

_INTENT_ALIASES: dict[str, VoiceIntent] = {
    "start_night": VoiceIntent.START_NIGHT,
    "start": VoiceIntent.START_NIGHT,
    "resume": VoiceIntent.START_NIGHT,
    "resume_playback": VoiceIntent.START_NIGHT,
    "play": VoiceIntent.START_NIGHT,
    "continue": VoiceIntent.START_NIGHT,
    "pause": VoiceIntent.PAUSE,
    "pause_playback": VoiceIntent.PAUSE,
    "stop": VoiceIntent.STOP,
    "end": VoiceIntent.STOP,
    "end_session": VoiceIntent.STOP,
    "stop_session": VoiceIntent.STOP,
    "stop_playback": VoiceIntent.STOP,
    "next_story": VoiceIntent.NEXT_STORY,
    "next": VoiceIntent.NEXT_STORY,
    "skip": VoiceIntent.NEXT_STORY,
    "new_story": VoiceIntent.NEXT_STORY,
    "change_story": VoiceIntent.NEXT_STORY,
    "switch_story": VoiceIntent.NEXT_STORY,
    "another_story": VoiceIntent.NEXT_STORY,
    "previous_chunk": VoiceIntent.PREVIOUS_CHUNK,
    "previous": VoiceIntent.PREVIOUS_CHUNK,
    "back": VoiceIntent.PREVIOUS_CHUNK,
    "repeat": VoiceIntent.REPEAT,
    "replay": VoiceIntent.REPEAT,
    "shorter": VoiceIntent.SHORTER,
    "set_timer": VoiceIntent.SHORTER,
    "shorten_timer": VoiceIntent.SHORTER,
    "longer": VoiceIntent.LONGER,
    "extend": VoiceIntent.LONGER,
    "extend_timer": VoiceIntent.LONGER,
    "add_time": VoiceIntent.LONGER,
    "calmer": VoiceIntent.CALMER,
    "softer": VoiceIntent.CALMER,
    "whisper": VoiceIntent.CALMER,
    "deep_sleep": VoiceIntent.CALMER,
    "make_calmer": VoiceIntent.CALMER,
    "calmer_voice": VoiceIntent.CALMER,
    "sleep_mode": VoiceIntent.CALMER,
    "help_sleep": VoiceIntent.CALMER,
    "slower": VoiceIntent.SLOWER,
    "slow_down": VoiceIntent.SLOWER,
    "faster": VoiceIntent.FASTER,
    "speed_up": VoiceIntent.FASTER,
    "change_language": VoiceIntent.CHANGE_LANGUAGE,
    "switch_language": VoiceIntent.CHANGE_LANGUAGE,
    "set_language": VoiceIntent.CHANGE_LANGUAGE,
    "language": VoiceIntent.CHANGE_LANGUAGE,
    "change_topic": VoiceIntent.CHANGE_TOPIC,
    "topic": VoiceIntent.CHANGE_TOPIC,
    "play_story": VoiceIntent.CHANGE_TOPIC,
    "generate_story": VoiceIntent.CHANGE_TOPIC,
    "tell_story": VoiceIntent.CHANGE_TOPIC,
    "unknown": VoiceIntent.UNKNOWN,
}

_STOP_PHRASES = (
    "stop everything",
    "stop it",
    "stop playing",
    "end session",
    "turn off",
    "good night stop",
    "goodnight",
    "good night",
    "band karo",
    "band kar",
    "sab band",
    "बंद करो",
    "सब बंद",
    "सत्र बंद",
    "बंद कर दो",
    "स्टॉप",
)
_STOP_EXACT = {"stop", "close", "quit", "exit", "band", "बंद", "रुको"}

_PAUSE_PHRASES = (
    "pause it",
    "hold on",
    "wait a moment",
    "पॉज़",
    "पॉज",
    "थोड़ा रुको",
    "रुक जाओ",
    "रुको थोड़ा",
)
_PAUSE_EXACT = {"pause", "wait", "hold"}

_START_PHRASES = (
    "start my night",
    "start session",
    "continue playing",
    "keep playing",
    "shuru karo",
    "shuru kar",
    "शुरू करो",
    "रात शुरू",
    "चलाओ",
    "फिर से चलाओ",
)
_START_EXACT = {"start", "play", "resume", "continue", "shuru", "chala", "chalao", "प्ले"}

_REPEAT_PHRASES = (
    "repeat that",
    "repeat it",
    "say that again",
    "say again",
    "one more time",
    "fir se",
    "phir se",
    "दोहराओ",
    "फिर से सुनाओ",
    "फिर से बोलो",
    "फिर से",
    "रिपीट",
)
_REPEAT_EXACT = {"repeat", "replay", "again"}

_NEXT_PHRASES = (
    "next story",
    "next one",
    "another story",
    "play the next story",
    "play next",
    "play another",
    "different story",
    "change story",
    "change the story",
    "something else",
    "new story",
    "skip this",
    "agli kahani",
    "dusri kahani",
    "doosri kahani",
    "अगली कहानी",
    "दूसरी कहानी",
    "आगे बढ़ो",
    "नेक्स्ट स्टोरी",
)
_NEXT_EXACT = {"next", "skip", "change", "agli", "agla", "अगला", "नेक्स्ट"}

_PREVIOUS_PHRASES = (
    "previous part",
    "go back",
    "last part",
    "वापस जाओ",
    "पिछला",
    "पिछली",
)
_PREVIOUS_EXACT = {"previous", "back", "pichla", "pichli"}

_CALMER_PHRASES = (
    "make it calmer",
    "make it calm",
    "calm voice",
    "sleepy voice",
    "soft voice",
    "low voice",
    "more peaceful",
    "deep sleep",
    "help me sleep",
    "make me sleep",
    "i cant sleep",
    "i can't sleep",
    "make it karma",
    "make it kama",
    "shant karo",
    "dhimi awaz",
    "और शांत",
    "शांत करो",
    "धीमी आवाज़",
    "धीमी आवाज",
    "गहरी नींद",
    "मेक इट कामर",
)
_CALMER_EXACT = {
    "calm", "calmer", "soft", "softer", "quiet", "quieter",
    "whisper", "sleepy", "sleepier", "lullaby", "shant", "कॉम", "कामर",
}

_SLOWER_PHRASES = (
    "slow down",
    "slow it down",
    "speak slower",
    "little slower",
    "too fast",
    "धीरे बोलो",
    "और धीरे",
    "स्लोअर",
)
_SLOWER_EXACT = {"slow", "slower", "dhire", "dheere", "dhima", "धीमा", "स्लो"}

_FASTER_PHRASES = (
    "speed up",
    "speak faster",
    "little faster",
    "too slow",
    "fast karo",
    "तेज़ करो",
    "तेज करो",
    "जल्दी बोलो",
)
_FASTER_EXACT = {"fast", "faster", "tez", "फास्ट"}

_HINDI_LANG_PHRASES = (
    "switch to hindi",
    "change to hindi",
    "in hindi",
    "speak hindi",
    "speak in hindi",
    "hindi me",
    "hindi mein",
    "hindi please",
    "हिन्दी में",
    "हिंदी में",
    "हिन्दी",
    "हिंदी",
)
_ENGLISH_LANG_PHRASES = (
    "switch to english",
    "change to english",
    "in english",
    "speak english",
    "speak in english",
    "english me",
    "english mein",
    "english please",
    "अंग्रेजी में",
    "अंग्रेज़ी में",
    "इंग्लिश में",
)

_EN_TOPIC_PATTERNS = (
    re.compile(r"(?:tell me|play|read|give me|i want|can you tell|talk about)\s+(.+)", re.IGNORECASE),
    re.compile(r"(?:story|something)\s+(?:about|on)\s+(.+)", re.IGNORECASE),
    re.compile(r"switch\s+topic\s+to\s+(.+)", re.IGNORECASE),
)
_HI_TOPIC_PATTERNS = (
    re.compile(r"(.+?)\s+(?:की|पर)\s+कहानी"),
    re.compile(r"(.+?)\s+के\s+बारे\s+में"),
    re.compile(r"(.+?)\s+सुनाओ"),
    re.compile(r"(.+?)\s+(?:ki|par)\s+kahani", re.IGNORECASE),
    re.compile(r"(.+?)\s+ke\s+baare\s+mein", re.IGNORECASE),
    re.compile(r"(.+?)\s+sunao", re.IGNORECASE),
)
_GENERIC_STORY_PHRASES = ("koi kahani", "ek kahani", "kahani sunao", "कोई कहानी", "एक कहानी")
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
    original = re.sub(r"[.!?।,]+$", "", raw.strip()).strip()
    cleaned = original
    filler_pattern = re.compile(
        r"^(?:about|on|of|a|an|the|some|me|please|calm|bedtime|sleep|story|stories|something|hindi|english)\s+",
        re.IGNORECASE,
    )
    while True:
        updated = filler_pattern.sub("", cleaned).strip()
        if updated == cleaned:
            break
        cleaned = updated
    return (cleaned or original)[:120]


def _detect_language_hint(compact: str) -> str | None:
    if any(p in compact for p in _HINDI_LANG_PHRASES) or "hindi" in compact.split():
        return "hi"
    if any(p in compact for p in _ENGLISH_LANG_PHRASES) or "english" in compact.split():
        return "en"
    return None


def route_rule_based(transcript: str) -> RuleMatch | None:
    """Fast deterministic router for English, Indian English, Hinglish, and Hindi commands."""
    raw = transcript.strip()
    lowered = raw.lower()
    compact = re.sub(r"[.!?,।॥'\"]+", " ", lowered).strip()
    compact = re.sub(r"\s+", " ", compact)
    words = compact.split()

    if any(p in compact for p in _STOP_PHRASES) or compact in _STOP_EXACT:
        return RuleMatch(VoiceIntent.STOP, {}, 0.98)

    if any(p in compact for p in _PAUSE_PHRASES) or compact in _PAUSE_EXACT:
        return RuleMatch(VoiceIntent.PAUSE, {}, 0.95)

    lang_hint = _detect_language_hint(compact)
    if lang_hint and len(words) <= 5 and "about" not in compact and "की कहानी" not in raw:
        # Check if user combined language + topic (e.g., "hindi mystery story")
        non_lang_cat = _match_category(
            re.sub(r"\b(hindi|english|switch|to|in|speak|change|please|me|mein)\b", " ", compact).strip()
        )
        if non_lang_cat and non_lang_cat != "fiction_and_storytelling":
            return RuleMatch(
                VoiceIntent.CHANGE_TOPIC,
                {"category": non_lang_cat, "topic": non_lang_cat.replace("_", " "), "language_code": lang_hint},
                0.92,
            )
        return RuleMatch(VoiceIntent.CHANGE_LANGUAGE, {"language_code": lang_hint}, 0.96)

    if any(p in compact for p in _REPEAT_PHRASES) or compact in _REPEAT_EXACT:
        return RuleMatch(VoiceIntent.REPEAT, {}, 0.96)

    if any(p in compact for p in _NEXT_PHRASES) or compact in _NEXT_EXACT:
        return RuleMatch(VoiceIntent.NEXT_STORY, {}, 0.95)

    if any(p in compact for p in _PREVIOUS_PHRASES) or compact in _PREVIOUS_EXACT:
        return RuleMatch(VoiceIntent.PREVIOUS_CHUNK, {}, 0.95)

    if any(p in compact for p in _CALMER_PHRASES) or compact in _CALMER_EXACT:
        return RuleMatch(VoiceIntent.CALMER, {}, 0.94)

    if any(p in compact for p in _SLOWER_PHRASES) or compact in _SLOWER_EXACT:
        return RuleMatch(VoiceIntent.SLOWER, {}, 0.94)

    if any(p in compact for p in _FASTER_PHRASES) or compact in _FASTER_EXACT:
        return RuleMatch(VoiceIntent.FASTER, {}, 0.93)

    if any(p in compact for p in _START_PHRASES) or compact in _START_EXACT:
        return RuleMatch(VoiceIntent.START_NIGHT, {}, 0.96)

    add_match = _ADD_MIN_PATTERN.search(compact)
    if add_match:
        minutes = _clamp_int(int(add_match.group(1)), 5, 60)
        return RuleMatch(VoiceIntent.LONGER, {"add_minutes": minutes}, 0.93)
    if any(p in compact for p in ("make it longer", "longer", "more time", "extend", "बढ़ाओ", "badhao", "और देर")):
        return RuleMatch(VoiceIntent.LONGER, {"add_minutes": 15}, 0.91)

    if any(p in compact for p in ("make it shorter", "shorter", "less time", "shorten", "छोटा करो", "कम करो", "kam karo", "chota karo")):
        set_match = _SET_MIN_PATTERN.search(compact)
        params: dict[str, Any] = {}
        if set_match:
            params["duration_minutes"] = _clamp_int(int(set_match.group(1)), 5, 240)
        return RuleMatch(VoiceIntent.SHORTER, params, 0.92)

    set_match = _SET_MIN_PATTERN.search(compact)
    if set_match:
        minutes = _clamp_int(int(set_match.group(1)), 5, 240)
        return RuleMatch(VoiceIntent.SHORTER, {"duration_minutes": minutes}, 0.92)

    # Generic Hindi/Hinglish story requests ("koi kahani sunao")
    if any(p in compact for p in _GENERIC_STORY_PHRASES):
        return RuleMatch(VoiceIntent.NEXT_STORY, {}, 0.91)

    # Topic / category changes (English + Hinglish + Hindi)
    for pattern in (*_HI_TOPIC_PATTERNS, *_EN_TOPIC_PATTERNS):
        match = pattern.search(raw)
        if match:
            extracted = _clean_topic(match.group(1))
            if extracted:
                category = _match_category(raw) or _match_category(extracted)
                params = {"topic": extracted}
                if category:
                    params["category"] = category
                if lang_hint:
                    params["language_code"] = lang_hint
                return RuleMatch(VoiceIntent.CHANGE_TOPIC, params, 0.90)

    # Short standalone topic utterance (e.g. "space", "mystery", "rain sounds", "मिस्ट्री")
    if len(words) <= 3:
        standalone_cat = _match_category(compact)
        if standalone_cat:
            params = {"category": standalone_cat, "topic": standalone_cat.replace("_", " ")}
            if lang_hint:
                params["language_code"] = lang_hint
            return RuleMatch(VoiceIntent.CHANGE_TOPIC, params, 0.88)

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
