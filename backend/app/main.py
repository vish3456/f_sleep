from contextlib import asynccontextmanager
from uuid import uuid4

from fastapi import Depends, FastAPI, Request, Response
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from app.api.v1.router import api_router
from app.core.config import settings
from app.core.exceptions import register_exception_handlers
from app.core.logging import configure_logging
from app.core.rate_limit import classify_rate_limit_bucket, rate_limiter
from app.database.connection import DatabaseConnectionManager, db_manager
from app.database.dependencies import get_db_manager
from app.schemas.common import HealthResponse, ReadinessResponse

configure_logging(settings.log_level)


@asynccontextmanager
async def lifespan(app: FastAPI):
    await db_manager.connect()
    try:
        yield
    finally:
        await db_manager.disconnect()


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description="SleepFlow backend API — modular monolith backed by MongoDB Atlas.",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origin_list,
    allow_credentials=True,
    allow_methods=["GET", "POST", "PATCH", "DELETE"],
    allow_headers=["Authorization", "Content-Type", "Idempotency-Key", "X-Request-ID"],
)


@app.middleware("http")
async def security_and_rate_limit_middleware(request: Request, call_next) -> Response:
    # Inner middleware: request_id_middleware (registered below) runs outermost so
    # request.state.request_id is always populated before any 429 response.
    rl_headers: dict[str, str] = {}
    if settings.rate_limit_enabled:
        bucket = classify_rate_limit_bucket(request.url.path)
        if bucket is not None:
            bucket_name, limit = bucket
            client_host = request.client.host if request.client else "unknown"
            allowed, remaining, retry_after = rate_limiter.check(
                f"{bucket_name}:{client_host}", limit=limit, window_seconds=60
            )
            rl_headers = {
                "X-RateLimit-Limit": str(limit),
                "X-RateLimit-Remaining": str(remaining),
            }
            if not allowed:
                request_id = getattr(request.state, "request_id", None)
                response = JSONResponse(
                    status_code=429,
                    content={
                        "error": {
                            "code": "rate_limit_exceeded",
                            "message": "Too many requests. Please slow down and try again shortly.",
                            "details": {"retry_after_seconds": retry_after},
                            "request_id": request_id,
                        }
                    },
                    headers={**rl_headers, "Retry-After": str(retry_after)},
                )
                response.headers["X-Content-Type-Options"] = "nosniff"
                response.headers["X-Frame-Options"] = "DENY"
                response.headers["Referrer-Policy"] = "no-referrer"
                if request.url.path.startswith(settings.api_v1_prefix):
                    response.headers["Cache-Control"] = "no-store"
                return response

    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    if request.url.path.startswith(settings.api_v1_prefix):
        response.headers["Cache-Control"] = "no-store"
    for k, v in rl_headers.items():
        response.headers[k] = v
    return response


@app.middleware("http")
async def request_id_middleware(request: Request, call_next) -> Response:
    incoming_id = request.headers.get("X-Request-ID", "").strip()
    request_id = incoming_id if 1 <= len(incoming_id) <= 128 else str(uuid4())
    request.state.request_id = request_id
    response = await call_next(request)
    response.headers["X-Request-ID"] = request_id
    return response


register_exception_handlers(app)


@app.get("/", include_in_schema=False)
async def root() -> dict[str, str]:
    return {"service": "sleepflow-api", "status": "ok", "docs": "/docs", "health": "/health"}


@app.get("/health", response_model=HealthResponse, tags=["system"])
async def health() -> HealthResponse:
    return HealthResponse(
        status="ok",
        service="sleepflow-api",
        version=settings.app_version,
        environment=settings.app_env,
    )


@app.get("/health/ready", response_model=ReadinessResponse, tags=["system"])
async def readiness(
    db: DatabaseConnectionManager = Depends(get_db_manager),
) -> ReadinessResponse:
    mongo_ready = db.is_configured
    auth_ready = settings.is_auth_configured
    ai_ready = settings.is_ai_configured
    overall = "ready" if (mongo_ready and auth_ready) else "degraded"
    return ReadinessResponse(
        status=overall,
        mongodb_configured=mongo_ready,
        auth_configured=auth_ready,
        ai_configured=ai_ready,
        storage_provider=settings.storage_provider,
    )


app.include_router(api_router, prefix=settings.api_v1_prefix)
