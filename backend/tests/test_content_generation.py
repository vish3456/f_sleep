import asyncio
import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError
from app.main import app
from app.repositories.content_repository import ContentRepository, get_content_repository
from app.repositories.user_repository import UserRepository, get_user_repository
from app.services.ai.factory import get_ai_provider
from app.services.ai.gemini_provider import GeminiAIProvider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.ai.provider import (
    AIProvider,
    ContentGenerationRequest,
    GeneratedContentDraft,
)
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint3-content-secret-key-at-least-32-chars"


def _setup(monkeypatch, ai_provider: AIProvider | None = None):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    content_repo = ContentRepository(fake_db)
    provider = ai_provider or LocalCalmAIProvider()

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_content_repository] = lambda: content_repo
    app.dependency_overrides[get_ai_provider] = lambda: provider

    client = TestClient(app)
    reg = client.post(
        "/api/v1/auth/register",
        json={"email": "listener@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}
    client.post(
        "/api/v1/profile/interests",
        headers=headers,
        json={"interests": ["mythology", "history"]},
    )
    return client, headers, fake_db


def test_content_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    assert client.post("/api/v1/content/generate", json={}).status_code == 401
    assert client.get("/api/v1/content").status_code == 401
    assert client.post("/api/v1/content/search", json={}).status_code == 401


def test_generate_cache_detail_list_and_search(monkeypatch):
    client, headers, fake_db = _setup(monkeypatch)
    try:
        gen = client.post("/api/v1/content/generate", headers=headers, json={})
        assert gen.status_code == 200
        body = gen.json()
        assert body["cache_hit"] is False
        assert body["provider"] == "local_template"
        assert body["content"]["category"] in {"mythology", "history"}
        assert len(body["chunks"]) >= 6
        total_words = sum(len(c["chunk_text"].split()) for c in body["chunks"])
        assert total_words >= 350
        assert (body["content"]["duration_seconds"] or 0) >= 180
        content_id = body["content"]["content_id"]

        # Job succeeded & chunks approved in MongoDB double
        assert len(fake_db["generation_jobs"]._docs) == 1
        assert fake_db["generation_jobs"]._docs[0]["status"] == "succeeded"

        # Second identical request hits cache
        cached = client.post("/api/v1/content/generate", headers=headers, json={"allow_cache": True})
        assert cached.status_code == 200
        assert cached.json()["cache_hit"] is True
        assert cached.json()["content"]["content_id"] == content_id

        # Custom topic bypasses cache and generates a new item
        custom = client.post(
            "/api/v1/content/generate",
            headers=headers,
            json={"topic": "lantern boats on a quiet river", "category": "mystery"},
        )
        assert custom.status_code == 200
        assert custom.json()["cache_hit"] is False
        assert custom.json()["content"]["content_id"] != content_id

        # Detail, list, and search
        detail = client.get(f"/api/v1/content/{content_id}", headers=headers)
        assert detail.status_code == 200
        assert len(detail.json()["chunks"]) == len(body["chunks"])
        assert detail.json()["full_text"]

        listed = client.get("/api/v1/content", headers=headers)
        assert listed.status_code == 200
        assert listed.json()["total"] == 2

        searched = client.post(
            "/api/v1/content/search",
            headers=headers,
            json={"query": "lantern", "category": "mystery"},
        )
        assert searched.status_code == 200
        assert searched.json()["total"] == 1
    finally:
        app.dependency_overrides.clear()


class _UnsafeProvider(AIProvider):
    @property
    def provider_name(self) -> str:
        return "unsafe_stub"

    async def generate_content(self, request: ContentGenerationRequest) -> GeneratedContentDraft:
        text = (
            "This bedtime guide clinically cures insomnia in one night with guaranteed "
            "medical sleep diagnosis and dramatic violence that should never pass safety checks "
            "for a quiet calm bedtime application experience."
        )
        return GeneratedContentDraft(
            title="Unsafe Draft",
            body_text=text,
            chunks=[text],
            category=request.category,
            provider_name="unsafe_stub",
            model_name="stub-v1",
        )

    async def classify_intent(self, transcript: str) -> dict:
        return {"intent": "unknown", "parameters": {}}


def test_unsafe_generated_content_is_rejected_and_not_published(monkeypatch):
    client, headers, fake_db = _setup(monkeypatch, ai_provider=_UnsafeProvider())
    try:
        res = client.post("/api/v1/content/generate", headers=headers, json={"topic": "test"})
        assert res.status_code == 422
        assert res.json()["error"]["code"] == "validation_error"
        assert len(fake_db["content_items"]._docs) == 0
        assert fake_db["generation_jobs"]._docs[0]["status"] == "failed"
    finally:
        app.dependency_overrides.clear()


def test_gemini_provider_header_auth_retry_and_parse():
    attempts = {"count": 0}
    seen_headers: list[str | None] = []
    seen_urls: list[str] = []
    seen_payloads: list[dict] = []

    def handler(request: httpx.Request) -> httpx.Response:
        attempts["count"] += 1
        seen_headers.append(request.headers.get("x-goog-api-key"))
        seen_urls.append(str(request.url))
        seen_payloads.append(json.loads(request.content.decode("utf-8")))
        if attempts["count"] == 1:
            return httpx.Response(503, json={"error": "temporary"})
        story_json = json.dumps(
            {
                "title": "Quiet Saturn Rings",
                "description": "A gentle voyage around ice moons.",
                "chunks": [
                    "Far beyond the blue horizon of Earth, Saturn hangs quietly in velvet space.",
                    "Its pale rings turn without hurry, reflecting the softest amber sunlight.",
                ],
            }
        )
        return httpx.Response(
            200,
            json={
                "modelVersion": "gemini-3.5-flash-lite",
                "candidates": [
                    {
                        "content": {
                            "parts": [
                                {"thought": True, "text": "Planning a calm story..."},
                                {"text": story_json},
                            ]
                        }
                    }
                ],
                "usageMetadata": {"promptTokenCount": 120, "candidatesTokenCount": 240},
            },
        )

    provider = GeminiAIProvider(
        api_key="test-secret-key",
        model_name="models/gemini-3.5-flash-lite",
        max_retries=1,
        transport=httpx.MockTransport(handler),
    )
    draft = asyncio.run(
        provider.generate_content(
            ContentGenerationRequest(topic="Saturn", category="space_and_astronomy")
        )
    )
    assert attempts["count"] == 2
    assert all(h == "test-secret-key" for h in seen_headers)
    assert all("test-secret-key" not in u for u in seen_urls)
    assert all("models/gemini-3.5-flash-lite:generateContent" in u for u in seen_urls)
    assert all("models/models/" not in u for u in seen_urls)
    assert seen_payloads[-1]["generationConfig"]["maxOutputTokens"] >= 4096
    assert draft.model_name == "gemini-3.5-flash-lite"
    assert draft.title == "Quiet Saturn Rings"
    assert len(draft.chunks) == 2
    assert draft.input_tokens == 120
    assert draft.output_tokens == 240
    assert draft.estimated_cost_usd is not None and draft.estimated_cost_usd > 0


def test_another_story_always_returns_distinct_titles_and_texts(monkeypatch):
    client, headers, _ = _setup(monkeypatch)
    try:
        titles: list[str] = []
        bodies: list[str] = []
        ids: list[str] = []

        # Consecutive allow_cache=False calls WITHOUT explicit excludes still rotate & avoid repeats
        for _ in range(3):
            res = client.post(
                "/api/v1/content/generate",
                headers=headers,
                json={"allow_cache": False},
            )
            assert res.status_code == 200
            data = res.json()
            assert data["cache_hit"] is False
            titles.append(data["content"]["title"])
            bodies.append(" ".join(c["chunk_text"] for c in data["chunks"]))
            ids.append(data["content"]["content_id"])

        assert len(set(titles)) == 3
        assert len(set(bodies)) == 3

        # Explicit exclusions also produce a fresh fourth story even for a single category
        fourth = client.post(
            "/api/v1/content/generate",
            headers=headers,
            json={
                "category": "history",
                "allow_cache": False,
                "exclude_content_ids": ids,
                "exclude_titles": titles,
            },
        )
        assert fourth.status_code == 200
        assert fourth.json()["content"]["title"] not in titles
    finally:
        app.dependency_overrides.clear()


def test_gemini_provider_exhausted_retries_raises_service_unavailable():
    def always_fail(request: httpx.Request) -> httpx.Response:
        return httpx.Response(503, json={"error": "down"})

    provider = GeminiAIProvider(
        api_key="test-secret-key",
        max_retries=1,
        transport=httpx.MockTransport(always_fail),
    )
    with pytest.raises(ServiceUnavailableError):
        asyncio.run(
            provider.generate_content(
                ContentGenerationRequest(topic="stars", category="space_and_astronomy")
            )
        )


def test_hindi_generation_and_rotation_produces_devanagari(monkeypatch):
    client, headers, _ = _setup(monkeypatch)
    try:
        # Normalize hi-IN to hi via PATCH /api/v1/profile
        bad_lang = client.patch(
            "/api/v1/profile",
            headers=headers,
            json={"language_code": "xx"},
        )
        assert bad_lang.status_code == 422

        prof_res = client.patch(
            "/api/v1/profile",
            headers=headers,
            json={"language_code": "hi-IN", "narration_style": "whispered"},
        )
        assert prof_res.status_code == 200
        assert prof_res.json()["language_code"] == "hi"

        titles: list[str] = []
        for _ in range(3):
            res = client.post(
                "/api/v1/content/generate",
                headers=headers,
                json={"allow_cache": False},
            )
            assert res.status_code == 200
            data = res.json()
            assert data["content"]["language_code"] == "hi"
            title = data["content"]["title"]
            # Devanagari Unicode block: U+0900..U+097F
            assert any("\u0900" <= ch <= "\u097f" for ch in title)
            assert len(data["chunks"]) >= 6
            hi_words = sum(len(c["chunk_text"].split()) for c in data["chunks"])
            assert hi_words >= 350
            assert any("\u0900" <= ch <= "\u097f" for ch in data["chunks"][0]["chunk_text"])
            titles.append(title)

        assert len(set(titles)) == 3
    finally:
        app.dependency_overrides.clear()


def test_hindi_whispered_prompt_includes_devanagari_and_lullaby_guidance():
    from app.schemas.common import NarrationStyle
    from app.services.ai.prompts import PROMPT_VERSION, build_bedtime_story_prompt

    _, user_prompt = build_bedtime_story_prompt(
        ContentGenerationRequest(
            topic="चाँदनी रात",
            category="space_and_astronomy",
            language_code="hi",
            narration_style=NarrationStyle.WHISPERED,
            chunk_count=7,
        )
    )
    assert PROMPT_VERSION == "v3"
    assert "Language code: hi" in user_prompt
    assert "Devanagari script" in user_prompt
    assert "Deep Sleep / whispered lullaby tone" in user_prompt
    assert "CRITICAL LENGTH REQUIREMENT" in user_prompt
    assert "exactly 7 long, immersive chapters" in user_prompt
