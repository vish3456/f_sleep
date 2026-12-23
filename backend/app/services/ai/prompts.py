from app.services.ai.provider import ContentGenerationRequest

PROMPT_VERSION = "v1"

_STAGE_GUIDANCE: dict[str, str] = {
    "beginning": "Gently engaging and curious, easy to settle into with vivid yet peaceful imagery.",
    "middle": "Immersive, unhurried, softly flowing narrative suitable for sustained listening.",
    "wind_down": "Extra calm, minimal tension, slower cadence, soothing sensory descriptions.",
    "final": "Very gentle, brief, quiet resolution that invites rest without introducing new plots.",
}


def build_bedtime_story_prompt(request: ContentGenerationRequest) -> tuple[str, str]:
    """Return (system_instruction, user_prompt) requesting structured JSON output."""
    stage_note = _STAGE_GUIDANCE.get(request.session_stage.value, _STAGE_GUIDANCE["beginning"])
    words_total = max(180, min(1200, int((request.target_duration_seconds / 60.0) * 125)))
    chunk_count = max(1, min(6, request.chunk_count))
    words_per_chunk = max(70, words_total // chunk_count)

    system_instruction = (
        "You are SleepFlow, a calm bedtime companion narrator. "
        "Write original, low-stimulation, soothing spoken-word audio scripts intended "
        "to be read aloud before sleep. Avoid violence, horror, cliffhangers, sudden "
        "loud events, explicit content, or medical/clinical claims about curing sleep disorders. "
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
        f"Narration style: {request.narration_style.value}\n"
        f"Session stage: {request.session_stage.value} ({stage_note})\n"
        f"Intensity level: {request.intensity_level}\n"
        f"Target chunks: exactly {chunk_count} paragraphs/sections (~{words_per_chunk} words each).\n"
        f"{listener_note} {excluded_note} {exclude_titles_note}\n"
        "Return JSON with a concise calming 'title', a 1-sentence 'description', "
        "and 'chunks' containing plain spoken narration (no markdown headers, no stage directions)."
    )
    return system_instruction, user_prompt
