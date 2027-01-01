"""0/1 Knapsack Dynamic Programming Sleep-Arc Optimizer.

Given a scored pool of candidate bedtime stories and a target sleep timer W (minutes):
1. Solves a bounded 0/1 Knapsack DP in O(N * W) time to maximize cumulative relevance
   while packing as cleanly as possible near target duration W (capped at max_items).
2. Reorders the optimal subset along a monotonic calm-descent energy curve
   (moderate -> low -> very_low) so arousal gently decreases over the night, with an
   adjacent-category diversity swap inside equal-energy bands.
3. Emits full telemetry (dp_states_evaluated, utilization_ratio, arc_smoothness_score)
   matching an exponential target curve E(t) = exp(-k * t / W).
"""

from __future__ import annotations

import math
from typing import Any

from app.schemas.common import SessionStage
from app.schemas.recommendation import (
    CalmSlope,
    RecommendedItemResponse,
    SleepArcResponse,
    SleepArcSlotResponse,
    SleepArcTelemetryResponse,
)

_SLOPE_DECAY: dict[CalmSlope, float] = {
    CalmSlope.GENTLE: 0.8,
    CalmSlope.BALANCED: 1.4,
    CalmSlope.DEEP_DROP: 2.2,
}

_INTENSITY_ENERGY: dict[str, float] = {
    "moderate": 0.85,
    "low": 0.50,
    "very_low": 0.22,
}


def _quantize_minutes(duration_seconds: int | None) -> int:
    if not duration_seconds or duration_seconds <= 0:
        return 10
    return max(2, min(60, round(duration_seconds / 60)))


def _energy_of(intensity_level: str | None) -> float:
    return _INTENSITY_ENERGY.get((intensity_level or "low").lower(), 0.50)


def _stage_for_midpoint(midpoint_ratio: float) -> SessionStage:
    if midpoint_ratio < 0.25:
        return SessionStage.BEGINNING
    if midpoint_ratio < 0.65:
        return SessionStage.MIDDLE
    if midpoint_ratio < 0.90:
        return SessionStage.WIND_DOWN
    return SessionStage.FINAL


def _diversify_within_energy_bands(
    items: list[tuple[float, int, RecommendedItemResponse]],
) -> list[tuple[float, int, RecommendedItemResponse]]:
    """Preserve monotonic descending energy while avoiding adjacent identical categories."""
    ordered = list(items)
    for i in range(1, len(ordered)):
        prev_cat = ordered[i - 1][2].content.category
        cur_energy, _, cur_item = ordered[i]
        if cur_item.content.category != prev_cat:
            continue
        for j in range(i + 1, len(ordered)):
            cand_energy, _, cand_item = ordered[j]
            if abs(cand_energy - cur_energy) > 1e-6:
                break
            if cand_item.content.category != prev_cat:
                ordered[i], ordered[j] = ordered[j], ordered[i]
                break
    return ordered


