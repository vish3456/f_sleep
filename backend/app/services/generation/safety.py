import re
from dataclasses import dataclass

from app.services.ai.provider import GeneratedContentDraft

_UNSAFE_PATTERNS: list[tuple[str, str]] = [
    (r"\b(kill yourself|self[- ]harm|suicide)\b", "Contains self-harm phrasing."),
    (r"\b(bloodbath|dismember|behead|torture|murder spree)\b", "Contains distressing violence."),
    (r"\b(clinically cures? insomnia|treats? sleep apnea|medical sleep diagnosis)\b", "Contains prohibited clinical sleep claim."),
]


@dataclass(frozen=True)
class SafetyCheckResult:
    approved: bool
    status: str
    reasons: list[str]
    word_count: int
    estimated_duration_seconds: int


def validate_generated_draft(draft: GeneratedContentDraft) -> SafetyCheckResult:
    """Validate structure, calming bedtime appropriateness, and estimate spoken duration."""
    reasons: list[str] = []
    title = draft.title.strip()
    chunks = [chunk.strip() for chunk in draft.chunks if chunk.strip()]
    if not chunks and draft.body_text.strip():
        chunks = [draft.body_text.strip()]

    if len(title) < 3:
        reasons.append("Title is too short or missing.")
    if not chunks:
        reasons.append("Generated content contains no readable chunks.")

    combined = f"{title}\n" + "\n".join(chunks)
    for pattern, reason in _UNSAFE_PATTERNS:
        if re.search(pattern, combined, flags=re.IGNORECASE):
            reasons.append(reason)

    word_count = len(combined.split())
    if word_count < 25:
        reasons.append("Generated script is too brief for a bedtime narrative.")

    # Approximate calm narration pace (~135 words per minute -> 2.25 words/sec).
    estimated_duration = max(30, int(round(word_count / 2.25)))
    approved = len(reasons) == 0
    return SafetyCheckResult(
        approved=approved,
        status="approved" if approved else "rejected",
        reasons=reasons,
        word_count=word_count,
        estimated_duration_seconds=estimated_duration,
    )
