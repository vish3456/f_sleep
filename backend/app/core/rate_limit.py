"""In-memory per-client sliding-window rate limiter for FastAPI routes.

For multi-worker production deployments, replace or back this limiter with Redis
while keeping the same ``check(key, limit, window_seconds)`` contract.
"""

import math
import time
from collections import defaultdict, deque

from app.core.config import settings

_EXEMPT_PATHS = frozenset({"/health", "/health/ready", "/docs", "/openapi.json", "/redoc"})


class SlidingWindowRateLimiter:
    """Thread/async-safe single-process sliding-window request limiter."""

    def __init__(self) -> None:
        self._buckets: dict[str, deque[float]] = defaultdict(deque)

    def check(
        self,
        key: str,
        limit: int,
        window_seconds: int = 60,
        *,
        now: float | None = None,
    ) -> tuple[bool, int, int]:
        """Record a request if under limit.

        Returns ``(allowed, remaining, retry_after_seconds)``.
        """
        safe_limit = max(1, int(limit))
        current = time.monotonic() if now is None else now
        cutoff = current - float(window_seconds)
        window = self._buckets[key]

        while window and window[0] <= cutoff:
            window.popleft()

        if len(window) >= safe_limit:
            oldest = window[0]
            retry_after = max(1, math.ceil((oldest + float(window_seconds)) - current))
            return False, 0, retry_after

        window.append(current)
        remaining = max(0, safe_limit - len(window))
        return True, remaining, 0

    def reset(self) -> None:
        self._buckets.clear()


def classify_rate_limit_bucket(path: str) -> tuple[str, int] | None:
    """Map an HTTP request path to a ``(bucket_name, per_minute_limit)`` pair."""
    if path in _EXEMPT_PATHS:
        return None
    prefix = settings.api_v1_prefix.rstrip("/")
    if not path.startswith(prefix):
        return None
    rel = path[len(prefix):]
    if rel.startswith("/auth/"):
        return ("auth", settings.rate_limit_auth_per_minute)
    if (
        rel.startswith("/content/generate")
        or rel.endswith("/video")
        or rel.startswith("/automation/execute")
        or "/commands" in rel
    ):
        return ("ai", settings.rate_limit_ai_per_minute)
    return ("api", settings.rate_limit_per_minute)


rate_limiter = SlidingWindowRateLimiter()