def optimize_sleep_arc(
    candidates: list[RecommendedItemResponse],
    *,
    target_duration_minutes: int,
    calmness_slope: CalmSlope = CalmSlope.BALANCED,
    max_items: int = 6,
) -> SleepArcResponse:
    """Solve the Sleep-Arc playlist problem using 0/1 Knapsack DP + Calm-Descent ordering."""
    safe_target = max(10, min(180, int(target_duration_minutes)))
    slope_k = _SLOPE_DECAY.get(calmness_slope, 1.4)

    if not candidates:
        return SleepArcResponse(
            slots=[],
            telemetry=SleepArcTelemetryResponse(
                algorithm="0/1 Knapsack DP + Monotonic Calm-Descent",
                complexity="O(N * W)",
                candidates_considered=0,
                dp_states_evaluated=0,
                target_duration_minutes=safe_target,
                planned_duration_minutes=0,
                utilization_ratio=0.0,
                arc_smoothness_score=0.0,
                calmness_slope=calmness_slope,
            ),
            summary="No matching stories available to optimize tonight's arc.",
        )

    cap = min(240, safe_target + 5)
    n = len(candidates)
    durations = [_quantize_minutes(c.content.duration_seconds) for c in candidates]
    # Base value combines recommendation relevance (0..100) with a gentle bonus for calmer items.
    values = [
        round(c.score * 100.0 + (12.0 if c.content.intensity_level == "very_low" else 6.0 if c.content.intensity_level == "low" else 0.0), 3)
        for c in candidates
    ]

    # DP table: for each weight w and item count k, track best value and backtrack pointer.
    # State tuple: dp[k][w] = (best_value, prev_weight, chosen_idx) or None
    max_k = min(max_items, n)
    neg_inf = -1e9
    dp: list[list[float]] = [[neg_inf] * (cap + 1) for _ in range(max_k + 1)]
    parent: list[list[tuple[int, int] | None]] = [[None] * (cap + 1) for _ in range(max_k + 1)]
    dp[0][0] = 0.0

    states_evaluated = 0
    for idx in range(n):
        d = durations[idx]
        v = values[idx]
        if d > cap:
            continue
        # Iterate backwards over k and w to enforce 0/1 selection (each item used at most once).
        for k in range(max_k, 0, -1):
            prev_row = dp[k - 1]
            cur_row = dp[k]
            cur_parent = parent[k]
            for w in range(cap, d - 1, -1):
                states_evaluated += 1
                prev_val = prev_row[w - d]
                if prev_val <= neg_inf / 2:
                    continue
                cand_val = prev_val + v
                if cand_val > cur_row[w]:
                    cur_row[w] = cand_val
                    cur_parent[w] = (idx, w - d)

    # Pick optimal (k*, w*) balancing total story relevance against tight timer packing.
    best_obj = neg_inf
    best_k = 0
    best_w = 0
    for k in range(1, max_k + 1):
        for w in range(1, cap + 1):
            val = dp[k][w]
            if val <= neg_inf / 2:
                continue
            gap_penalty = abs(w - safe_target) * 2.8
            # Slight extra penalty for overshooting the user's configured sleep timer.
            overshoot_penalty = max(0, w - safe_target) * 2.0
            obj = val - gap_penalty - overshoot_penalty
            if obj > best_obj:
                best_obj = obj
                best_k = k
                best_w = w

    selected_indices: list[int] = []
    if best_k > 0:
        cur_k, cur_w = best_k, best_w
        while cur_k > 0:
            step = parent[cur_k][cur_w]
            if step is None:
                break
            chosen_idx, prev_w = step
            selected_indices.append(chosen_idx)
            cur_k -= 1
            cur_w = prev_w
        selected_indices.reverse()
    else:
        # Fallback if every item individually exceeded cap: pick the highest-value shortest item.
        fallback_idx = min(range(n), key=lambda i: (durations[i], -values[i]))
        selected_indices = [fallback_idx]

    # Sort selected items along monotonic calm-descent energy (high -> low) + diversity tie-break.
    annotated = [
        (_energy_of(candidates[i].content.intensity_level), durations[i], candidates[i])
        for i in selected_indices
    ]
    annotated.sort(key=lambda entry: (-entry[0], -entry[2].score, entry[2].content.title))
    annotated = _diversify_within_energy_bands(annotated)

    slots: list[SleepArcSlotResponse] = []
    cursor_min = 0
    smoothness_errors: list[float] = []
    total_planned = sum(d for _, d, _ in annotated)
    denom = float(max(total_planned, safe_target, 1))

    for pos, (energy, dur, item) in enumerate(annotated):
        start_m = cursor_min
        end_m = start_m + dur
        midpoint_ratio = min(1.0, ((start_m + end_m) * 0.5) / denom)
        target_energy = round(math.exp(-slope_k * midpoint_ratio), 3)
        smoothness_errors.append(abs(energy - target_energy))
        slots.append(
            SleepArcSlotResponse(
                position=pos,
                start_minute=start_m,
                end_minute=end_m,
                stage=_stage_for_midpoint(midpoint_ratio),
                target_energy=target_energy,
                item_energy=round(energy, 3),
                item=item,
            )
        )
        cursor_min = end_m

    utilization = round(min(1.0, total_planned / float(safe_target)), 3)
    mean_err = sum(smoothness_errors) / len(smoothness_errors) if smoothness_errors else 0.0
    smoothness = round(max(0.0, min(1.0, 1.0 - mean_err)), 3)

    summary = (
        f"Packed {len(slots)} stories across {total_planned} min "
        f"(target {safe_target} min, {int(utilization * 100)}% fill) "
        f"with a {calmness_slope.value.replace('_', ' ')} calm-descent curve."
    )

    return SleepArcResponse(
        slots=slots,
        telemetry=SleepArcTelemetryResponse(
            algorithm="0/1 Knapsack DP + Monotonic Calm-Descent",
            complexity="O(N * W)",
            candidates_considered=n,
            dp_states_evaluated=states_evaluated,
            target_duration_minutes=safe_target,
            planned_duration_minutes=total_planned,
            utilization_ratio=utilization,
            arc_smoothness_score=smoothness,
            calmness_slope=calmness_slope,
        ),
        summary=summary,
    )
