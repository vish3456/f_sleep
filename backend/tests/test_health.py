from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health():
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["service"] == "sleepflow-api"
    assert "version" in body
    assert "environment" in body
    assert "X-Request-ID" in response.headers


def test_health_preserves_request_id():
    response = client.get("/health", headers={"X-Request-ID": "trace-abc-123"})
    assert response.status_code == 200
    assert response.headers["X-Request-ID"] == "trace-abc-123"


def test_health_ready_no_secret_leak():
    response = client.get("/health/ready")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] in {"ready", "degraded"}
    assert set(body.keys()) == {
        "status",
        "mongodb_configured",
        "auth_configured",
        "ai_configured",
        "storage_provider",
    }


def test_docs_and_openapi():
    docs_response = client.get("/docs")
    assert docs_response.status_code == 200
    openapi_response = client.get("/openapi.json")
    assert openapi_response.status_code == 200
    paths = openapi_response.json()["paths"]
    assert "/health" in paths
    assert "/health/ready" in paths
    assert "/api/v1/auth/register" in paths
    assert "/api/v1/auth/login" in paths
    assert "/api/v1/auth/refresh" in paths
    assert "/api/v1/auth/me" in paths
    assert "/api/v1/profile" in paths
    assert "/api/v1/profile/interests" in paths
    assert "/api/v1/content/generate" in paths
    assert "/api/v1/content" in paths
    assert "/api/v1/content/search" in paths
    assert "/api/v1/content/{content_id}" in paths
    assert "/api/v1/recommendations" in paths
    assert "/api/v1/recommendations/next" in paths
    assert "/api/v1/feedback" in paths
