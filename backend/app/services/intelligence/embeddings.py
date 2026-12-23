import hashlib
import math
import re
from abc import ABC, abstractmethod

from app.database.schema import EMBEDDING_DIMENSIONS

# Bilingual English + Hindi concept buckets mapped into stable vector dimensions
# so offline semantic similarity works reliably before a cloud embedding API is enabled.
_CONCEPT_BUCKETS: list[tuple[str, ...]] = [
    ("space", "astronomy", "stars", "star", "galaxy", "planet", "cosmos", "moon", "voyager", "neptune", "अंतरिक्ष", "तारे", "चाँद", "नेपच्यून"),
    ("nature", "wildlife", "forest", "pond", "river", "ocean", "rain", "pine", "meadow", "प्रकृति", "जंगल", "झील", "बारिश", "नदी"),
    ("history", "ancient", "civilization", "map", "chart", "harbor", "library", "silk", "इतिहास", "प्राचीन", "नक्शा"),
    ("mystery", "secret", "ledger", "clue", "mist", "postcard", "lantern", "रहस्य", "पहेली"),
    ("philosophy", "stoic", "meditation", "mindfulness", "silence", "garden", "marcus", "दर्शन", "चिंतन", "शांति"),
    ("psychology", "mind", "thoughts", "attention", "breathing", "sleep", "calm", "मनोविज्ञान", "मन", "साँस", "नींद"),
    ("mythology", "myth", "legend", "folklore", "selene", "owl", "cloud", "पौराणिक", "लोककथा", "रथ"),
    ("science", "physics", "acoustics", "light", "photon", "technology", "sound", "विज्ञान", "प्रकाश", "ध्वनि"),
    ("fiction", "story", "riverbank", "bookshop", "train", "bakery", "willows", "कहानी", "नाव"),
    ("podcast", "field", "guide", "bridge", "reading", "knowledge", "facts", "पॉडकास्ट"),
    ("bedtime", "soothing", "gentle", "quiet", "peaceful", "unhurried", "rest", "whispered", "सुकून", "कोमल", "धीमी", "शुभ"),
]

_TOKEN_RE = re.compile(r"[\w\u0900-\u097f]+", re.UNICODE)


class EmbeddingProvider(ABC):
    """Interchangeable embedding provider interface (768-dim cosine compatible)."""

    @property
    @abstractmethod
    def model_name(self) -> str:
        """Identifier stored alongside vectors in content_embeddings."""

    @abstractmethod
    async def embed_text(self, text: str) -> list[float]:
        """Return an L2-normalized embedding vector of length EMBEDDING_DIMENSIONS."""


class DeterministicHashEmbeddingProvider(EmbeddingProvider):
    """Zero-dependency 768-dim bilingual concept + character n-gram hash embedding provider."""

    @property
    def model_name(self) -> str:
        return "sleepflow-hash-bilingual-768-v1"

    def _add_feature(self, vec: list[float], feature: str, weight: float) -> None:
        digest = hashlib.blake2b(feature.encode("utf-8"), digest_size=8).digest()
        raw = int.from_bytes(digest, "big")
        idx = raw % EMBEDDING_DIMENSIONS
        sign = 1.0 if ((raw >> 16) & 1) == 0 else -1.0
        vec[idx] += sign * weight

    def embed_sync(self, text: str) -> list[float]:
        vec = [0.0] * EMBEDDING_DIMENSIONS
        lowered = (text or "").strip().lower()
        if not lowered:
            return vec

        tokens = _TOKEN_RE.findall(lowered)
        for token in tokens:
            self._add_feature(vec, f"tok:{token}", 1.2)
            if len(token) >= 4:
                for i in range(len(token) - 2):
                    self._add_feature(vec, f"g3:{token[i:i+3]}", 0.35)

        # Boost dedicated bilingual semantic concept slots (dimensions 0..len-1)
        for slot, keywords in enumerate(_CONCEPT_BUCKETS):
            hits = sum(1 for kw in keywords if kw in lowered)
            if hits > 0:
                vec[slot] += min(4.0, hits * 1.8)

        norm = math.sqrt(sum(v * v for v in vec))
        if norm > 0.0:
            vec = [round(v / norm, 6) for v in vec]
        return vec

    async def embed_text(self, text: str) -> list[float]:
        return self.embed_sync(text)


def cosine_similarity(vec_a: list[float], vec_b: list[float]) -> float:
    """Compute cosine similarity clamped to [0.0, 1.0]."""
    if not vec_a or not vec_b or len(vec_a) != len(vec_b):
        return 0.0
    dot = sum(a * b for a, b in zip(vec_a, vec_b))
    norm_a = math.sqrt(sum(a * a for a in vec_a))
    norm_b = math.sqrt(sum(b * b for b in vec_b))
    if norm_a == 0.0 or norm_b == 0.0:
        return 0.0
    return round(max(0.0, min(1.0, dot / (norm_a * norm_b))), 4)


def get_embedding_provider() -> EmbeddingProvider:
    return DeterministicHashEmbeddingProvider()
