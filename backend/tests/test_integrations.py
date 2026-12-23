"""Tests for Universal Phase 5: provider registry, Fernet token crypto, RSS & OAuth."""

from datetime import datetime, timedelta, timezone
from uuid import uuid4

import pytest
from cryptography.fernet import Fernet
from fastapi.testclient import TestClient

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError, UnauthorizedError
from app.core.token_crypto import (
    TokenCipher,
    create_oauth_state_token,
    verify_oauth_state_token,
)
from app.integrations.base_provider import OAuthTokenBundle
from app.integrations.registry import ProviderRegistry, get_provider_registry
from app.integrations.rss_podcast_provider import RssPodcastProvider
from app.integrations.sleepflow_provider import SleepFlowNativeProvider
from app.integrations.spotify.provider import SpotifyProvider
from app.integrations.youtube.provider import YouTubeProvider
from app.main import app
from app.repositories.integration_repository import (
    IntegrationRepository,
    get_integration_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-phase5-integrations-secret-key-32-chars"

SAMPLE_RSS_XML = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
  <channel>
    <title>Quiet Cosmos Podcast</title>
    <language>en-us</language>
    <item>
      <title>Drifting Through Saturn's Rings</title>
      <description><![CDATA[<p>A gentle astronomy walk through icy moons.</p>]]></description>
      <guid>ep-saturn-01</guid>
      <link>https://podcasts.example.com/episodes/saturn</link>
      <itunes:author>Mira Patel</itunes:author>
      <itunes:duration>22:30</itunes:duration>
      <enclosure url="https://cdn.example.com/audio/saturn.mp3" type="audio/mpeg" />
    </item>
    <item>
      <title>Rain Over Kyoto Temples</title>
      <description>Soft nocturnal soundscape and history.</description>
      <guid>ep-kyoto-02</guid>
      <link>https://podcasts.example.com/episodes/kyoto</link>
      <itunes:duration>1800</itunes:duration>
      <enclosure url="https://cdn.example.com/audio/kyoto.mp3" type="audio/mpeg" />
    </item>
  </channel>
</rss>
"""


def _setup(monkeypatch, *, youtube_configured=False, spotify_configured=False, feed_xml=SAMPLE_RSS_XML):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    monkeypatch.setattr(settings, "token_encryption_key", Fernet.generate_key().decode("utf-8"))
    monkeypatch.setattr(
        settings, "youtube_client_id", "yt-client-id" if youtube_configured else ""
    )
    monkeypatch.setattr(
        settings, "youtube_client_secret", "yt-client-secret" if youtube_configured else ""
    )
    monkeypatch.setattr(
        settings, "spotify_client_id", "sp-client-id" if spotify_configured else ""
    )
    monkeypatch.setattr(
        settings, "spotify_client_secret", "sp-client-secret" if spotify_configured else ""
    )

    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    integration_repo = IntegrationRepository(fake_db)

    async def fake_feed_fetcher(url: str) -> str:
        return feed_xml

    async def fake_yt_exchange(code: str, redirect_uri: str) -> OAuthTokenBundle:
        return OAuthTokenBundle(
            access_token="yt-secret-access-token-12345",
            refresh_token="yt-secret-refresh-token-67890",
            expires_at=datetime.now(timezone.utc) + timedelta(hours=1),
            scopes=("https://www.googleapis.com/auth/youtube.readonly",),
            display_label="YouTube Account",
        )

    async def fake_sp_exchange(code: str, redirect_uri: str) -> OAuthTokenBundle:
        return OAuthTokenBundle(
            access_token="sp-secret-access-token-abcde",
            refresh_token="sp-secret-refresh-token-fghij",
            expires_at=datetime.now(timezone.utc) + timedelta(hours=1),
            scopes=("user-library-read", "user-read-recently-played"),
            display_label="Spotify Account",
        )

    registry = ProviderRegistry(
        [
            SleepFlowNativeProvider(),
            RssPodcastProvider(feed_fetcher=fake_feed_fetcher),
            YouTubeProvider(token_exchanger=fake_yt_exchange),
            SpotifyProvider(token_exchanger=fake_sp_exchange),
        ]
    )

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_integration_repository] = lambda: integration_repo
    app.dependency_overrides[get_provider_registry] = lambda: registry
    return TestClient(app), fake_db


def _teardown():
    app.dependency_overrides.clear()


def _register_and_headers(client: TestClient, email: str) -> dict[str, str]:
    resp = client.post(
        "/api/v1/auth/register",
        json={"email": email, "password": "StrongPassword123!", "display_name": "Tester"},
    )
    assert resp.status_code == 201, resp.text
    token = resp.json()["access_token"]
    return {"Authorization": f"Bearer {token}"}


def test_integrations_require_authentication(monkeypatch):
    client, _ = _setup(monkeypatch)
    try:
        assert client.get("/api/v1/integrations").status_code == 401
        assert client.get("/api/v1/integrations/youtube/capabilities").status_code == 401
        assert (
            client.post("/api/v1/integrations/rss_podcast/authorize", json={"feed_url": "https://example.com/a.xml"}).status_code
            == 401
        )
        assert client.post("/api/v1/integrations/rss_podcast/discover", json={}).status_code == 401
        assert client.delete("/api/v1/integrations/rss_podcast").status_code == 401
    finally:
        _teardown()


def test_list_integrations_and_capabilities_never_expose_tokens(monkeypatch):
    client, _ = _setup(monkeypatch)
    try:
        headers = _register_and_headers(client, "alice@sleepflow.dev")
        resp = client.get("/api/v1/integrations", headers=headers)
        assert resp.status_code == 200
        body = resp.json()
        assert body["total"] == 4
        by_key = {item["provider"]: item for item in body["items"]}
        assert set(by_key.keys()) == {"sleepflow", "rss_podcast", "youtube", "spotify"}
        assert by_key["sleepflow"]["connection_status"] == "connected"
        assert by_key["youtube"]["is_configured"] is False
        assert by_key["spotify"]["is_configured"] is False
        assert any("background audio" in lim.lower() for lim in by_key["youtube"]["limitations"])
        assert any("premium" in lim.lower() for lim in by_key["spotify"]["limitations"])
        for item in body["items"]:
            assert "encrypted_access_token" not in item
            assert "encrypted_refresh_token" not in item

        cap = client.get("/api/v1/integrations/youtube/capabilities", headers=headers)
        assert cap.status_code == 200
        assert cap.json()["playback_mode"] == "external_handoff"

        missing = client.get("/api/v1/integrations/nonexistent/capabilities", headers=headers)
        assert missing.status_code == 404
    finally:
        _teardown()


def test_token_cipher_roundtrip_and_errors(monkeypatch):
    key = Fernet.generate_key().decode("utf-8")
    cipher = TokenCipher(secret_override=key)
    secret = "super-sensitive-oauth-token"
    encrypted = cipher.encrypt(secret)
    assert encrypted != secret
    assert cipher.decrypt(encrypted) == secret

    other = TokenCipher(secret_override=Fernet.generate_key().decode("utf-8"))
    with pytest.raises(UnauthorizedError):
        other.decrypt(encrypted)

    monkeypatch.setattr(settings, "token_encryption_key", "")
    monkeypatch.setattr(settings, "jwt_secret_key", "")
    with pytest.raises(ServiceUnavailableError):
        TokenCipher().encrypt("hello")

    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    uid = uuid4()
    state = create_oauth_state_token(uid, "youtube")
    assert verify_oauth_state_token(state, expected_provider="youtube") == uid
    with pytest.raises(UnauthorizedError):
        verify_oauth_state_token(state, expected_provider="spotify")


def test_rss_podcast_ssrf_xxe_connect_discover_and_disconnect(monkeypatch):
    client, _ = _setup(monkeypatch)
    try:
        headers = _register_and_headers(client, "rss@sleepflow.dev")

        # SSRF blocks loopback & private RFC1918
        for bad_url in ("http://127.0.0.1/feed.xml", "http://10.0.0.1/feed.xml", "http://localhost/feed.xml"):
            bad = client.post(
                "/api/v1/integrations/rss_podcast/authorize",
                headers=headers,
                json={"feed_url": bad_url},
            )
            assert bad.status_code == 422

        # Connect valid public RSS feed
        ok = client.post(
            "/api/v1/integrations/rss_podcast/authorize",
            headers=headers,
            json={"feed_url": "https://podcasts.example.com/quiet.xml"},
        )
        assert ok.status_code == 200, ok.text
        assert ok.json()["status"] == "connected"
        assert ok.json()["episode_count"] == 2
        assert ok.json()["display_label"] == "Quiet Cosmos Podcast"

        # Discover & filter episodes
        disc = client.post(
            "/api/v1/integrations/rss_podcast/discover",
            headers=headers,
            json={"limit": 5},
        )
        assert disc.status_code == 200
        assert disc.json()["total"] == 2
        assert disc.json()["items"][0]["duration_seconds"] == 1350

        filtered = client.post(
            "/api/v1/integrations/rss_podcast/discover",
            headers=headers,
            json={"query": "kyoto", "limit": 5},
        )
        assert filtered.status_code == 200
        assert filtered.json()["total"] == 1

        # Disconnect cleanly
        dis = client.delete("/api/v1/integrations/rss_podcast", headers=headers)
        assert dis.status_code == 200
        assert dis.json()["disconnected"] is True

        # Discover after disconnect returns 404
        after = client.post(
            "/api/v1/integrations/rss_podcast/discover",
            headers=headers,
            json={},
        )
        assert after.status_code == 404
    finally:
        _teardown()


def test_rss_podcast_blocks_xxe_doctype(monkeypatch):
    xxe_xml = '<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><rss></rss>'
    client, _ = _setup(monkeypatch, feed_xml=xxe_xml)
    try:
        headers = _register_and_headers(client, "xxe@sleepflow.dev")
        resp = client.post(
            "/api/v1/integrations/rss_podcast/authorize",
            headers=headers,
            json={"feed_url": "https://podcasts.example.com/evil.xml"},
        )
        assert resp.status_code == 422
    finally:
        _teardown()


def test_oauth_unconfigured_returns_503(monkeypatch):
    client, _ = _setup(monkeypatch, youtube_configured=False, spotify_configured=False)
    try:
        headers = _register_and_headers(client, "unconf@sleepflow.dev")
        assert (
            client.post("/api/v1/integrations/youtube/authorize", headers=headers, json={}).status_code
            == 503
        )
        assert (
            client.post("/api/v1/integrations/spotify/authorize", headers=headers, json={}).status_code
            == 503
        )
    finally:
        _teardown()


def test_oauth_encrypted_storage_state_validation_isolation_and_profile_cascade(monkeypatch):
    client, fake_db = _setup(monkeypatch, youtube_configured=True, spotify_configured=True)
    try:
        alice_headers = _register_and_headers(client, "alice.oauth@sleepflow.dev")
        bob_headers = _register_and_headers(client, "bob.oauth@sleepflow.dev")

        # Authorize YouTube
        auth = client.post(
            "/api/v1/integrations/youtube/authorize",
            headers=alice_headers,
            json={},
        )
        assert auth.status_code == 200
        data = auth.json()
        assert data["status"] == "authorization_required"
        assert "accounts.google.com/o/oauth2/v2/auth" in data["authorization_url"]
        state = data["state"]

        # Tampered/mismatched state rejected
        bad_provider = client.get(
            "/api/v1/integrations/spotify/callback",
            params={"code": "abc", "state": state},
        )
        assert bad_provider.status_code == 401

        # Valid callback stores Fernet-encrypted tokens
        cb = client.get(
            "/api/v1/integrations/youtube/callback",
            params={"code": "oauth-code-ok", "state": state},
        )
        assert cb.status_code == 200
        assert cb.json()["connection_status"] == "connected"

        # Verify raw DB holds ciphertext, not plaintext
        stored = fake_db["connected_accounts"]._docs[0]
        assert stored["encrypted_access_token"] != "yt-secret-access-token-12345"
        assert stored["encrypted_refresh_token"] != "yt-secret-refresh-token-67890"
        assert "yt-secret-access-token-12345" not in str(cb.json())

        # Alice sees connected, Bob does not (cross-user isolation)
        alice_item = client.get("/api/v1/integrations/youtube", headers=alice_headers).json()
        bob_item = client.get("/api/v1/integrations/youtube", headers=bob_headers).json()
        assert alice_item["connection_status"] == "connected"
        assert "encrypted_access_token" not in alice_item
        assert bob_item["connection_status"] == "not_connected"

        # Profile deletion cascades to connected_accounts
        del_resp = client.delete("/api/v1/profile", headers=alice_headers)
        assert del_resp.status_code == 200
        assert len(fake_db["connected_accounts"]._docs) == 0
    finally:
        _teardown()
