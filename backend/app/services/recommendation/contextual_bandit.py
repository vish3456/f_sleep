"""Contextual Beta-Bernoulli Multi-Armed Bandit with Thompson Sampling.

Balances exploitation of proven bedtime favorites against calibrated exploration of
fresh calm categories under the user's current evening context:
- Prior: Beta(alpha=1.2, beta=1.2)
- Updates from explicit interests, likes/dislikes/skips/ratings, and calm context priors
- Posterior mean mu = alpha / (alpha + beta)
- Posterior std  sigma = sqrt((alpha * beta) / ((alpha + beta)^2 * (alpha + beta + 1)))
- Bayesian UCB   = mu + (0.55 + 1.45 * T) * sigma
- Temperature-blended Thompson sample = (1 - T) * mu + T * BetaSample(alpha, beta)
"""

from __future__ import annotations

import math
import random
from typing import Any

from app.schemas.common import ContentCategory
from app.schemas.recommendation import BanditArmResponse, BanditContext

_CALM_CONTEXT_BOOST_CATEGORIES: set[str] = {
    "nature_and_wildlife",
    "space_and_astronomy",
    "philosophy",
    "mythology",
    "fiction_and_storytelling",
}


def _pretty_label(category: str) -> str:
    return category.replace("_", " ").title()


def run_contextual_bandit(
    *,
    interest_scores: dict[str, float],
    feedback_docs: list[dict[str, Any]],
    content_category_map: dict[str, str],
    avoided_topics: set[str] | None = None,
    context: BanditContext = BanditContext.LATE_NIGHT,
    exploration_temperature: float = 0.35,
    seed: int | None = None,
) -> tuple[str, str, list[BanditArmResponse], str]:
    """Run Thompson Sampling + Bayesian UCB over all 11 ContentCategory arms.

    Returns (selected_category, decision_mode, arms_sorted_desc, explanation).
    """
    temp = max(0.0, min(1.0, float(exploration_temperature)))
    avoided = {t.strip().lower() for t in (avoided_topics or set()) if t}
    rng = random.Random(seed) if seed is not None else random.Random()

    calm_context = context in {
        BanditContext.LATE_NIGHT,
        BanditContext.MIDNIGHT_PLUS,
        BanditContext.EXHAUSTED,
    }

    arms_data: dict[str, tuple[float, float]] = {}
    for cat in ContentCategory:
        key = cat.value
        alpha = 1.2
        beta = 1.2

        if key in interest_scores:
            score = max(0.0, min(1.0, float(interest_scores[key])))
            alpha += 2.4 * score
            beta += 0.6 * (1.0 - score)

        if calm_context and key in _CALM_CONTEXT_BOOST_CATEGORIES:
            alpha += 0.6

        arms_data[key] = (alpha, beta)

    for fb in feedback_docs:
        cid = str(fb.get("content_id") or "")
        cat = str(fb.get("category") or content_category_map.get(cid) or "").strip().lower()
        if cat not in arms_data:
            continue
        alpha, beta = arms_data[cat]
        fb_type = str(fb.get("feedback_type") or "").lower()
        rating = fb.get("rating")
        if fb_type == "like":
            alpha += 1.8
        elif fb_type == "dislike":
            beta += 2.2
        elif fb_type == "skip":
            beta += 0.9
        elif fb_type == "rating" and rating is not None:
            r = float(rating)
            if r >= 4.0:
                alpha += 1.4
            elif r <= 2.0:
                beta += 1.5
            else:
                alpha += 0.4
                beta += 0.4
        arms_data[cat] = (alpha, beta)

    ucb_coef = 0.55 + 1.45 * temp
    scored_arms: list[BanditArmResponse] = []

    best_mean_cat: str | None = None
    best_mean = -1.0

    for cat in ContentCategory:
        key = cat.value
        alpha, beta = arms_data[key]
        total = alpha + beta
        mu = alpha / total
        variance = (alpha * beta) / (total * total * (total + 1.0))
        sigma = math.sqrt(max(0.0, variance))

        if key in avoided:
            scored_arms.append(
                BanditArmResponse(
                    category=key,
                    label=_pretty_label(key),
                    alpha=round(alpha, 3),
                    beta=round(beta, 3),
                    posterior_mean=round(mu, 4),
                    uncertainty=round(sigma, 4),
                    ucb_score=0.0,
                    thompson_sample=0.0,
                    decision_mode="avoided",
                )
            )
            continue

        if mu > best_mean:
            best_mean = mu
            best_mean_cat = key

        raw_sample = rng.betavariate(alpha, beta)
        blended_sample = (1.0 - temp) * mu + temp * raw_sample
        ucb = min(1.0, mu + ucb_coef * sigma)

        scored_arms.append(
            BanditArmResponse(
                category=key,
                label=_pretty_label(key),
                alpha=round(alpha, 3),
                beta=round(beta, 3),
                posterior_mean=round(mu, 4),
                uncertainty=round(sigma, 4),
                ucb_score=round(ucb, 4),
                thompson_sample=round(blended_sample, 4),
                decision_mode="exploit",
            )
        )

    active_arms = [a for a in scored_arms if a.decision_mode != "avoided"]
    if not active_arms:
        # All categories were avoided; gently return nature_and_wildlife as safest fallback.
        fallback_cat = ContentCategory.NATURE_AND_WILDLIFE.value
        return (
            fallback_cat,
            "exploit",
            scored_arms,
            "All categories are marked avoided; defaulting safely to Nature & Wildlife.",
        )

    winner = max(active_arms, key=lambda a: (a.thompson_sample, a.ucb_score, a.posterior_mean))
    winner_mode = "explore" if best_mean_cat is not None and winner.category != best_mean_cat else "exploit"

    final_arms: list[BanditArmResponse] = []
    for arm in scored_arms:
        if arm.category == winner.category:
            final_arms.append(arm.model_copy(update={"decision_mode": winner_mode}))
        else:
            final_arms.append(arm)

    final_arms.sort(key=lambda a: (-a.thompson_sample, -a.posterior_mean, a.category))

    if winner_mode == "explore":
        explanation = (
            f"Exploring {winner.label} (posterior μ={winner.posterior_mean:.2f} ± {winner.uncertainty:.2f}, "
            f"Thompson={winner.thompson_sample:.2f}) to prevent evening fatigue."
        )
    else:
        explanation = (
            f"Exploiting your strongest calm match: {winner.label} "
            f"(posterior μ={winner.posterior_mean:.2f} ± {winner.uncertainty:.2f}, "
            f"UCB={winner.ucb_score:.2f})."
        )

    return winner.category, winner_mode, final_arms, explanation
