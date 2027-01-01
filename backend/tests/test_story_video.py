"""Tests for story-based video generation (Ambient Story Cinema + Veo adapter)."""

import base64
from uuid import uuid4

import httpx
from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.user_repository import UserRepository, get_user_repository
from app.repositories.video_repository import VideoRepository, get_video_repository
from app.services.ai.factory import get_ai_provider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.storage.provider import LocalDiskStorageProvider
from app.services.video.scene_image_generator import GeminiSceneImageGenerator
from app.services.video.storyboard import build_story_scenes
from app.services.video.veo_provider import VeoVideoProvider
from app.services.video.video_service import StoryVideoService, get_story_video_service
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-story-video-secret-key-at-least-32-chars"


def _setup(monkeypatch, *, veo_handler=None, video_provider="ambient_cinema"):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    monkeypatch.setattr(settings, "video_provider", video_provider)
    monkeypatch.setattr(settings, "video_allow_storyboard_fallback", True)
    monkeypatch.setattr(settings, "gemini_api_key", "test-gemini-key" if veo_handler else "")

    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    video_repo = VideoRepository(fake_db)
    veo = (
        VeoVideoProvider(
            api_key="test-gemini-key",
            transport=httpx.MockTransport(veo_handler),
        )
        if veo_handler is not None
        else None
    )
    video_service = StoryVideoService(
        content_repo=content_repo,
        video_repo=video_repo,
        veo_provider=veo,
    )

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_video_repository] = lambda: video_repo
    app.dependency_overrides[get_ai_provider] = lambda: LocalCalmAIProvider()
    app.dependency_overrides[get_story_video_service] = lambda: video_service
    return TestClient(app), fake_db, content_repo


def _teardown():
    app.dependency_overrides.clear()


def _register_and_headers(client: TestClient, email: str) -> dict[str, str]:
    resp = client.post(
        "/api/v1/auth/register",
        json={"email": email, "password": "StrongPassword123!", "display_name": "Dreamer"},
    )
    assert resp.status_code == 201, resp.text
    return {"Authorization": f"Bearer {resp.json()['access_token']}"}


def test_video_routes_require_auth(monkeypatch):
    client, _, _ = _setup(monkeypatch)
    try:
        random_id = str(uuid4())
        assert client.get("/api/v1/content/videos").status_code == 401
        assert client.get(f"/api/v1/content/{random_id}/video").status_code == 401
        assert client.post(f"/api/v1/content/{random_id}/video", json={}).status_code == 401
    finally:
        _teardown()


def test_bilingual_storyboard_scenes_match_chunks_and_palettes():
    en_scenes = build_story_scenes(
        title="Drifting Through Saturn's Nebula",
        category="space_and_astronomy",
        language_code="en",
        chunk_texts=[
            "The starfield glows quietly past distant planets and galaxies.",
            "Rain taps gently on a warm lantern window.",
        ],
        total_duration_seconds=240,
    )
    assert len(en_scenes) == 2
    assert en_scenes[0].atmosphere.value == "cosmic_nebula"
    assert en_scenes[1].atmosphere.value == "lantern_rain"
    assert all(len(s.palette) == 3 and s.palette[0].startswith("#") for s in en_scenes)
    assert all(s.duration_seconds == 120 for s in en_scenes)

    hi_scenes = build_story_scenes(
        title="चाँदनी में शांत सागर",
        category="nature_and_wildlife",
        language_code="hi",
        chunk_texts=["शांत समुद्र और धीरे बहती लहरें मन को सुकून देती हैं।"],
        total_duration_seconds=180,
    )
    assert len(hi_scenes) == 1
    assert hi_scenes[0].atmosphere.value == "ocean_drift"
    assert "सागर" in hi_scenes[0].scene_title


