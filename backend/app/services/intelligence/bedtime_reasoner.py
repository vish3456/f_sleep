"""Forward-Chaining Production Rule Engine & Contradiction Resolver for SleepFlow.

Evaluates 8 deterministic logical rules (R1-R8) over the user's evening state, resolves
contradictions (e.g., requesting an avoided topic -> Dijkstra Knowledge Graph pivot;
requesting high-intrigue mystery while exhausted -> cozy zero-suspense softening), and
outputs a directly executable NightBlueprint with full proof trace.
"""

from __future__ import annotations

from app.schemas.intelligence import (
    BedtimeReasonResponse,
    FiredRuleResponse,
    NightBlueprintResponse,
    ResolvedConflictResponse,
)
from app.services.intelligence.interest_graph import _build_base_graph, dijkstra_semantic_bridge

_STIMULATING_KEYWORDS = {"mystery", "thriller", "horror", "crime", "action", "debate", "war", "science"}


def _pick_safe_pivot_topic(
    requested_topic: str,
    avoided_topics: set[str],
    user_interests: list[str],
) -> tuple[str, str]:
    """Use Dijkstra on the SleepFlow Knowledge Graph to pivot away from an avoided topic."""
    node_meta, adj = _build_base_graph()
    lower = requested_topic.strip().lower()
    src_node = next((k for k in node_meta if k in lower or lower in k), "general_knowledge")
    targets = [t for t in user_interests if t in node_meta and t not in avoided_topics] + [
        "nature_and_wildlife",
        "space_and_astronomy",
        "fiction_and_storytelling",
    ]
    for target in targets:
        if target in avoided_topics or target == src_node:
            continue
        path, _, _ = dijkstra_semantic_bridge(adj, src_node, target, avoided_nodes=avoided_topics)
        if len(path) >= 2:
            pivot = next((n for n in path[1:] if n not in avoided_topics), "nature_and_wildlife")
            return pivot, node_meta.get(pivot, ("Nature & Wildlife", "nature_and_wildlife"))[0]
    return "nature_and_wildlife", "Nature & Wildlife"


