from typing import Any

from app.services.ai.provider import (
    AIProvider,
    ContentGenerationRequest,
    GeneratedContentDraft,
)

# Three distinct original calm story templates per category so consecutive
# "Another story" requests always deliver fresh narratives even without an LLM key.
_CATEGORY_VARIANTS: dict[str, list[tuple[str, str, str, str]]] = {
    "science_and_technology": [
        (
            "The Quiet Mechanics of Light",
            "Across quiet observatories and glass laboratories, small measurements unfold slowly.",
            "Every photon travels patiently from distant lenses to calm recording instruments.",
            "The instruments keep a steady hum as the evening laboratory dims into rest.",
        ),
        (
            "Clockwork Under the Stars",
            "In a high alpine station, brass pendulums swing with unhurried precision beneath clear skies.",
            "Gear teeth meet without friction, counting quiet seconds across a sleeping valley.",
            "Time softens into a steady rhythm, carrying no urgency toward dawn.",
        ),
        (
            "Signals Across the Quiet Ocean",
            "Far below the surface waves, slender glass cables carry faint pulses of soft light.",
            "While continents rest on either side, tiny relays pass each whisper patiently through the deep.",
            "All that remains above is dark water rocking slowly under pale moonlight.",
        ),
    ],
    "history": [
        (
            "Lanterns of the Ancient Harbor",
            "Along stone quays where wooden merchant vessels once rested, evening settled without hurry.",
            "Archivists closed their cedar ledgers by warm oil lamps as the tide softened against the walls.",
            "By midnight, only the gentle creak of mooring ropes answered the quiet sea.",
        ),
        (
            "The Courtyard Mapmakers",
            "Beneath arched stone corridors, travelers dried parchment charts from distant coastal towns.",
            "Ink blended with rainwater into calm coastlines and gentle compass roses drawn by candlelight.",
            "The maps were rolled carefully inside wooden tubes to rest until sunrise.",
        ),
        (
            "Evening Tea on the Silk Road",
            "Inside a walled desert caravanserai, cool clay floors held the stillness left behind by dusk.",
            "Caravan bells fell quiet beside the fountain while warm cardamom tea steamed softly in small bowls.",
            "Stars gathered overhead above the silent courtyard arches.",
        ),
    ],
    "mystery": [
        (
            "The Observatory Ledger",
            "In a hillside library above a sleeping valley, a bookmark waited inside an atlas of tides.",
            "Each gentle clue led not to alarm, but to an old astronomer's forgotten note about twilight.",
            "Closing the atlas felt like tucking away a calm secret for tomorrow.",
        ),
        (
            "The Postcard From Mist Harbor",
            "Inside a brass desk drawer lay an unstamped postcard stamped only with a lighthouse sketch.",
            "A librarian traced the faint ink lines to a quiet cove painted a hundred autumns ago.",
            "Nothing needed solving tonight; the mystery rested peacefully beside the lamp.",
        ),
        (
            "Footprints by the Glass Conservatory",
            "After a soft evening rain, tiny bird tracks crossed the flagstones outside the warm greenhouse.",
            "Following them past potted ferns revealed a robin sheltering calmly beneath a cedar bench.",
            "The conservatory glass misted over as rain pattered quietly on the roof.",
        ),
    ],
    "space_and_astronomy": [
        (
            "Drift Between Quiet Constellations",
            "Far beyond the blue rim of Earth, rings of ice turn silently around amber giants.",
            "Starlight crosses vast calm distances, arriving as steady pinpoints in the midnight sky.",
            "Beneath that wide stillness, the horizon glows softly and invites deep rest.",
        ),
        (
            "Moons of Silver Frost",
            "Orbiting patiently in the outer dark, small icy moons trace slow circles of unbroken peace.",
            "Pale reflections ripple across ancient craters untouched by wind or hurried hours.",
            "Everything moves gently on orbits measured in quiet seasons.",
        ),
        (
            "The Telescope Dome at Midnight",
            "On a dry desert mesa, a white dome opens silently to greet a river of faint dust and stars.",
            "No footsteps echo across the gravel; only the cool night breeze passes the observatory rail.",
            "The sky stays wide, familiar, and endlessly serene.",
        ),
    ],
    "psychology": [
        (
            "Rooms of Quiet Attention",
            "The mind works like a gentle courtyard after sunset, setting down the errands of the day.",
            "As thoughts pass like slow clouds, attention softens toward ease and unhurried breathing.",
            "You can leave every open door gently latched until the morning light arrives.",
        ),
        (
            "Folding Up the Day",
            "Like neatly stacked linen on a cedar shelf, finished tasks wait quietly without calling out.",
            "Noticing what can rest now frees space for warmth, ease, and steady quiet.",
            "Nothing asks to be solved in the stillness of this hour.",
        ),
        (
            "Listening to the Pause Between Words",
            "Calm conversations have wide margins where silence holds half the comfort.",
            "Breathing out a little slower mirrors that quiet pause, softening tension from jaw to shoulders.",
            "Rest follows easily when effort steps aside.",
        ),
    ],
    "philosophy": [
        (
            "Evening by the Stone Garden",
            "Thinkers who walked beneath cypress trees learned that silence holds as much wisdom as speech.",
            "Nothing urgent remains to solve tonight; simple stillness is enough.",
            "Raked gravel curves around mossy stones beneath the patient dusk.",
        ),
        (
            "The Lantern on the Riverbank",
            "A single warm lantern reveals just enough of the path without asking to see the whole valley.",
            "Contentment grows when tonight is allowed to be simple, small, and unhurried.",
            "The river carries pale reflections smoothly past the reeds.",
        ),
        (
            "Notes From a Quiet Porch",
            "Watching clouds rearrange themselves reminds us that striving gently gives way to acceptance.",
            "Each moment settles into place on its own schedule without needing constant direction.",
            "Evening air cools softly across the wooden steps.",
        ),
    ],
    "mythology": [
        (
            "The Ferryman of Silver Clouds",
            "Old legends spoke of a gentle river crossing the dusk sky, carried by lanterns of pale mist.",
            "Travelers rested beneath embroidered constellations until morning gathered softly beyond the ridge.",
            "The wooden oar moved without a sound through starlit cloud.",
        ),
        (
            "The Weaver of Twilight Looms",
            "High above misty pines, storytellers imagined quiet looms spinning indigo threads from fading light.",
            "Each calm thread tucked another hillside gently beneath the blanket of night.",
            "Even the mountain streams hushed to listen.",
        ),
        (
            "The Owl Who Kept the Moon Key",
            "In ancient woodland tales, a snowy owl carried the silver key that dimmed the forest canopy.",
            "Wingbeats made no sound as branches cradled resting birds and mossy hollows grew warm.",
            "Soft moonlight pooled quietly on fallen leaves.",
        ),
    ],
    "fiction_and_storytelling": [
        (
            "The Bookshop at Midnight Tide",
            "A narrow wooden bookshop smelled of rain, cedar paper, and cooling chamomile tea.",
            "Raindrops traced slow lines down the bay window while the brass clock ticked unhurriedly.",
            "The reading lamp clicked softly down to amber as the harbor fell asleep.",
        ),
        (
            "The Sleeper Train Through Pine Country",
            "Warm curtains swayed beside a frosted window as distant village lights drifted softly behind.",
            "The rhythmic hush of rails over timber bridges carried travelers gently through misty valleys.",
            "Wool blankets stayed warm while pine silhouettes glided past.",
        ),
        (
            "The Bakery Before Dawn",
            "Inside a quiet stone lane, warm ovens waited softly while flour rested in wooden bowls.",
            "The baker listened to steady wind along the shutters, moving with calm familiar grace.",
            "Outside, cobblestones glistened gently beneath a soft lamp.",
        ),
    ],
    "general_knowledge": [
        (
            "Small Wonders of the Evening World",
            "Across the globe, owls glide without sound while tides answer the steady pull of the moon.",
            "Even the quietest corners of ordinary life carry patient, fascinating craft.",
            "Nature keeps its slow evening rhythms effortlessly through the dark.",
        ),
        (
            "How Clouds Hold the Sky",
            "Millions of tiny droplets float lazily on rising evening air, shaping castles of mist.",
            "As warmth leaves the meadows, high ribbons drift softly toward pale horizons.",
            "The atmosphere settles into cool equilibrium overnight.",
        ),
        (
            "The Quiet Art of Paper Making",
            "In mountain valleys, artisans once dipped linen screens slowly into cool clear spring water.",
            "Thin sheets dried flat between wool felts, keeping the scent of cedar and calm patience.",
            "Simple crafts remind us how restorative unhurried work can be.",
        ),
    ],
    "nature_and_wildlife": [
        (
            "Cedar Mist After Dusk",
            "Tall evergreens hold the cool scent of evening dew as forest trails grow hushed.",
            "A distant stream smooths river stones beneath a canopy of slow-moving leaves.",
            "Night settles softly over moss, fern, and sleeping pines.",
        ),
        (
            "Tide Pools Under Moonlight",
            "Along a sheltered rocky shore, calm pools reflect constellations like tiny dark mirrors.",
            "Cool sea air brushes past smooth pebbles as distant waves unroll gently and recede.",
            "The coastline breathes in slow, steady swells.",
        ),
        (
            "Fireflies Over the Clover Meadow",
            "Warm summer grass releases its sweet hay scent while soft lanterns drift between low reeds.",
            "No hurry lives in the meadow; light rises, fades, and rests in gentle intervals.",
            "A quiet breeze rocks the clover until midnight.",
        ),
    ],
    "educational_podcasts": [
        (
            "Notes From a Quiet Field Guide",
            "Take an unhurried walk through the craft of maps, compasses, and celestial navigation.",
            "Simple instruments and patient curiosity carried travelers gently beneath familiar stars.",
            "Good questions can rest gently overnight and greet morning refreshed.",
        ),
        (
            "How Bridges Listen to the Wind",
            "Engineers design long spans to bend slightly with evening breezes, turning force into calm sway.",
            "Every cable and stone arch shares weight cooperatively across still dark water.",
            "Quiet balance keeps the crossing steady through the night.",
        ),
        (
            "The Secret Life of Old Libraries",
            "Thick plaster walls hold steady humidity and soft acoustics built for unhurried reading.",
            "Rows of clothbound volumes absorb stray echoes, turning footsteps into gentle whispers.",
            "Knowledge rests patiently on cedar shelves until daylight.",
        ),
    ],
}


