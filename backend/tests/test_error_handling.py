import asyncio

from fastapi import Depends, FastAPI
from fastapi.testclient import TestClient

from app.core.exceptions import NotFoundError, register_exception_handlers
from app.core.security import AuthenticatedUser, get_current_user
from app.main import app
from app.services.ai.provider import (
    AIProvider,
    ContentGenerationRequest,
    GeneratedContentDraft,
)

client = TestClient(app)


def test_not_found_uses_error_envelope():
    response = client.get("/api/v1/does-not-exist")
    assert response.status_code == 404
    body = response.json()
    assert body["error"]["code"] == "not_found"
    assert body["error"]["request_id"] == response.headers["X-Request-ID"]


def test_sleepflow_error_and_auth_dependency_envelope():
    probe_app = FastAPI()
    register_exception_handlers(probe_app)

    @probe_app.get("/boom")
    async def boom():
        raise NotFoundError("Story missing.", details={"story_id": "abc"})

    @probe_app.get("/protected")
    async def protected(user: AuthenticatedUser = Depends(get_current_user)):
        return {"user_id": str(user.user_id)}

    probe_client = TestClient(probe_app)

    boom_res = probe_client.get("/boom")
    assert boom_res.status_code == 404
    assert boom_res.json()["error"]["code"] == "not_found"
    assert boom_res.json()["error"]["details"] == {"story_id": "abc"}

    missing_token = probe_client.get("/protected")
    assert missing_token.status_code == 401
    assert missing_token.json()["error"]["code"] == "unauthorized"

    unverified_token = probe_client.get(
        "/protected", headers={"Authorization": "Bearer fake-token"}
    )
    assert unverified_token.status_code == 401
    assert unverified_token.json()["error"]["code"] == "unauthorized"


class _StubAIProvider(AIProvider):
    @property
    def provider_name(self) -> str:
        return "stub"

    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        return GeneratedContentDraft(
            title=f"Quiet {request.topic}",
            body_text="Once upon a calm evening...",
            category=request.category,
            provider_name=self.provider_name,
            model_name="stub-v1",
        )

    async def classify_intent(self, transcript: str) -> dict:
        return {"intent": "stop", "transcript": transcript}


def test_ai_provider_interface_contract():
    provider = _StubAIProvider()
    assert provider.provider_name == "stub"
    draft = asyncio.run(
        provider.generate_content(
            ContentGenerationRequest(topic="stars", category="space_and_astronomy")
        )
    )
    assert draft.provider_name == "stub"
    assert draft.title == "Quiet stars"
    intent = asyncio.run(provider.classify_intent("stop everything"))
    assert intent["intent"] == "stop"
