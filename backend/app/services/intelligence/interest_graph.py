"""Personalized Sleep Knowledge Graph engine.

Combines four classic Data Structures & Algorithms:
1. Weighted Undirected Topic Graph across SleepFlow categories & atmospheric bridges.
2. Disjoint Set Union (Union-Find with path compression & union by rank) for semantic clustering.
3. Personalized PageRank (power iteration with damping alpha=0.85) for multi-hop discovery.
4. Dijkstra shortest path (-log(weight) cost) for serendipitous calm story bridges.
"""

from __future__ import annotations

import heapq
import math
from typing import Any

from app.schemas.intelligence import (
    ConstellationBridgeResponse,
    ConstellationEdgeResponse,
    ConstellationNodeResponse,
    ConstellationResponse,
    GraphTelemetryResponse,
)

# (node_key, display_label, parent_category)
BASE_TOPIC_NODES: list[tuple[str, str, str]] = [
    ("space_and_astronomy", "Space & Astronomy", "space_and_astronomy"),
    ("science_and_technology", "Science & Tech", "science_and_technology"),
    ("physics_wonder", "Physics Wonder", "science_and_technology"),
    ("ancient_observatories", "Ancient Observatories", "history"),
    ("history", "History", "history"),
    ("mythology", "Mythology", "mythology"),
    ("starlight_myth", "Starlight Myths", "mythology"),
    ("mystery", "Mystery", "mystery"),
    ("lantern_villages", "Lantern Villages", "fiction_and_storytelling"),
    ("fiction_and_storytelling", "Fiction & Stories", "fiction_and_storytelling"),
    ("philosophy", "Philosophy", "philosophy"),
    ("stoic_calm", "Stoic Calm", "philosophy"),
    ("psychology", "Psychology", "psychology"),
    ("mindful_drift", "Mindful Drift", "psychology"),
    ("nature_and_wildlife", "Nature & Wildlife", "nature_and_wildlife"),
    ("ocean_drift", "Ocean Drift", "nature_and_wildlife"),
    ("rainy_forest", "Rainy Forest", "nature_and_wildlife"),
    ("educational_podcasts", "Educational Audio", "educational_podcasts"),
    ("general_knowledge", "General Knowledge", "general_knowledge"),
]

# (u, v, weight in (0.2, 0.95], relation_label)
BASE_TOPIC_EDGES: list[tuple[str, str, float, str]] = [
    ("space_and_astronomy", "physics_wonder", 0.90, "cosmic laws"),
    ("space_and_astronomy", "ancient_observatories", 0.84, "stargazing roots"),
    ("space_and_astronomy", "starlight_myth", 0.78, "celestial lore"),
    ("space_and_astronomy", "science_and_technology", 0.82, "discovery"),
    ("science_and_technology", "physics_wonder", 0.86, "foundations"),
    ("science_and_technology", "educational_podcasts", 0.72, "deep dives"),
    ("science_and_technology", "general_knowledge", 0.68, "curiosity"),
    ("ancient_observatories", "history", 0.88, "heritage"),
    ("ancient_observatories", "starlight_myth", 0.76, "sky stories"),
    ("history", "mythology", 0.80, "ancient memory"),
    ("history", "mystery", 0.66, "forgotten clues"),
    ("history", "philosophy", 0.64, "timeless thought"),
    ("history", "general_knowledge", 0.60, "context"),
    ("mythology", "starlight_myth", 0.92, "constellations"),
    ("mythology", "fiction_and_storytelling", 0.74, "narrative craft"),
    ("starlight_myth", "lantern_villages", 0.63, "night folklore"),
    ("mystery", "lantern_villages", 0.81, "soft intrigue"),
    ("mystery", "fiction_and_storytelling", 0.84, "story arcs"),
    ("mystery", "psychology", 0.56, "perception"),
    ("lantern_villages", "fiction_and_storytelling", 0.86, "cozy worlds"),
    ("lantern_villages", "rainy_forest", 0.74, "evening mood"),
    ("philosophy", "stoic_calm", 0.91, "tranquility"),
    ("philosophy", "psychology", 0.72, "inner mind"),
    ("stoic_calm", "mindful_drift", 0.85, "stillness"),
    ("psychology", "mindful_drift", 0.88, "awareness"),
    ("psychology", "educational_podcasts", 0.62, "ideas"),
    ("mindful_drift", "ocean_drift", 0.76, "slow cadence"),
    ("nature_and_wildlife", "ocean_drift", 0.89, "tides"),
    ("nature_and_wildlife", "rainy_forest", 0.92, "canopy calm"),
    ("ocean_drift", "rainy_forest", 0.79, "water ambiance"),
    ("educational_podcasts", "general_knowledge", 0.82, "learning"),
    ("physics_wonder", "philosophy", 0.54, "big questions"),
    ("nature_and_wildlife", "ancient_observatories", 0.48, "night skies"),
    ("fiction_and_storytelling", "ocean_drift", 0.52, "voyages"),
]