def _select_variant(
    category: str,
    exclude_titles: list[str],
    variation_index: int,
) -> tuple[str, tuple[str, str, str, str]]:
    excluded = {t.strip().lower() for t in exclude_titles if t.strip()}
    variants = _CATEGORY_VARIANTS.get(category) or _CATEGORY_VARIANTS["space_and_astronomy"]

    # First try unseen variants within the requested category, rotated by variation_index.
    for offset in range(len(variants)):
        candidate = variants[(variation_index + offset) % len(variants)]
        if candidate[0].lower() not in excluded:
            return category, candidate

    # If all variants in this category were heard, fall through to unseen variants elsewhere.
    other_categories = [key for key in _CATEGORY_VARIANTS if key != category]
    for cat_offset in range(len(other_categories)):
        other_cat = other_categories[(variation_index + cat_offset) % len(other_categories)]
        for candidate in _CATEGORY_VARIANTS[other_cat]:
            if candidate[0].lower() not in excluded:
                return other_cat, candidate

    # Final fallback if every single template title was excluded.
    return category, variants[variation_index % len(variants)]


class LocalCalmAIProvider(AIProvider):
    """Deterministic calm bedtime template provider used when no live LLM key is set."""

    @property
    def provider_name(self) -> str:
        return "local_template"

    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        selected_category, (base_title, opening, middle, closing) = _select_variant(
            request.category,
            request.exclude_titles,
            request.variation_index,
        )
        topic_clean = request.topic.strip()
        title = (
            f"{base_title}: {topic_clean.title()}"
            if topic_clean and topic_clean.lower() not in base_title.lower()
            else base_title
        )
        style = request.narration_style.value
        stage = request.session_stage.value

        chunks = [
            (
                f"Settle comfortably and let your shoulders soften. In a {style} evening tone, "
                f"tonight's reflection explores {topic_clean or selected_category.replace('_', ' ')}. "
                f"{opening}"
            ),
            (
                f"{middle} There is no need to hurry or hold onto every detail; let each sentence "
                f"drift past like warm lantern light across still water. During this "
                f"{stage.replace('_', ' ')} chapter of your night, notice how steady and unhurried "
                f"the quiet feels."
            ),
            f"{closing} Rest easily, letting tomorrow wait gently until morning.",
        ]

        if request.chunk_count >= 4:
            chunks.insert(
                2,
                "Take a slow, easy breath as the scene widens. Far above the rooftops, "
                "thin clouds glide softly across the horizon, carrying away the last noise of the day.",
            )

        body_text = "\n\n".join(chunks)
        return GeneratedContentDraft(
            title=title[:120],
            description=f"A calm {style} bedtime script inspired by {topic_clean or selected_category.replace('_', ' ')}.",
            body_text=body_text,
            chunks=chunks,
            category=selected_category,
            provider_name=self.provider_name,
            model_name="sleepflow-calm-template-v1",
            model_version="1.1.0",
            prompt_version="local-v2",
            input_tokens=0,
            output_tokens=len(body_text.split()),
            estimated_cost_usd=0.0,
            latency_ms=1,
            safety_metadata={"source": "local_template"},
        )

    async def classify_intent(self, transcript: str) -> dict[str, Any]:
        lowered = transcript.strip().lower()
        for keyword, intent in (
            ("stop", "stop"),
            ("pause", "pause"),
            ("next", "next"),
            ("repeat", "repeat"),
            ("shorter", "shorter"),
            ("calmer", "calmer"),
            ("slower", "slower"),
            ("start", "start"),
        ):
            if keyword in lowered:
                return {"intent": intent, "parameters": {}}
        return {"intent": "unknown", "parameters": {}}
