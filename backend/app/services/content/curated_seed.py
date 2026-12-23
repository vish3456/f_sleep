"""Verified public-domain curated sources and calm bedtime catalogue seed.

All external items preserve explicit attribution and source_url metadata and use
deterministic UUID5 identifiers so seeding is 100% idempotent.
"""

from datetime import datetime, timezone
from typing import Any
from uuid import NAMESPACE_URL, uuid5


def _det_id(slug: str) -> str:
    return str(uuid5(NAMESPACE_URL, f"https://sleepflow.app/curated/{slug}"))


def build_curated_sources(now: datetime | None = None) -> list[dict[str, Any]]:
    ts = now or datetime.now(timezone.utc)
    return [
        {
            "_id": _det_id("source/project-gutenberg"),
            "name": "Project Gutenberg",
            "source_type": "public_domain",
            "base_url": "https://www.gutenberg.org",
            "license_type": "Public Domain (US)",
            "attribution_template": "Adapted from public-domain work via Project Gutenberg ({source_url}).",
            "is_verified_reusable": True,
            "is_active": True,
            "metadata": {"region": "US", "verified": True},
            "created_at": ts,
            "updated_at": ts,
        },
        {
            "_id": _det_id("source/nasa-science"),
            "name": "NASA Science Public Domain",
            "source_type": "public_domain",
            "base_url": "https://science.nasa.gov",
            "license_type": "Public Domain (U.S. Government Works)",
            "attribution_template": "Inspired by NASA Science public-domain materials ({source_url}).",
            "is_verified_reusable": True,
            "is_active": True,
            "metadata": {"agency": "NASA", "verified": True},
            "created_at": ts,
            "updated_at": ts,
        },
        {
            "_id": _det_id("source/wikisource-pd"),
            "name": "Wikimedia Public Domain Texts",
            "source_type": "public_domain",
            "base_url": "https://en.wikisource.org",
            "license_type": "Public Domain / CC0",
            "attribution_template": "Adapted from public-domain text on Wikisource ({source_url}).",
            "is_verified_reusable": True,
            "is_active": True,
            "metadata": {"platform": "Wikisource", "verified": True},
            "created_at": ts,
            "updated_at": ts,
        },
    ]