class DisjointSetUnion:
    """Union-Find with path compression and union by rank."""

    def __init__(self, items: list[str]) -> None:
        self._parent: dict[str, str] = {x: x for x in items}
        self._rank: dict[str, int] = {x: 0 for x in items}

    def find(self, item: str) -> str:
        parent = self._parent[item]
        if parent != item:
            self._parent[item] = self.find(parent)
        return self._parent[item]

    def union(self, a: str, b: str) -> None:
        root_a = self.find(a)
        root_b = self.find(b)
        if root_a == root_b:
            return
        if self._rank[root_a] < self._rank[root_b]:
            self._parent[root_a] = root_b
        elif self._rank[root_a] > self._rank[root_b]:
            self._parent[root_b] = root_a
        else:
            self._parent[root_b] = root_a
            self._rank[root_a] += 1


def _build_base_graph() -> tuple[dict[str, tuple[str, str]], dict[str, list[tuple[str, float, str]]]]:
    nodes = {key: (label, category) for key, label, category in BASE_TOPIC_NODES}
    adj: dict[str, list[tuple[str, float, str]]] = {key: [] for key in nodes}
    for u, v, weight, relation in BASE_TOPIC_EDGES:
        adj[u].append((v, weight, relation))
        adj[v].append((u, weight, relation))
    return nodes, adj


def _pretty_label(topic: str) -> str:
    return topic.replace("_", " ").strip().title()[:48]


def compute_personalized_pagerank(
    adjacency: dict[str, list[tuple[str, float, str]]],
    seed_weights: dict[str, float],
    avoided_nodes: set[str] | None = None,
    *,
    alpha: float = 0.85,
    max_iter: int = 60,
    tol: float = 1e-6,
) -> tuple[dict[str, float], int, float]:
    """Compute Personalized PageRank via power iteration.

    Avoided nodes receive zero personalization probability, zero incoming transition mass,
    and are clamped to 0.0 in the final ranking.
    """
    avoided = avoided_nodes or set()
    nodes = sorted(adjacency.keys())
    if not nodes:
        return {}, 0, 0.0

    # Build normalized personalization vector p over non-avoided seed nodes.
    raw_p: dict[str, float] = {
        n: max(0.0, float(seed_weights.get(n, 0.0))) for n in nodes if n not in avoided
    }
    total_p = sum(raw_p.values())
    active_nodes = [n for n in nodes if n not in avoided]
    if total_p <= 1e-12:
        uniform = 1.0 / len(active_nodes) if active_nodes else 0.0
        p = {n: (0.0 if n in avoided else uniform) for n in nodes}
    else:
        p = {n: (0.0 if n in avoided else raw_p.get(n, 0.0) / total_p) for n in nodes}

    # Precompute outgoing transition sums skipping edges into avoided nodes.
    out_sum: dict[str, float] = {}
    for u in nodes:
        if u in avoided:
            out_sum[u] = 0.0
        else:
            out_sum[u] = sum(w for v, w, _ in adjacency[u] if v not in avoided and w > 0.0)

    rank = dict(p)
    last_delta = 0.0
    iterations = 0

    for step in range(1, max_iter + 1):
        iterations = step
        next_rank = {n: (1.0 - alpha) * p[n] for n in nodes}
        dangling_mass = 0.0

        for u in nodes:
            if u in avoided:
                continue
            deg = out_sum[u]
            if deg <= 1e-12:
                dangling_mass += rank[u]
                continue
            mass = alpha * rank[u] / deg
            for v, w, _ in adjacency[u]:
                if v in avoided or w <= 0.0:
                    continue
                next_rank[v] += mass * w

        if dangling_mass > 0.0:
            redistrib = alpha * dangling_mass
            for n in nodes:
                if n not in avoided:
                    next_rank[n] += redistrib * p[n]

        for n in avoided:
            next_rank[n] = 0.0

        last_delta = sum(abs(next_rank[n] - rank[n]) for n in nodes)
        rank = next_rank
        if last_delta < tol:
            break

    # Round cleanly while keeping exact non-negative ordering.
    scores = {n: (0.0 if n in avoided else round(rank[n], 6)) for n in nodes}
    return scores, iterations, round(last_delta, 8)


