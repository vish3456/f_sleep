"""Deterministic bilingual (EN/HI) bedtime storyboard director."""

import re

from app.services.video.provider import (
    StoryVideoSceneDraft,
    VideoAtmosphere,
    VideoMotionStyle,
)

# Midnight Minimal low-glare 3-stop nocturnal hex palettes (dark sky, mid haze, soft accent).
_ATMOSPHERE_PALETTES: dict[VideoAtmosphere, tuple[str, str, str]] = {
    VideoAtmosphere.STARFIELD: ("#070A16", "#141B38", "#C4BCFF"),
    VideoAtmosphere.COSMIC_NEBULA: ("#090818", "#23194A", "#9B8CFF"),
    VideoAtmosphere.OCEAN_DRIFT: ("#06101C", "#102840", "#7AA6D6"),
    VideoAtmosphere.FOREST_MIST: ("#071214", "#152B2B", "#7FA8A0"),
    VideoAtmosphere.LANTERN_RAIN: ("#0B0C1A", "#1E1F3B", "#D9B98C"),
    VideoAtmosphere.AURORA_VEIL: ("#060D18", "#13293A", "#8AC9C3"),
    VideoAtmosphere.DESERT_DUSK: ("#0E0A18", "#2B1E38", "#C99BB0"),
    VideoAtmosphere.TEMPLE_MOON: ("#0A0B1C", "#1D1D3E", "#CFC5F7"),
}

_ATMOSPHERE_MOTION: dict[VideoAtmosphere, VideoMotionStyle] = {
    VideoAtmosphere.STARFIELD: VideoMotionStyle.DRIFTING_STARS,
    VideoAtmosphere.COSMIC_NEBULA: VideoMotionStyle.BREATHING_PULSE,
    VideoAtmosphere.OCEAN_DRIFT: VideoMotionStyle.SLOW_DRIFT,
    VideoAtmosphere.FOREST_MIST: VideoMotionStyle.GENTLE_PAN,
    VideoAtmosphere.LANTERN_RAIN: VideoMotionStyle.FALLING_RAIN,
    VideoAtmosphere.AURORA_VEIL: VideoMotionStyle.BREATHING_PULSE,
    VideoAtmosphere.DESERT_DUSK: VideoMotionStyle.GENTLE_PAN,
    VideoAtmosphere.TEMPLE_MOON: VideoMotionStyle.DRIFTING_STARS,
}

_ATMOSPHERE_KEYWORDS: list[tuple[VideoAtmosphere, tuple[str, ...]]] = [
    (
        VideoAtmosphere.COSMIC_NEBULA,
        ("nebula", "galaxy", "saturn", "cosmos", "universe", "voyager", "orbit", "आकाशगंगा", "नेब्युला", "ग्रह"),
    ),
    (
        VideoAtmosphere.STARFIELD,
        ("star", "astronomy", "constellation", "night sky", "moonlight", "तारे", "नक्षत्र", "अंतरिक्ष", "चाँद"),
    ),
    (
        VideoAtmosphere.OCEAN_DRIFT,
        ("ocean", "sea", "wave", "river", "harbor", "boat", "lake", "pond", "water", "tide", "समुद्र", "नदी", "झील", "नाव", "लहर"),
    ),
    (
        VideoAtmosphere.LANTERN_RAIN,
        ("rain", "drizzle", "lantern", "window", "tea", "bookshop", "bakery", "train", "misty street", "बारिश", "लालटेन", "वर्षा", "चाय"),
    ),
    (
        VideoAtmosphere.FOREST_MIST,
        ("forest", "pine", "tree", "meadow", "garden", "moss", "owl", "wildlife", "mountain", "valley", "जंगल", "वन", "पेड़", "पर्वत", "पक्षी"),
    ),
    (
        VideoAtmosphere.AURORA_VEIL,
        ("aurora", "northern", "glacier", "ice", "polar", "snow", "arctic", "बर्फ", "हिम", "ध्रुव"),
    ),
    (
        VideoAtmosphere.DESERT_DUSK,
        ("desert", "dune", "silk road", "caravan", "oasis", "canyon", "sand", "dusk", "रेगिस्तान", "रेत", "संध्या"),
    ),
    (
        VideoAtmosphere.TEMPLE_MOON,
        ("temple", "ancient", "library", "myth", "folklore", "marble", "courtyard", "shrine", "मंदिर", "प्राचीन", "पौराणिक", "इतिहास"),
    ),
]

_CATEGORY_DEFAULTS: dict[str, VideoAtmosphere] = {
    "space_and_astronomy": VideoAtmosphere.COSMIC_NEBULA,
    "science_and_technology": VideoAtmosphere.STARFIELD,
    "history": VideoAtmosphere.TEMPLE_MOON,
    "mystery": VideoAtmosphere.LANTERN_RAIN,
    "psychology": VideoAtmosphere.AURORA_VEIL,
    "philosophy": VideoAtmosphere.STARFIELD,
    "mythology": VideoAtmosphere.TEMPLE_MOON,
    "fiction_and_storytelling": VideoAtmosphere.LANTERN_RAIN,
    "general_knowledge": VideoAtmosphere.AURORA_VEIL,
    "nature_and_wildlife": VideoAtmosphere.FOREST_MIST,
    "educational_podcasts": VideoAtmosphere.OCEAN_DRIFT,
}

_SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?।])\s+")
_SPACE_RE = re.compile(r"\s+")

_SCENE_TITLE_EN: dict[VideoAtmosphere, str] = {
    VideoAtmosphere.STARFIELD: "Quiet Starfield",
    VideoAtmosphere.COSMIC_NEBULA: "Velvet Nebula Drift",
    VideoAtmosphere.OCEAN_DRIFT: "Moonlit Ocean Drift",
    VideoAtmosphere.FOREST_MIST: "Misty Pine Canopy",
    VideoAtmosphere.LANTERN_RAIN: "Rain & Warm Lanterns",
    VideoAtmosphere.AURORA_VEIL: "Soft Aurora Veil",
    VideoAtmosphere.DESERT_DUSK: "Still Desert Dusk",
    VideoAtmosphere.TEMPLE_MOON: "Courtyard Under Moonlight",
}

_SCENE_TITLE_HI: dict[VideoAtmosphere, str] = {
    VideoAtmosphere.STARFIELD: "शांत तारों भरा आकाश",
    VideoAtmosphere.COSMIC_NEBULA: "नीहारिका की धीमी सैर",
    VideoAtmosphere.OCEAN_DRIFT: "चाँदनी में शांत सागर",
    VideoAtmosphere.FOREST_MIST: "कोहरे में डूबा देवदार वन",
    VideoAtmosphere.LANTERN_RAIN: "धीमी बारिश और लालटेन",
    VideoAtmosphere.AURORA_VEIL: "कोमल अरोरा की आभा",
    VideoAtmosphere.DESERT_DUSK: "रेगिस्तान की शांत संध्या",
    VideoAtmosphere.TEMPLE_MOON: "चाँदनी में प्राचीन प्रांगण",
}


def _clean_caption(chunk_text: str, *, max_len: int = 110) -> str:
    collapsed = _SPACE_RE.sub(" ", chunk_text.strip())
    if not collapsed:
        return ""
    first = _SENTENCE_SPLIT_RE.split(collapsed)[0].strip()
    candidate = first if first else collapsed
    if len(candidate) <= max_len:
        return candidate
    cut = candidate[: max_len - 1].rsplit(" ", 1)[0].strip()
    return f"{cut}…" if cut else f"{candidate[: max_len - 1]}…"


def _detect_atmosphere(text: str, category: str) -> VideoAtmosphere:
    lowered = text.lower()
    best: VideoAtmosphere | None = None
    best_hits = 0
    for atmosphere, keywords in _ATMOSPHERE_KEYWORDS:
        hits = sum(1 for kw in keywords if kw in lowered)
        if hits > best_hits:
            best_hits = hits
            best = atmosphere
    if best is not None:
        return best
    return _CATEGORY_DEFAULTS.get(category.strip().lower(), VideoAtmosphere.STARFIELD)


def build_story_scenes(
    *,
    title: str,
    category: str,
    language_code: str,
    chunk_texts: list[str],
    total_duration_seconds: int,
) -> list[StoryVideoSceneDraft]:
    """Generate chapter-synced Midnight Minimal visual scenes for any EN/HI story."""
    safe_chunks = [c.strip() for c in chunk_texts if c and c.strip()]
    if not safe_chunks:
        safe_chunks = [title.strip() or "Peaceful bedtime night sky."]

    per_scene_s = max(12, int(round(max(60, total_duration_seconds) / len(safe_chunks))))
    is_hindi = (language_code or "en").lower().startswith("hi")
    scenes: list[StoryVideoSceneDraft] = []

    for idx, chunk in enumerate(safe_chunks):
        atmosphere = _detect_atmosphere(f"{title if idx == 0 else ''} {chunk}", category)
        palette = _ATMOSPHERE_PALETTES[atmosphere]
        motion = _ATMOSPHERE_MOTION[atmosphere]
        scene_title = (
            _SCENE_TITLE_HI[atmosphere] if is_hindi else _SCENE_TITLE_EN[atmosphere]
        )
        caption = _clean_caption(chunk) or scene_title
        visual_prompt = (
            f"Slow, calm, ultra-low-glare nocturnal cinematic shot of {_SCENE_TITLE_EN[atmosphere].lower()}. "
            f"Inspired by: '{caption}'. Deep navy palette ({palette[0]}, {palette[1]}, {palette[2]}), "
            f"motion: {motion.value.replace('_', ' ')}. Peaceful bedtime ambiance, no harsh flashes, "
            "no text overlays, gentle seamless loop."
        )
        scenes.append(
            StoryVideoSceneDraft(
                chunk_index=idx,
                scene_title=scene_title,
                caption=caption,
                visual_prompt=visual_prompt,
                atmosphere=atmosphere,
                palette=palette,
                motion_style=motion,
                duration_seconds=per_scene_s,
            )
        )
    return scenes
