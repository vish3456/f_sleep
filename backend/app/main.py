from contextlib import asynccontextmanager
from uuid import uuid4

from fastapi import Depends, FastAPI, Request, Response
from fastapi.middleware.cors import CORSMiddleware

from app.api.v1.router import api_router
from app.core.config import settings
from app.core.exceptions import register_exception_handlers
from app.core.logging import configure_logging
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
async def request_id_middleware(request: Request, call_next) -> Response:
    incoming_id = request.headers.get("X-Request-ID", "").strip()
    request_id = incoming_id if 1 <= len(incoming_id) <= 128 else str(uuid4())
    request.state.request_id = request_id
    response = await call_next(request)
    response.headers["X-Request-ID"] = request_id
    return response


register_exception_handlers(app)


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