def dijkstra_semantic_bridge(
    adjacency: dict[str, list[tuple[str, float, str]]],
    source: str,
    target: str,
    avoided_nodes: set[str] | None = None,
) -> tuple[list[str], float, float]:
    """Find the highest-coherence path between two topics via Dijkstra.

    Edge cost is -ln(max(weight, 0.05)), so minimizing total cost maximizes the product
    of edge affinities along the bridge.
    """
    if source not in adjacency or target not in adjacency:
        return [], 0.0, 0.0
    if source == target:
        return [source], 0.0, 1.0

    avoided = avoided_nodes or set()
    heap: list[tuple[float, str]] = [(0.0, source)]
    dist: dict[str, float] = {source: 0.0}
    prev: dict[str, str | None] = {source: None}

    while heap:
        cost, u = heapq.heappop(heap)
        if cost > dist.get(u, math.inf) + 1e-12:
            continue
        if u == target:
            break
        for v, weight, _ in adjacency[u]:
            if v in avoided and v != source and v != target:
                continue
            edge_cost = -math.log(max(0.05, min(0.9999, float(weight))))
            cand = cost + edge_cost
            if cand < dist.get(v, math.inf):
                dist[v] = cand
                prev[v] = u
                heapq.heappush(heap, (cand, v))

    if target not in prev:
        return [], 0.0, 0.0

    path: list[str] = []
    cur: str | None = target
    while cur is not None:
        path.append(cur)
        cur = prev[cur]
    path.reverse()

    total_cost = round(dist[target], 4)
    hops = max(1, len(path) - 1)
    coherence = round(math.exp(-total_cost / hops), 4)
    return path, total_cost, coherence


def _bridge_prompt(path: list[str], node_meta: dict[str, tuple[str, str]]) -> str:
    labels = [node_meta[t][0] if t in node_meta else _pretty_label(t) for t in path]
    if len(labels) <= 1:
        return f"A calm bedtime journey exploring {labels[0]}" if labels else "A calm bedtime journey"
    return "A calm bedtime story weaving " + " to ".join(labels)


