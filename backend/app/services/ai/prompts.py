from app.services.ai.provider import ContentGenerationRequest

PROMPT_VERSION = "v3"

_STAGE_GUIDANCE: dict[str, str] = {
    "beginning": "Gently engaging and curious, easy to settle into with vivid yet peaceful imagery.",
    "middle": "Immersive, unhurried, softly flowing narrative suitable for sustained listening.",
    "wind_down": "Extra calm, minimal tension, slower cadence, soothing sensory descriptions.",
    "final": "Very gentle, brief, quiet resolution that invites rest without introducing new plots.",
}

_STYLE_GUIDANCE: dict[str, str] = {
    "whispered": (
        "Deep Sleep / whispered lullaby tone: ultra-slow, soft, intimate cadence with warm "
        "gentle imagery, subtle rhythmic breathing cues, short flowing sentences with natural "
        "pauses, and zero tension — crafted to help the listener drift off effortlessly."
    ),
    "calm": (
        "Calm tone: deeply serene, unhurried, warm evening voice with soft sensory detail "
        "and a gentle, steady rhythm."
    ),
    "warm": (
        "Warm tone: comforting, reassuring, hearth-side bedside voice that feels safe, cozy, "
        "and unhurried."
    ),
    "storyteller": (
        "Storyteller tone: soft, meandering, painterly narrative with gentle pacing and zero "
        "sharp plot twists or cliffhangers."
    ),
    "documentary": (
        "Documentary tone: hushed, tranquil field-notes voice describing peaceful wonders "
        "slowly and softly."
    ),
}


def build_bedtime_story_prompt(request: ContentGenerationRequest) -> tuple[str, str]:
    """Return (system_instruction, user_prompt) requesting structured long-form JSON output."""
    stage_note = _STAGE_GUIDANCE.get(request.session_stage.value, _STAGE_GUIDANCE["beginning"])
    style_note = _STYLE_GUIDANCE.get(request.narration_style.value, _STYLE_GUIDANCE["calm"])
    chunk_count = max(3, min(10, request.chunk_count))
    words_total = max(900, min(2400, int((request.target_duration_seconds / 60.0) * 120)))
    words_per_chunk = max(150, words_total // chunk_count)

    if request.language_code == "hi":
        language_note = (
            "Write the ENTIRE JSON 'title', 'description', and every item in 'chunks' in pure, "
            "natural, soothing spoken Hindi using Devanagari script (हिन्दी). Use soft, warm, "
            "everyday bedtime Hindi (no Hinglish or English words, and avoid stiff textbook "
            "Sanskritized prose). Use gentle punctuation (।, commas, and occasional ...) to "
            "create slow, peaceful breathing pauses when read aloud. "
            "Each chunk MUST contain at least 7–10 flowing Hindi sentences (~160–240 Hindi words)."
        )
    else:
        language_note = (
            "Write in natural, unhurried English with gentle sentence cadence, soft vowel "
            "flow, and punctuation (periods, commas, occasional ellipses) that encourage calm "
            "breathing pauses when read aloud. "
            "Each chunk MUST contain at least 7–10 flowing sentences (~160–240 words)."
        )

    system_instruction = (
        "You are SleepFlow, a deeply calm bedtime companion narrator known for rich, long-form "
        "bedtime stories that give the listener plenty of unhurried time to drift off. "
        "Write original, low-stimulation, soothing spoken-word audio scripts intended "
        "to be read aloud before sleep. Never summarize or rush a story into brief paragraphs. "
        "Avoid violence, horror, cliffhangers, sudden loud events, explicit content, or "
        "medical/clinical claims about curing sleep disorders. "
        "Respond strictly with valid JSON matching the schema: "
        '{"title": string, "description": string, "chunks": [string, ...]}.'
    )

    user_name = request.user_context.get("display_name")
    listener_note = (
        f"The listener's first name is {user_name}; keep references subtle or omit if unnatural."
        if user_name
        else "Keep narration warm and universally welcoming."
    )
    excluded_note = (
        f"Avoid themes related to: {', '.join(request.excluded_categories)}."
        if request.excluded_categories
        else ""
    )
    exclude_titles_note = (
        "Do NOT repeat or closely resemble these recent titles/stories; choose a fresh setting "
        f"and plot: {', '.join(request.exclude_titles[:15])}."
        if request.exclude_titles
        else ""
    )

    user_prompt = (
        f"Category: {request.category}\n"
        f"Content type: {request.content_type}\n"
        f"Topic: {request.topic}\n"
        f"Language code: {request.language_code}\n"
        f"Language directive: {language_note}\n"
        f"Narration style: {request.narration_style.value} ({style_note})\n"
        f"Session stage: {request.session_stage.value} ({stage_note})\n"
        f"Intensity level: {request.intensity_level}\n"
        f"Target chunks: exactly {chunk_count} long, immersive chapters (~{words_per_chunk} words each, "
        f"total ~{chunk_count * words_per_chunk} words).\n"
        "CRITICAL LENGTH REQUIREMENT: Do NOT write a short summary or brief 2–3 sentence paragraphs. "
        "Every single chunk must be a rich, deeply calming 160–240 words (at least 7–10 slow, flowing "
        "sentences) following a gradual bedtime arc:\n"
        "- Chunk 1: Gentle settling-in, slow breathing arrival, and rich sensory scene-setting.\n"
        "- Middle chunks: Slow-motion, unhurried exploration of soft textures, distant sounds, "
        "peaceful surroundings, and quiet wonder — no rushing, no sudden tension, no cliffhangers.\n"
        f"- Final chunk (Chunk {chunk_count}): Deep stillness, warmth, and soft closure inviting restful sleep.\n"
        f"{listener_note} {excluded_note} {exclude_titles_note}\n"
        "Return JSON with a concise calming 'title', a 1-sentence 'description', "
        "and 'chunks' containing plain spoken narration (no markdown headers, no stage directions)."
    )
    return system_instruction, user_prompt
