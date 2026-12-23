from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.saved_content_repository import (
    SavedContentRepository,
    get_saved_content_repository,
)
from app.repositories.user_repository import UserRepository, get_user_repository
from app.services.content.shared_content_service import (
    FetchedMetadata,
    SharedContentService,
    get_shared_content_service,
    is_safe_public_url,
    normalize_url_and_detect_provider,
)
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-phase3-shared-secret-key-at-least-32-chars"


def _setup(monkeypatch, *, accessible: bool = True):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    saved_repo = SavedContentRepository(fake_db)

    async def fake_fetcher(url: str, provider: str) -> FetchedMetadata:
        if not accessible:
            return FetchedMetadata(accessible=False, extra={"reason": "fetch_unavailable"})
        if provider == "youtube":
            return FetchedMetadata(
                title="Calm Deep Space Documentary",
                creator="Space Calm Channel",
                accessible=True,
                extra={"source": "youtube_oembed"},
            )
        if provider == "spotify":
            return FetchedMetadata(
                title="Nightly History Sleep Podcast",
                creator="Spotify",
                accessible=True,
                extra={"source": "spotify_oembed"},
            )
        return FetchedMetadata(
            title="Breaking news horror debate",
            description="Loud shocking argument tonight",
            accessible=True,
            extra={"source": "opengraph"},
        )

    service = SharedContentService(
        saved_repo=saved_repo,
        content_repo=content_repo,
        user_repo=user_repo,
        metadata_fetcher=fake_fetcher,
    )

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_saved_content_repository] = lambda: saved_repo
    app.dependency_overrides[get_shared_content_service] = lambda: service

    client = TestClient(app)
    reg1 = client.post(
        "/api/v1/auth/register",
        json={"email": "share1@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    reg2 = client.post(
        "/api/v1/auth/register",
        json={"email": "share2@sleepflow.app", "password": "calm-password-2", "display_name": "Maya"},
    )
    headers1 = {"Authorization": f"Bearer {reg1.json()['access_token']}"}
    headers2 = {"Authorization": f"Bearer {reg2.json()['access_token']}"}
    return client, headers1, headers2, fake_db


def test_shared_and_saved_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.post("/api/v1/content/shared", json={"shared_text": "hi"}).status_code == 401
    assert client.get("/api/v1/content/saved").status_code == 401
    assert client.post("/api/v1/content/saved", json={"title": "note"}).status_code == 401
    assert client.patch("/api/v1/content/saved/00000000-0000-0000-0000-000000000001", json={}).status_code == 401
    assert client.delete("/api/v1/content/saved/00000000-0000-0000-0000-000000000001").status_code == 401


def test_ssrf_guard_and_provider_normalization():
    assert is_safe_public_url("https://www.youtube.com/watch?v=abc123") is True
    assert is_safe_public_url("http://127.0.0.1:8000/secret") is False
    assert is_safe_public_url("http://192.168.1.1/admin") is False
    assert is_safe_public_url("http://localhost/health") is False
    assert is_safe_public_url("http://printer.local/") is False

    norm_yt, prov_yt, pid_yt, ctype_yt, cap_yt = normalize_url_and_detect_provider(
        "https://www.youtube.com/watch?v=xyz789&utm_source=share&si=tracking123"
    )
    assert prov_yt == "youtube" and pid_yt == "xyz789" and ctype_yt == "video"
    assert cap_yt.value == "external_handoff"
    assert "utm_source" not in norm_yt and "si=" not in norm_yt

    _, prov_sp, pid_sp, ctype_sp, _ = normalize_url_and_detect_provider(
        "https://open.spotify.com/episode/ep42?si=abc"
    )
    assert prov_sp == "spotify" and pid_sp == "ep42" and ctype_sp == "podcast"

    _, prov_rd, pid_rd, ctype_rd, cap_rd = normalize_url_and_detect_provider(
        "https://www.reddit.com/r/space/comments/r123/quiet_stars/"
    )
    assert prov_rd == "reddit" and pid_rd == "r123" and ctype_rd == "post" and cap_rd.value == "read_aloud"


def test_share_providers_dedup_consent_isolation_and_profile_delete(monkeypatch):
    client, headers1, headers2, fake_db = _setup(monkeypatch, accessible=True)
    try:
        # Reject forbidden URL schemes
        bad = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "javascript:alert(1)"},
        )
        assert bad.status_code == 422
        bad_file = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "file:///etc/passwd"},
        )
        assert bad_file.status_code == 422

        # Share YouTube URL with default consent=False -> does NOT add to user_interests
        yt = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"shared_text": "Check this out https://www.youtube.com/watch?v=space1&utm_source=x"},
        )
        assert yt.status_code == 201
        yt_body = yt.json()
        assert yt_body["provider"] == "youtube"
        assert yt_body["category"] == "space_and_astronomy"
        assert yt_body["bedtime_suitability"] == "high"
        assert yt_body["influence_recommendations"] is False
        assert yt_body["is_duplicate"] is False
        saved_id = yt_body["saved_id"]

        interests_before = client.get("/api/v1/profile/interests", headers=headers1).json()
        assert interests_before["interests"] == []

        # Sharing same video with different tracking param detects duplicate
        dup = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "https://www.youtube.com/watch?v=space1&si=different"},
        )
        assert dup.status_code == 201
        assert dup.json()["is_duplicate"] is True
        assert dup.json()["saved_id"] == saved_id

        # Explicit consent via PATCH DOES evolve user_interests
        confirm = client.patch(
            f"/api/v1/content/saved/{saved_id}",
            headers=headers1,
            json={"influence_recommendations": True, "user_confirmed_topics": True, "topics": ["space", "stars"]},
        )
        assert confirm.status_code == 200
        assert confirm.json()["influence_recommendations"] is True
        assert confirm.json()["user_confirmed_topics"] is True
        interests_after = client.get("/api/v1/profile/interests", headers=headers1).json()
        assert "space_and_astronomy" in interests_after["interests"]

        # Share Spotify podcast
        sp = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "https://open.spotify.com/episode/ep99"},
        )
        assert sp.status_code == 201
        assert sp.json()["provider"] == "spotify"
        assert sp.json()["content_type"] == "podcast"

        # Stimulating article flagged low suitability
        web = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "https://example.com/news-story"},
        )
        assert web.status_code == 201
        assert web.json()["bedtime_suitability"] == "low"

        # Cross-user isolation: user2 cannot edit/delete user1's item
        assert client.patch(
            f"/api/v1/content/saved/{saved_id}",
            headers=headers2,
            json={"title": "Hijack"},
        ).status_code == 404
        assert client.delete(
            f"/api/v1/content/saved/{saved_id}",
            headers=headers2,
        ).status_code == 404

        listed = client.get("/api/v1/content/saved", headers=headers1)
        assert listed.status_code == 200 and listed.json()["total"] == 3

        # Deleting user1's profile deletes saved_content records too
        deleted_prof = client.delete("/api/v1/profile", headers=headers1)
        assert deleted_prof.status_code == 200
        assert len(fake_db["saved_content"]._docs) == 0
    finally:
        app.dependency_overrides.clear()


def test_inaccessible_metadata_still_saves_gracefully(monkeypatch):
    client, headers1, _, _ = _setup(monkeypatch, accessible=False)
    try:
        res = client.post(
            "/api/v1/content/shared",
            headers=headers1,
            json={"url": "https://example.com/paywalled-article", "title": "Calm Essay"},
        )
        assert res.status_code == 201
        body = res.json()
        assert body["metadata_accessible"] is False
        assert body["title"] == "Calm Essay"
    finally:
        app.dependency_overrides.clear()
