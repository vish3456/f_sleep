from uuid import uuid4

from fastapi.testclient import TestClient

from app.core.config import settings
from app.core.exceptions import ServiceUnavailableError
from app.database.schema import COLLECTION_VALIDATORS
from app.main import app
from app.repositories.user_repository import UserRepository, get_user_repository
from app.repositories.voice_repository import VoiceRepository, get_voice_repository
from app.services.ai.factory import get_ai_provider
from app.services.ai.provider import AIProvider, ContentGenerationRequest, GeneratedContentDraft
from tests.fakes import InMemoryMongoDatabase

TEST_JWT_SECRET = "sleepflow-sprint5-voice-secret-key-at-least-32-chars"


class _StubIntentProvider(AIProvider):
    def __init__(self, response: dict | None = None, fail: bool = False) -> None:
        self._response = response or {"intent": "unknown", "parameters": {}}
        self._fail = fail
        self.calls: list[str] = []

    @property
    def provider_name(self) -> str:
        return "stub_llm"

    async def generate_content(self, request: ContentGenerationRequest) -> GeneratedContentDraft:
        raise NotImplementedError

    async def classify_intent(self, transcript: str) -> dict:
        self.calls.append(transcript)
        if self._fail:
            raise ServiceUnavailableError("LLM unavailable")
        return self._response


def _setup(monkeypatch, ai_provider: AIProvider | None = None):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    fake_db = InMemoryMongoDatabase()
    user_repo = UserRepository(fake_db)
    voice_repo = VoiceRepository(fake_db)
    provider = ai_provider or _StubIntentProvider()

    app.dependency_overrides[get_user_repository] = lambda: user_repo
    app.dependency_overrides[get_voice_repository] = lambda: voice_repo
    app.dependency_overrides[get_ai_provider] = lambda: provider

    client = TestClient(app)
    reg1 = client.post(
        "/api/v1/auth/register",
        json={"email": "voice1@sleepflow.app", "password": "calm-password-1", "display_name": "Aarav"},
    )
    reg2 = client.post(
        "/api/v1/auth/register",
        json={"email": "voice2@sleepflow.app", "password": "calm-password-2", "display_name": "Maya"},
    )
    headers1 = {"Authorization": f"Bearer {reg1.json()['access_token']}"}
    headers2 = {"Authorization": f"Bearer {reg2.json()['access_token']}"}
    return client, headers1, headers2, fake_db, provider


def test_voice_routes_require_auth(monkeypatch):
    monkeypatch.setattr(settings, "jwt_secret_key", TEST_JWT_SECRET)
    client = TestClient(app)
    sid = str(uuid4())
    assert client.post(f"/api/v1/sessions/{sid}/commands", json={"transcript": "stop"}).status_code == 401
    assert client.get(f"/api/v1/sessions/{sid}/commands").status_code == 401


def test_rule_based_english_and_hindi_commands_bypass_llm(monkeypatch):
    client, headers1, headers2, fake_db, provider = _setup(monkeypatch)
    sid = str(uuid4())
    try:
        cases = [
            ("Tell me a mystery story", "change_topic", {"category": "mystery"}),
            ("Tell me a story about forests", "change_topic", {"category": "nature_and_wildlife", "topic": "forests"}),
            ("Tell me something about space", "change_topic", {"category": "space_and_astronomy"}),
            ("Make it calmer", "calmer", {}),
            ("make it karma", "calmer", {}),
            ("calm", "calmer", {}),
            ("next", "next_story", {}),
            ("slow", "slower", {}),
            ("hindi", "change_language", {"language_code": "hi"}),
            ("hindi me", "change_language", {"language_code": "hi"}),
            ("space", "change_topic", {"category": "space_and_astronomy"}),
            ("agli kahani", "next_story", {}),
            ("koi kahani sunao", "next_story", {}),
            ("band karo", "stop", {}),
            ("Set timer to 20 minutes", "shorter", {"duration_minutes": 20}),
            ("Add 10 minutes", "longer", {"add_minutes": 10}),
            ("Switch to Hindi", "change_language", {"language_code": "hi"}),
            ("Stop everything", "stop", {}),
            ("अगली कहानी", "next_story", {}),
            ("नेक्स्ट", "next_story", {}),
            ("स्टॉप", "stop", {}),
            ("मेक इट कामर", "calmer", {}),
            ("अंतरिक्ष की कहानी", "change_topic", {"category": "space_and_astronomy"}),
            ("और शांत", "calmer", {}),
            ("दोहराओ", "repeat", {}),
            ("बंद करो", "stop", {}),
        ]
        for transcript, expected_intent, expected_subset in cases:
            res = client.post(
                f"/api/v1/sessions/{sid}/commands",
                headers=headers1,
                json={"transcript": transcript},
            )
            assert res.status_code == 200, f"Failed for {transcript}: {res.text}"
            body = res.json()
            assert body["detected_intent"] == expected_intent, f"Wrong intent for {transcript}: {body}"
            assert body["routing_mode"] == "rule_based"
            assert body["execution_status"] == "executed"
            for key, value in expected_subset.items():
                assert body["intent_parameters"].get(key) == value, f"Param mismatch for {transcript}: {body}"

        # Deterministic rule router handled everything without calling LLM
        assert provider.calls == []

        # Strict privacy schema check: NO extra or raw audio keys persisted
        allowed_keys = set(
            COLLECTION_VALIDATORS["voice_commands"]["$jsonSchema"]["properties"].keys()
        )
        assert len(fake_db["voice_commands"]._docs) == len(cases)
        for doc in fake_db["voice_commands"]._docs:
            assert set(doc.keys()).issubset(allowed_keys)
            assert "audio" not in doc and "raw_audio" not in doc and "audio_url" not in doc

        # User isolation: user2 sees empty history for the same session_id
        hist1 = client.get(f"/api/v1/sessions/{sid}/commands", headers=headers1)
        hist2 = client.get(f"/api/v1/sessions/{sid}/commands", headers=headers2)
        assert hist1.status_code == 200 and hist1.json()["total"] == len(cases)
        assert hist2.status_code == 200 and hist2.json()["total"] == 0
    finally:
        app.dependency_overrides.clear()


