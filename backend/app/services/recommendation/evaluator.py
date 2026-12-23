"""Offline recommendation evaluation harness with temporal split awareness."""

import math
from dataclasses import dataclass
from typing import Any


def precision_at_k(recommended_ids: list[str], relevant_ids: set[str], k: int) -> float:
    if k <= 0 or not recommended_ids:
        return 0.0
    top_k = recommended_ids[:k]
    hits = sum(1 for cid in top_k if cid in relevant_ids)
    return round(hits / float(k), 4)


def recall_at_k(recommended_ids: list[str], relevant_ids: set[str], k: int) -> float:
    if k <= 0 or not relevant_ids:
        return 0.0
    top_k = recommended_ids[:k]
    hits = sum(1 for cid in top_k if cid in relevant_ids)
    return round(hits / float(len(relevant_ids)), 4)


def ndcg_at_k(recommended_ids: list[str], relevant_ids: set[str], k: int) -> float:
    if k <= 0 or not relevant_ids:
        return 0.0
    dcg = 0.0
    for idx, cid in enumerate(recommended_ids[:k]):
        if cid in relevant_ids:
            dcg += 1.0 / math.log2(idx + 2)
    ideal_hits = min(k, len(relevant_ids))
    idcg = sum(1.0 / math.log2(idx + 2) for idx in range(ideal_hits))
    return round(dcg / idcg, 4) if idcg > 0.0 else 0.0


def catalog_coverage(all_recommended_lists: list[list[str]], catalog_ids: set[str]) -> float:
    if not catalog_ids:
        return 0.0
    unique_recommended = {cid for lst in all_recommended_lists for cid in lst}
    return round(len(unique_recommended & catalog_ids) / float(len(catalog_ids)), 4)


def category_diversity(categories: list[str]) -> float:
    if not categories:
        return 0.0
    return round(len(set(categories)) / float(len(categories)), 4)


def novelty_rate(recommended_ids: list[str], previously_seen_ids: set[str]) -> float:
    if not recommended_ids:
        return 0.0
    unseen = sum(1 for cid in recommended_ids if cid not in previously_seen_ids)
    return round(unseen / float(len(recommended_ids)), 4)


@dataclass(frozen=True)
class EvaluationReport:
    precision_at_k: float
    recall_at_k: float
    ndcg_at_k: float
    coverage: float
    diversity: float
    novelty: float
    train_events: int
    test_events: int


def evaluate_temporal_split(
    events: list[dict[str, Any]],
    *,
    recommended_ids: list[str],
    recommended_categories: list[str],
    catalog_ids: set[str],
    k: int = 5,
    split_ratio: float = 0.7,
) -> EvaluationReport:
    """Split user events chronologically (no data leakage) and score recommendations."""
    ordered = sorted(events, key=lambda e: e.get("timestamp", ""))
    split_idx = max(1, min(len(ordered) - 1, int(len(ordered) * split_ratio))) if len(ordered) >= 2 else len(ordered)
    train_events = ordered[:split_idx]
    test_events = ordered[split_idx:]

    seen_in_train = {
        str(e["content_id"])
        for e in train_events
        if e.get("content_id")
    }
    relevant_in_test = {
        str(e["content_id"])
        for e in test_events
        if e.get("content_id") and e.get("event_type") in {"like", "completed"}
    }

    return EvaluationReport(
        precision_at_k=precision_at_k(recommended_ids, relevant_in_test, k),
        recall_at_k=recall_at_k(recommended_ids, relevant_in_test, k),
        ndcg_at_k=ndcg_at_k(recommended_ids, relevant_in_test, k),
        coverage=catalog_coverage([recommended_ids[:k]], catalog_ids),
        diversity=category_diversity(recommended_categories[:k]),
        novelty=novelty_rate(recommended_ids[:k], seen_in_train),
        train_events=len(train_events),
        test_events=len(test_events),
    )
