"""Universal Phase 8: production hardening tests (security headers, rate limit, secret hygiene)."""

from fastapi.testclient import TestClient

from app.core.config import settings
from app.core.rate_limit import SlidingWindowRateLimiter, rate_limiter
from app.main import app


def test_sliding_window_rate_limiter_unit():
    limiter = SlidingWindowRateLimiter()
    allowed1, rem1, retry1 = limiter.check("k", limit=2, window_seconds=60, now=100.0)
    assert allowed1 is True and rem1 == 1 and retry1 == 0

    allowed2, rem2, retry2 = limiter.check("k", limit=2, window_seconds=60, now=110.0)
    assert allowed2 is True and rem2 == 0 and retry2 == 0

    allowed3, rem3, retry3 = limiter.check("k", limit=2, window_seconds=60, now=120.0)
    assert allowed3 is False and rem3 == 0 and retry3 == 40

    # After oldest timestamp leaves window, requests are allowed again.
    allowed4, rem4, retry4 = limiter.check("k", limit=2, window_seconds=60, now=161.0)
    assert allowed4 is True and rem4 == 0 and retry4 == 0

    limiter.reset()
    allowed5, rem5, _ = limiter.check("k", limit=2, window_seconds=60, now=161.0)
    assert allowed5 is True and rem5 == 1


def test_security_headers_present_on_health_and_api_routes():
    client = TestClient(app)

    health = client.get("/health")
    assert health.status_code == 200
    assert health.headers["X-Content-Type-Options"] == "nosniff"
    assert health.headers["X-Frame-Options"] == "DENY"
    assert health.headers["Referrer-Policy"] == "no-referrer"

    api_resp = client.get("/api/v1/profile")
    assert api_resp.status_code == 401
    assert api_resp.headers["X-Content-Type-Options"] == "nosniff"
    assert api_resp.headers["X-Frame-Options"] == "DENY"
    assert api_resp.headers["Referrer-Policy"] == "no-referrer"
    assert api_resp.headers["Cache-Control"] == "no-store"


def test_rate_limiter_middleware_enforces_429_and_exempts_health(monkeypatch):
    monkeypatch.setattr(settings, "rate_limit_enabled", True)
    monkeypatch.setattr(settings, "rate_limit_auth_per_minute", 2)
    rate_limiter.reset()
    client = TestClient(app)

    r1 = client.post("/api/v1/auth/login", json={"email": "a@b.com", "password": "wrong"})
    r2 = client.post("/api/v1/auth/login", json={"email": "a@b.com", "password": "wrong"})
    r3 = client.post("/api/v1/auth/login", json={"email": "a@b.com", "password": "wrong"})

    assert r1.status_code != 429
    assert r2.status_code != 429
    assert r3.status_code == 429
    body = r3.json()
    assert body["error"]["code"] == "rate_limit_exceeded"
    assert body["error"]["request_id"] == r3.headers["X-Request-ID"]
    assert int(r3.headers["Retry-After"]) >= 1
    assert r3.headers["X-RateLimit-Remaining"] == "0"
    assert r3.headers["Cache-Control"] == "no-store"

    # Health probe remains exempt even after auth bucket is exhausted.
    assert client.get("/health").status_code == 200


def test_secret_hygiene_on_readiness_and_openapi(monkeypatch):
    sentinel_secrets = {
        "mongodb_uri": "mongodb+srv://sentinel-user:sentinel-pass@cluster.example.net/db",
        "jwt_secret_key": "sentinel-jwt-secret-value-at-least-32-chars",
        "gemini_api_key": "sentinel-gemini-api-key-value",
        "token_encryption_key": "sentinel-fernet-override-key-32-chars-min",
        "youtube_api_key": "sentinel-youtube-api-key-value",
    }
    for attr, val in sentinel_secrets.items():
        monkeypatch.setattr(settings, attr, val)

    client = TestClient(app)
    ready_text = client.get("/health/ready").text
    openapi_text = client.get("/openapi.json").text

    for val in sentinel_secrets.values():
        assert val not in ready_text
        assert val not in openapi_text