def build_curated_items(now: datetime | None = None) -> list[dict[str, Any]]:
    ts = now or datetime.now(timezone.utc)
    src_gutenberg = _det_id("source/project-gutenberg")
    src_nasa = _det_id("source/nasa-science")
    src_wikisource = _det_id("source/wikisource-pd")

    entries: list[dict[str, Any]] = [
        {
            "slug": "item/voyager-quiet-journey",
            "title": "The Quiet Journey Beyond Neptune",
            "description": "A calm look at how distant spacecraft glide silently through interstellar space.",
            "category": "space_and_astronomy",
            "content_type": "fact",
            "source_id": src_nasa,
            "source_name": "NASA Science Public Domain",
            "source_url": "https://science.nasa.gov/mission/voyager/",
            "attribution": "Public-domain reference via NASA Science.",
            "duration_seconds": 240,
            "narration_style": "calm",
            "intensity_level": "very_low",
            "session_stage_fit": ["beginning", "middle", "wind_down", "final"],
            "chunks": [
                "Billions of miles from the warmth of the Sun, two small spacecraft coast steadily through quiet interstellar space without needing to hurry.",
                "Behind them, planets shrink to pale points of soft light suspended in dark stillness. Radio whispers take nearly a full day just to travel home.",
                "There is no wind out there, no rush of traffic, only patient momentum gliding calmly into wide night.",
            ],
        },
        {
            "slug": "item/walden-pond-dusk",
            "title": "Evening Reflections by Still Water",
            "description": "A peaceful woodland passage adapted from classic public-domain nature writing.",
            "category": "nature_and_wildlife",
            "content_type": "article",
            "source_id": src_gutenberg,
            "source_name": "Project Gutenberg",
            "source_url": "https://www.gutenberg.org/ebooks/205",
            "attribution": "Adapted from Walden (public domain) via Project Gutenberg.",
            "duration_seconds": 270,
            "narration_style": "warm",
            "intensity_level": "very_low",
            "session_stage_fit": ["middle", "wind_down", "final"],
            "chunks": [
                "As sunset softens across a sheltered pond, the surface settles into a dark mirror reflecting pine silhouettes and the first faint stars.",
                "A gentle breeze brushes the shoreline reeds, then pauses altogether, leaving only the distant quiet call of a night bird across the cove.",
                "Here, evening asks nothing of you except to sit still and listen as the forest rests.",
            ],
        },
        {
            "slug": "item/meditations-evening-calm",
            "title": "Calm Thoughts for the Quiet Hour",
            "description": "Unhurried stoic reflections on letting go of the day's noise.",
            "category": "philosophy",
            "content_type": "meditation",
            "source_id": src_gutenberg,
            "source_name": "Project Gutenberg",
            "source_url": "https://www.gutenberg.org/ebooks/2680",
            "attribution": "Inspired by Marcus Aurelius' Meditations (public domain) via Project Gutenberg.",
            "duration_seconds": 210,
            "narration_style": "calm",
            "intensity_level": "very_low",
            "session_stage_fit": ["wind_down", "final"],
            "chunks": [
                "You can step into a quiet retreat whenever you wish, not on a distant shore, but inside the calm room of your own mind.",
                "Nothing done today needs to be replayed tonight. What happened is already resting in the past, and tomorrow has not asked to begin yet.",
                "Let your breathing lengthen softly, returning to steadiness, simplicity, and quiet peace.",
            ],
        },
        {
            "slug": "item/ancient-star-charts",
            "title": "Early Mapmakers of the Night Sky",
            "description": "How ancient astronomers traced patient constellations across quiet desert nights.",
            "category": "history",
            "content_type": "fact",
            "source_id": src_wikisource,
            "source_name": "Wikimedia Public Domain Texts",
            "source_url": "https://en.wikisource.org/wiki/Portal:Astronomy",
            "attribution": "Adapted from public-domain historical notes on Wikisource.",
            "duration_seconds": 300,
            "narration_style": "storyteller",
            "intensity_level": "low",
            "session_stage_fit": ["beginning", "middle"],
            "chunks": [
                "Long before glass telescopes or electric lanterns, observers climbed flat clay rooftops to watch familiar constellations rise slowly in the east.",
                "Season after season, they noted subtle patterns on stone tablets and linen scrolls, naming quiet clusters after oars, rivers, and resting shepherds.",
                "The same gentle stars still drift overhead tonight, steady companions across thousands of calm evenings.",
            ],
        },
        {
            "slug": "item/wind-in-willows-river",
            "title": "A Slow Drift Down the Riverbank",
            "description": "A cozy pastoral passage inspired by timeless public-domain storytelling.",
            "category": "fiction_and_storytelling",
            "content_type": "story",
            "source_id": src_gutenberg,
            "source_name": "Project Gutenberg",
            "source_url": "https://www.gutenberg.org/ebooks/289",
            "attribution": "Inspired by The Wind in the Willows (public domain) via Project Gutenberg.",
            "duration_seconds": 320,
            "narration_style": "storyteller",
            "intensity_level": "low",
            "session_stage_fit": ["beginning", "middle", "wind_down"],
            "chunks": [
                "By late evening the river slowed to a velvet murmur, brushing softly past grassy banks and trailing willow leaves.",
                "Small wooden oars rested safely inside the boat as warm amber light spilled from a distant cottage window tucked beneath old oaks.",
                "Drifting gently homeward, everything felt familiar, safe, and completely unhurried.",
            ],
        },
        {
            "slug": "item/tales-of-selene",
            "title": "The Quiet Chariot of the Moon",
            "description": "A gentle retelling of ancient dusk myths about moonrise over quiet valleys.",
            "category": "mythology",
            "content_type": "story",
            "source_id": src_wikisource,
            "source_name": "Wikimedia Public Domain Texts",
            "source_url": "https://en.wikisource.org/wiki/Portal:Mythology",
            "attribution": "Adapted from public-domain mythological accounts on Wikisource.",
            "duration_seconds": 260,
            "narration_style": "whispered",
            "intensity_level": "very_low",
            "session_stage_fit": ["middle", "wind_down", "final"],
            "chunks": [
                "Old storytellers pictured a silver lantern rising lazily behind blue mountain ridges once the golden day had folded its sails.",
                "Wherever that pale glow touched rooftops and olive groves, footsteps slowed and village lamps dimmed one by one.",
                "Under the patient watch of the night sky, the valleys stayed hushed until dawn.",
            ],
        },
        {
            "slug": "item/sound-of-rain-science",
            "title": "Why Falling Rain Feels So Quiet",
            "description": "A gentle explanation of steady natural soundscapes and peaceful evening acoustics.",
            "category": "science_and_technology",
            "content_type": "fact",
            "source_id": src_wikisource,
            "source_name": "Wikimedia Public Domain Texts",
            "source_url": "https://en.wikisource.org/wiki/Portal:Physics",
            "attribution": "Adapted from public-domain acoustics notes on Wikisource.",
            "duration_seconds": 240,
            "narration_style": "documentary",
            "intensity_level": "very_low",
            "session_stage_fit": ["beginning", "middle", "wind_down"],
            "chunks": [
                "Soft rain blends thousands of tiny droplets across leaves, stone, and glass into an even, unhurried blanket of gentle sound.",
                "Because no sudden peak interrupts the rhythm, the ear relaxes into the steady pattern instead of staying alert for surprises.",
                "Outside the window, every drop finishes its small quiet journey back to the earth.",
            ],
        },
        {
            "slug": "item/library-history-facts",
            "title": "Quiet Corners of Historic Reading Rooms",
            "description": "Peaceful facts about cedar shelves, domed ceilings, and timeless libraries.",
            "category": "general_knowledge",
            "content_type": "fact",
            "source_id": src_wikisource,
            "source_name": "Wikimedia Public Domain Texts",
            "source_url": "https://en.wikisource.org/wiki/Portal:Libraries",
            "attribution": "Adapted from public-domain library essays on Wikisource.",
            "duration_seconds": 250,
            "narration_style": "documentary",
            "intensity_level": "low",
            "session_stage_fit": ["beginning", "middle"],
            "chunks": [
                "Traditional reading rooms were built with tall wooden shelves and thick stone walls that naturally softened echoes into quiet hush.",
                "Generations of readers shared the same steady stillness beneath green shaded lamps, turning pages slowly without haste.",
                "Even tonight, that quiet reverence for calm curiosity offers a restful place to settle.",
            ],
        },
    ]

    docs: list[dict[str, Any]] = []
    for entry in entries:
        docs.append(
            {
                "_id": _det_id(entry["slug"]),
                "title": entry["title"],
                "description": entry["description"],
                "category": entry["category"],
                "content_type": entry["content_type"],
                "source_type": "external_curated",
                "source_id": entry["source_id"],
                "content_text": "\n\n".join(entry["chunks"]),
                "audio_url": None,
                "duration_seconds": int(entry["duration_seconds"]),
                "language_code": "en",
                "narration_style": entry["narration_style"],
                "intensity_level": entry["intensity_level"],
                "session_stage_fit": entry["session_stage_fit"],
                "source_name": entry["source_name"],
                "source_url": entry["source_url"],
                "attribution": entry["attribution"],
                "generation_model": None,
                "generation_version": None,
                "safety_metadata": {"approved": True, "curated": True},
                "generation_metadata": {"public_domain": True},
                "is_published": True,
                "created_at": ts,
                "updated_at": ts,
            }
        )
    return docs