def test_ambient_video_generation_caching_curated_and_isolation(monkeypatch):
    client, fake_db, content_repo = _setup(monkeypatch)
    try:
        alice = _register_and_headers(client, "alice.video@sleepflow.dev")
        bob = _register_and_headers(client, "bob.video@sleepflow.dev")

        gen = client.post(
            "/api/v1/content/generate",
            headers=alice,
            json={"category": "space_and_astronomy", "allow_cache": False},
        )
        assert gen.status_code == 200, gen.text
        story_id = gen.json()["content"]["content_id"]
        chunk_count = len(gen.json()["chunks"])

        # Unknown content returns 404
        assert (
            client.post(f"/api/v1/content/{uuid4()}/video", headers=alice, json={}).status_code
            == 404
        )

        # Generate Ambient Story Cinema for AI story
        v1 = client.post(
            f"/api/v1/content/{story_id}/video",
            headers=alice,
            json={"render_mode": "auto", "aspect_ratio": "16:9"},
        )
        assert v1.status_code == 200, v1.text
        body = v1.json()
        assert body["render_mode"] == "ambient_cinema"
        assert body["status"] == "ready"
        assert body["video_url"] is None
        assert len(body["scenes"]) == chunk_count

        # Cache hit returns same video_id
        v2 = client.post(f"/api/v1/content/{story_id}/video", headers=alice, json={})
        assert v2.status_code == 200
        assert v2.json()["video_id"] == body["video_id"]

        # GET /videos list works (no UUID collision with /{content_id})
        listed = client.get("/api/v1/content/videos", headers=alice)
        assert listed.status_code == 200
        assert listed.json()["total"] == 1

        # Cross-user isolation
        assert client.get(f"/api/v1/content/{story_id}/video", headers=bob).status_code == 404

        # Profile delete cascades to story_videos
        assert client.delete("/api/v1/profile", headers=alice).status_code == 200
        assert len(fake_db["story_videos"]._docs) == 0
    finally:
        _teardown()


def test_veo_long_running_poll_and_fallback_disclosure(monkeypatch):
    state = {"mode": "ok", "polls": 0}

    def handler(request: httpx.Request) -> httpx.Response:
        if state["mode"] == "forbidden":
            return httpx.Response(403, json={"error": {"message": "Veo billing required"}})
        if request.method == "POST":
            assert request.headers.get("x-goog-api-key") == "test-gemini-key"
            return httpx.Response(
                200,
                json={"name": "models/veo-2.0-generate-001/operations/op-123", "done": False},
            )
        state["polls"] += 1
        return httpx.Response(
            200,
            json={
                "name": "models/veo-2.0-generate-001/operations/op-123",
                "done": True,
                "response": {
                    "generateVideoResponse": {
                        "generatedSamples": [
                            {"video": {"uri": "https://cdn.example.com/veo-calm.mp4"}}
                        ]
                    }
                },
            },
        )

    client, _, _ = _setup(monkeypatch, veo_handler=handler, video_provider="veo")
    try:
        headers = _register_and_headers(client, "veo@sleepflow.dev")
        gen = client.post(
            "/api/v1/content/generate",
            headers=headers,
            json={"category": "nature_and_wildlife", "allow_cache": False},
        )
        story_id = gen.json()["content"]["content_id"]

        # Start Veo render -> rendering
        started = client.post(
            f"/api/v1/content/{story_id}/video",
            headers=headers,
            json={"render_mode": "veo_clip"},
        )
        assert started.status_code == 200, started.text
        assert started.json()["status"] == "rendering"
        assert started.json()["provider"] == "veo"

        # Poll GET -> transitions to ready with MP4 URI
        polled = client.get(f"/api/v1/content/{story_id}/video", headers=headers)
        assert polled.status_code == 200
        assert polled.json()["status"] == "ready"
        assert polled.json()["video_url"] == "https://cdn.example.com/veo-calm.mp4"
        assert state["polls"] == 1

        # Veo 403 -> graceful fallback to ambient_cinema with honest disclosure
        state["mode"] = "forbidden"
        fb = client.post(
            f"/api/v1/content/{story_id}/video",
            headers=headers,
            json={"render_mode": "veo_clip", "force_regenerate": True},
        )
        assert fb.status_code == 200
        assert fb.json()["render_mode"] == "ambient_cinema"
        assert fb.json()["status"] == "ready"
        assert "Ambient Story Cinema" in (fb.json()["disclosure"] or "")
    finally:
        _teardown()