def reason_bedtime_night(
    *,
    mood: str,
    energy_level: int,
    available_minutes: int,
    hour_of_day: int,
    requested_topic: str | None = None,
    exploration_temperature: float = 0.35,
    language_code: str = "en",
    user_interests: list[str] | None = None,
    avoided_topics: set[str] | None = None,
    recent_skip_rate: float = 0.0,
) -> BedtimeReasonResponse:
    """Run forward-chaining rules R1..R8 and return a conflict-free NightBlueprint."""
    mood_key = (mood or "overthinking").strip().lower()
    energy = max(1, min(5, int(energy_level)))
    timer_min = max(10, min(180, int(available_minutes)))
    hour = max(0, min(23, int(hour_of_day)))
    interests = [t.strip().lower() for t in (user_interests or []) if t]
    avoided = {t.strip().lower() for t in (avoided_topics or set()) if t}
    skip_rate = max(0.0, min(1.0, float(recent_skip_rate)))
    temp = max(0.0, min(1.0, float(exploration_temperature)))

    narration_style = "calm"
    narration_speed = 0.94
    max_intensity = "low"
    soundscape_preset = "RAINY_CABIN"
    breathing_pattern = "4-7-8 Deep Rest"
    breathing_minutes = 0
    enable_night_dim = False

    selected_category = next(
        (t for t in interests if t not in avoided),
        "nature_and_wildlife",
    )
    raw_topic = requested_topic.strip() if requested_topic and requested_topic.strip() else None
    story_prompt = (
        raw_topic
        if raw_topic
        else f"A soothing {selected_category.replace('_', ' ')} bedtime story"
    )

    fired_rules: list[FiredRuleResponse] = []
    conflicts: list[ResolvedConflictResponse] = []

    # R1: Late-Night / Low-Energy Arousal Cap
    if hour >= 23 or hour < 4 or mood_key == "exhausted" or energy <= 2:
        narration_style = "whispered"
        narration_speed = min(narration_speed, 0.85)
        max_intensity = "very_low"
        fired_rules.append(
            FiredRuleResponse(
                rule_id="R1",
                title="Low-Arousal Voice Cap",
                premise=f"hour={hour}:00, mood={mood_key}, energy={energy}/5",
                conclusion="Clamped voice to Deep Sleep (whispered), speed 0.85x, intensity very_low.",
            )
        )

    # R2: Overthinking Cognitive Load Buffer
    if mood_key == "overthinking":
        breathing_pattern = "4-7-8 Deep Rest"
        breathing_minutes = 2
        soundscape_preset = "PURE_BROWN_NOISE"
        fired_rules.append(
            FiredRuleResponse(
                rule_id="R2",
                title="Cognitive Load Buffer",
                premise="mood == overthinking",
                conclusion="Prescribed 2 min of 4-7-8 breathing + steady Pure Brown Noise masking.",
            )
        )

    # R3: Restless Rhythm Grounding
    if mood_key == "restless":
        breathing_pattern = "Box Calm"
        breathing_minutes = 2
        soundscape_preset = "OCEAN_MIDNIGHT"
        fired_rules.append(
            FiredRuleResponse(
                rule_id="R3",
                title="Rhythmic Grounding",
                premise="mood == restless",
                conclusion="Prescribed 2 min Box Calm breathing + Ocean Midnight slow waves.",
            )
        )

    # R4: Avoided-Topic Conflict -> Dijkstra Graph Pivot
    if raw_topic is not None:
        topic_lower = raw_topic.lower()
        colliding = next(
            (av for av in sorted(avoided) if av and (av.replace("_", " ") in topic_lower or av in topic_lower)),
            None,
        )
        if colliding is not None:
            pivot_key, pivot_label = _pick_safe_pivot_topic(raw_topic, avoided, interests)
            selected_category = pivot_key
            story_prompt = f"A serene journey through {pivot_label.lower()} under quiet moonlight"
            fired_rules.append(
                FiredRuleResponse(
                    rule_id="R4",
                    title="Avoided-Topic Dijkstra Pivot",
                    premise=f"requested_topic contains avoided '{colliding}'",
                    conclusion=f"Pivoted via Knowledge Graph Dijkstra to '{pivot_label}'.",
                )
            )
            conflicts.append(
                ResolvedConflictResponse(
                    conflict_type="avoided_topic_collision",
                    description=f"Your prompt touched '{colliding.replace('_', ' ')}', which you marked to avoid at bedtime.",
                    resolution=f"Automatically pivoted via graph shortest-path to '{pivot_label}'.",
                )
            )

    # R5: Stimulation-vs-Exhaustion Contradiction Resolver
    if raw_topic is not None and (mood_key == "exhausted" or energy <= 2):
        topic_lower = raw_topic.lower()
        matched_stim = next((kw for kw in _STIMULATING_KEYWORDS if kw in topic_lower), None)
        if matched_stim is not None:
            story_prompt = (
                f"Cozy zero-suspense, gentle slow-paced version of '{raw_topic}' with warm imagery and no tension"
            )
            max_intensity = "very_low"
            narration_speed = min(narration_speed, 0.83)
            fired_rules.append(
                FiredRuleResponse(
                    rule_id="R5",
                    title="Arousal Mismatch Softening",
                    premise=f"topic mentions '{matched_stim}' while exhausted (energy={energy}/5)",
                    conclusion="Rewrote prompt to zero-suspense cozy framing and slowed narration to 0.83x.",
                )
            )
            conflicts.append(
                ResolvedConflictResponse(
                    conflict_type="arousal_mismatch",
                    description=f"'{raw_topic}' can feel stimulating when you're exhausted (energy {energy}/5).",
                    resolution="Soft-constrained to zero-suspense, cozy imagery with Deep Sleep 0.83x voice.",
                )
            )

    # R6: Timer-Scope Constraint
    if timer_min <= 20:
        if breathing_minutes >= 2:
            breathing_minutes = 1
            conflicts.append(
                ResolvedConflictResponse(
                    conflict_type="time_budget_compression",
                    description=f"A {timer_min}m window is tight for full breathing plus a story.",
                    resolution="Trimmed breathing intro to 1 min so your story finishes smoothly before fade-out.",
                )
            )
        fired_rules.append(
            FiredRuleResponse(
                rule_id="R6",
                title="Short-Window Packing",
                premise=f"available_minutes={timer_min} <= 20",
                conclusion="Constrained timer cleanly and kept narration concise for a single gentle fade.",
            )
        )

    # R7: Skip-Fatigue Bandit Adaptation
    if skip_rate >= 0.45:
        temp = max(temp, 0.65)
        fired_rules.append(
            FiredRuleResponse(
                rule_id="R7",
                title="Skip-Fatigue Exploration Boost",
                premise=f"recent_skip_rate={skip_rate:.2f} >= 0.45",
                conclusion="Raised Bayesian Bandit exploration temperature to 0.65 to discover fresher calm picks.",
            )
        )

    # R8: Circadian Glare & Acoustic Pairing
    if hour >= 22 or hour < 5 or mood_key == "exhausted":
        enable_night_dim = True
    if mood_key == "curious" and selected_category == "space_and_astronomy":
        soundscape_preset = "DEEP_SPACE"
    elif mood_key == "exhausted":
        soundscape_preset = "RAINY_CABIN"
    fired_rules.append(
        FiredRuleResponse(
            rule_id="R8",
            title="Glare & Acoustic Pairing",
            premise=f"hour={hour}:00, mood={mood_key}",
            conclusion=(
                f"Paired preset {soundscape_preset} with OLED Night Dim "
                f"{'enabled' if enable_night_dim else 'optional'}."
            ),
        )
    )

    if language_code == "hi" and not raw_topic:
        story_prompt = f"शांत और सुकून भरी {selected_category.replace('_', ' ')} कहानी"

    blueprint = NightBlueprintResponse(
        narration_style=narration_style,
        narration_speed=round(narration_speed, 2),
        timer_minutes=timer_min,
        max_intensity=max_intensity,
        soundscape_preset=soundscape_preset,
        breathing_pattern=breathing_pattern,
        breathing_minutes=breathing_minutes,
        enable_night_dim=enable_night_dim,
        exploration_temperature=round(temp, 2),
        story_prompt=story_prompt,
        selected_category=selected_category,
    )

    summary = (
        f"Fired {len(fired_rules)} logical rules and resolved {len(conflicts)} "
        f"{'conflict' if len(conflicts) == 1 else 'conflicts'} for a {timer_min}m "
        f"{narration_style} session with {soundscape_preset.replace('_', ' ').title()}."
    )

    return BedtimeReasonResponse(
        blueprint=blueprint,
        fired_rules=fired_rules,
        resolved_conflicts=conflicts,
        summary=summary,
    )