def test_llm_fallback_sanitizes_parameters_and_handles_provider_failure(monkeypatch):
    # Valid LLM intent with one invalid extra parameter & invalid category filtered out
    llm_ok = _StubIntentProvider(
        response={
            "intent": "change_topic",
            "parameters": {
                "topic": "quiet mountains",
                "category": "not_a_real_category",
                "evil_key": "should_be_dropped",
            },
        }
    )
    client, headers1, _, _, _ = _setup(monkeypatch, ai_provider=llm_ok)
    sid = str(uuid4())
    try:
        res = client.post(
            f"/api/v1/sessions/{sid}/commands",
            headers=headers1,
            json={"transcript": "I am in the mood for serene alpine evenings"},
        )
        assert res.status_code == 200
        body = res.json()
        assert body["routing_mode"] == "llm"
        assert body["detected_intent"] == "change_topic"
        assert body["intent_parameters"] == {"topic": "quiet mountains"}
    finally:
        app.dependency_overrides.clear()

    # Provider outage degrades gracefully to fallback/unknown/ignored (HTTP 200)
    llm_down = _StubIntentProvider(fail=True)
    client2, headers_b, _, _, _ = _setup(monkeypatch, ai_provider=llm_down)
    try:
        res2 = client2.post(
            f"/api/v1/sessions/{sid}/commands",
            headers=headers_b,
            json={"transcript": "maybe something dreamy and peaceful tonight"},
        )
        assert res2.status_code == 200
        body2 = res2.json()
        assert body2["routing_mode"] == "fallback"
        assert body2["detected_intent"] == "unknown"
        assert body2["execution_status"] == "ignored"
    finally:
        app.dependency_overrides.clear()


def test_alternatives_and_llm_synonym_aliases(monkeypatch):
    llm_alias = _StubIntentProvider(
        response={"intent": "slow_down", "parameters": {}}
    )
    client, headers1, _, _, provider = _setup(monkeypatch, ai_provider=llm_alias)
    sid = str(uuid4())
    try:
        # Primary is gibberish, alternative matches rule router -> handled without LLM call
        alt_res = client.post(
            f"/api/v1/sessions/{sid}/commands",
            headers=headers1,
            json={"transcript": "blah blah", "alternatives": ["make it calmer"]},
        )
        assert alt_res.status_code == 200
        assert alt_res.json()["detected_intent"] == "calmer"
        assert alt_res.json()["routing_mode"] == "rule_based"
        assert provider.calls == []

        # LLM synonym alias "slow_down" maps cleanly to "slower"
        syn_res = client.post(
            f"/api/v1/sessions/{sid}/commands",
            headers=headers1,
            json={"transcript": "maybe ease off that hurried cadence"},
        )
        assert syn_res.status_code == 200
        assert syn_res.json()["routing_mode"] == "llm"
        assert syn_res.json()["detected_intent"] == "slower"
    finally:
        app.dependency_overrides.clear()


def test_blank_transcript_rejected_with_422(monkeypatch):
    client, headers1, _, _, _ = _setup(monkeypatch)
    sid = str(uuid4())
    try:
        res = client.post(
            f"/api/v1/sessions/{sid}/commands",
            headers=headers1,
            json={"transcript": "   "},
        )
        assert res.status_code == 422
    finally:
        app.dependency_overrides.clear()