def build_user_constellation(
    profiles: list[dict[str, Any]],
    onboarding_interests: list[dict[str, Any]],
    *,
    source_topic: str | None = None,
    target_topic: str | None = None,
) -> ConstellationResponse:
    """Construct the user's Personalized PageRank + DSU + Dijkstra topic constellation."""
    node_meta, adjacency = _build_base_graph()
    edges_out: list[ConstellationEdgeResponse] = [
        ConstellationEdgeResponse(source=u, target=v, weight=w, relation=rel)
        for u, v, w, rel in BASE_TOPIC_EDGES
    ]

    user_scores: dict[str, float] = {}
    horizons: dict[str, str] = {}
    avoided_nodes: set[str] = set()
    seed_topics: set[str] = set()

    for doc in onboarding_interests:
        key = str(doc.get("interest_key", "")).strip().lower()
        if not key:
            continue
        seed_topics.add(key)
        user_scores[key] = max(user_scores.get(key, 0.0), float(doc.get("preference_score", 0.7)))
        horizons.setdefault(key, "long_term")
        if key not in node_meta:
            node_meta[key] = (_pretty_label(key), "general_knowledge")
            adjacency[key] = []
            anchor = "general_knowledge"
            adjacency[key].append((anchor, 0.65, "custom interest"))
            adjacency[anchor].append((key, 0.65, "custom interest"))
            edges_out.append(
                ConstellationEdgeResponse(
                    source=key, target=anchor, weight=0.65, relation="custom interest"
                )
            )

    for doc in profiles:
        key = str(doc.get("topic", "")).strip().lower()
        if not key:
            continue
        category = str(doc.get("category") or "general_knowledge").strip().lower()
        is_avoided = bool(doc.get("is_avoided", False))
        score = float(doc.get("score", 0.5))
        horizon = str(doc.get("horizon", "long_term"))

        user_scores[key] = score
        horizons[key] = horizon
        if is_avoided:
            avoided_nodes.add(key)
        elif score >= 0.45:
            seed_topics.add(key)

        if key not in node_meta:
            anchor = category if category in node_meta else "general_knowledge"
            node_meta[key] = (_pretty_label(key), anchor)
            adjacency[key] = [(anchor, 0.65, "custom topic")]
            adjacency[anchor].append((key, 0.65, "custom topic"))
            edges_out.append(
                ConstellationEdgeResponse(
                    source=key, target=anchor, weight=0.65, relation="custom topic"
                )
            )

    # Fallback gentle default seeds for brand-new accounts.
    ppr_seeds = {t: user_scores.get(t, 0.7) for t in seed_topics if t not in avoided_nodes}
    if not ppr_seeds:
        ppr_seeds = {
            t: 0.5
            for t in ("space_and_astronomy", "nature_and_wildlife", "fiction_and_storytelling")
            if t not in avoided_nodes
        }

    ppr_scores, ppr_iters, delta = compute_personalized_pagerank(
        adjacency,
        seed_weights=ppr_seeds,
        avoided_nodes=avoided_nodes,
        alpha=0.85,
        max_iter=60,
        tol=1e-6,
    )

    # Partition high-affinity graph edges with Disjoint Set Union.
    all_topics = list(node_meta.keys())
    dsu = DisjointSetUnion(all_topics)
    for edge in edges_out:
        if edge.weight >= 0.62 and edge.source not in avoided_nodes and edge.target not in avoided_nodes:
            dsu.union(edge.source, edge.target)

    root_to_cluster: dict[str, int] = {}
    cluster_ids: dict[str, int] = {}
    for topic in sorted(all_topics):
        root = dsu.find(topic)
        if root not in root_to_cluster:
            root_to_cluster[root] = len(root_to_cluster)
        cluster_ids[topic] = root_to_cluster[root]

    # Deterministic orbital initial positions grouped by cluster in [0.12, 0.88].
    num_clusters = max(1, len(root_to_cluster))
    cluster_members: dict[int, list[str]] = {}
    for topic, cid in cluster_ids.items():
        cluster_members.setdefault(cid, []).append(topic)

    initial_pos: dict[str, tuple[float, float]] = {}
    for cid, members in cluster_members.items():
        cluster_angle = (2.0 * math.pi * cid) / num_clusters
        cx = 0.5 + 0.24 * math.cos(cluster_angle) if num_clusters > 1 else 0.5
        cy = 0.5 + 0.24 * math.sin(cluster_angle) if num_clusters > 1 else 0.5
        m_count = max(1, len(members))
        for idx, topic in enumerate(sorted(members)):
            local_angle = (2.0 * math.pi * idx) / m_count + cluster_angle * 0.4
            spread = 0.0 if m_count == 1 else 0.13
            x = max(0.12, min(0.88, cx + spread * math.cos(local_angle)))
            y = max(0.12, min(0.88, cy + spread * math.sin(local_angle)))
            initial_pos[topic] = (round(x, 4), round(y, 4))

    nodes_out: list[ConstellationNodeResponse] = []
    for topic in sorted(all_topics, key=lambda t: (-ppr_scores.get(t, 0.0), t)):
        label, category = node_meta[topic]
        x, y = initial_pos[topic]
        nodes_out.append(
            ConstellationNodeResponse(
                topic=topic,
                label=label,
                category=category,
                pagerank_score=ppr_scores.get(topic, 0.0),
                user_score=round(user_scores.get(topic, 0.0), 3),
                horizon=horizons.get(topic, "discovered"),
                is_avoided=topic in avoided_nodes,
                is_seed=topic in seed_topics and topic not in avoided_nodes,
                cluster_id=cluster_ids[topic],
                initial_x=x,
                initial_y=y,
            )
        )

    # Top 3 serendipitous Dijkstra bridges between strongest user seeds and non-seed discoveries.
    top_seeds = sorted(ppr_seeds.keys(), key=lambda t: -ppr_seeds[t])[:2]
    discoveries = [
        t
        for t in sorted(all_topics, key=lambda k: -ppr_scores.get(k, 0.0))
        if t not in seed_topics and t not in avoided_nodes
    ][:4]

    bridges: list[ConstellationBridgeResponse] = []
    seen_pairs: set[tuple[str, str]] = set()
    for src in top_seeds:
        for dst in discoveries:
            if (src, dst) in seen_pairs or src == dst:
                continue
            path, cost, coherence = dijkstra_semantic_bridge(adjacency, src, dst, avoided_nodes)
            if len(path) >= 2:
                seen_pairs.add((src, dst))
                bridges.append(
                    ConstellationBridgeResponse(
                        source=src,
                        target=dst,
                        path=path,
                        total_cost=cost,
                        coherence_score=coherence,
                        suggested_prompt=_bridge_prompt(path, node_meta),
                    )
                )
            if len(bridges) >= 3:
                break
        if len(bridges) >= 3:
            break

    highlighted_path: list[str] = []
    if source_topic and target_topic:
        src_key = source_topic.strip().lower()
        dst_key = target_topic.strip().lower()
        path, _, _ = dijkstra_semantic_bridge(adjacency, src_key, dst_key, avoided_nodes)
        highlighted_path = path

    return ConstellationResponse(
        nodes=nodes_out,
        edges=edges_out,
        bridges=bridges,
        highlighted_path=highlighted_path,
        telemetry=GraphTelemetryResponse(
            algorithm="Personalized PageRank + DSU + Dijkstra",
            damping_factor=0.85,
            ppr_iterations=ppr_iters,
            convergence_delta=delta,
            node_count=len(nodes_out),
            edge_count=len(edges_out),
            cluster_count=len(root_to_cluster),
        ),
    )