def test_scene_image_fallback_caching_and_veo_stream_proxy(monkeypatch, tmp_path):
    calls = {"img_primary": 0, "img_fallback": 0, "stream_auth": None}
    png_bytes = b"\x89PNG\r\n\x1a\nfake-png-scene"
    png_b64 = base64.b64encode(png_bytes).decode("ascii")
    mp4_bytes = b"\x00\x00\x00\x18ftypmp42fake-veo-mp4"

    def img_handler(request: httpx.Request) -> httpx.Response:
        if "gemini-2.5-flash-image" in str(request.url):
            calls["img_primary"] += 1
            return httpx.Response(404, json={"error": {"message": "Not found"}})
        calls["img_fallback"] += 1
        return httpx.Response(
            200,
            json={
                "candidates": [
                    {
                        "content": {
                            "parts": [
                                {"text": "Painted night sky"},
                                {"inlineData": {"mimeType": "image/png", "data": png_b64}},
                            ]
                        }
                    }
                ]
            },
        )

    def veo_handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(
            200,
            json={
                "name": "models/veo-2.0-generate-001/operations/op-ready",
                "done": True,
                "response": {
                    "generateVideoResponse": {
                        "generatedSamples": [
                            {
                                "video": {
                                    "uri": "https://generativelanguage.googleapis.com/v1beta/files/veo-1:download"
                                }
                            }
                        ]
                    }
                },
            },
        )

    def stream_handler(request: httpx.Request) -> httpx.Response:
        calls["stream_auth"] = request.headers.get("x-goog-api-key")
        return httpx.Response(200, headers={"content-type": "video/mp4"}, content=mp4_bytes)

    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    monkeypatch.setattr(settings, "gemini_api_key", "server-only-gemini-key")
    monkeypatch.setattr(settings, "video_provider", "veo")
    monkeypatch.setattr(settings, "video_generate_scene_images", True)

    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    video_repo = VideoRepository(fake_db)
    service = StoryVideoService(
        content_repo=content_repo,
        video_repo=video_repo,
        veo_provider=VeoVideoProvider(
            api_key="server-only-gemini-key",
            transport=httpx.MockTransport(veo_handler),
        ),
        storage_provider=LocalDiskStorageProvider(tmp_path),
        scene_image_generator=GeminiSceneImageGenerator(
            api_key="server-only-gemini-key",
            transport=httpx.MockTransport(img_handler),
        ),
        stream_transport=httpx.MockTransport(stream_handler),
    )

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_video_repository] = lambda: video_repo
    app.dependency_overrides[get_ai_provider] = lambda: LocalCalmAIProvider()
    app.dependency_overrides[get_story_video_service] = lambda: service

    try:
        client = TestClient(app)
        headers = _register_and_headers(client, "media@sleepflow.dev")
        story_id = client.post(
            "/api/v1/content/generate",
            headers=headers,
            json={"category": "space_and_astronomy", "allow_cache": False},
        ).json()["content"]["content_id"]

        video = client.post(
            f"/api/v1/content/{story_id}/video",
            headers=headers,
            json={"render_mode": "veo_clip"},
        )
        assert video.status_code == 200, video.text
        body = video.json()
        assert body["stream_url"] == f"/api/v1/content/{story_id}/video/stream"
        assert body["scenes"][0]["image_url"] == f"/api/v1/content/{story_id}/video/scenes/0/image"

        # First image fetch calls Gemini (404 primary -> 200 fallback) and caches bytes.
        img1 = client.get(f"/api/v1/content/{story_id}/video/scenes/0/image", headers=headers)
        assert img1.status_code == 200
        assert img1.headers["content-type"] == "image/png"
        assert img1.content == png_bytes
        assert calls["img_primary"] == 1
        assert calls["img_fallback"] == 1

        # Second fetch serves directly from disk cache without re-calling Gemini.
        img2 = client.get(f"/api/v1/content/{story_id}/video/scenes/0/image", headers=headers)
        assert img2.status_code == 200
        assert img2.content == png_bytes
        assert calls["img_fallback"] == 1

        # Stream proxy attaches server-side Gemini API key and returns MP4 bytes.
        stream = client.get(f"/api/v1/content/{story_id}/video/stream", headers=headers)
        assert stream.status_code == 200
        assert stream.headers["content-type"] == "video/mp4"
        assert stream.content == mp4_bytes
        assert calls["stream_auth"] == "server-only-gemini-key"
    finally:
        _teardown()
