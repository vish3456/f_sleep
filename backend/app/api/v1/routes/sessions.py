from uuid import UUID

from fastapi import APIRouter, Depends, Header, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.session import (
    SessionCompleteRequest,
    SessionCreateRequest,
    SessionDetailResponse,
    SessionEventCreateRequest,
    SessionEventResponse,
    SessionInsightsResponse,
    SessionListResponse,
    SessionUpdateRequest,
)
from app.services.sessions.session_service import SessionService, get_session_service

router = APIRouter()


@router.post("", response_model=SessionDetailResponse, status_code=201)
async def create_session(
    payload: SessionCreateRequest,
    idempotency_key: str | None = Header(default=None, alias="Idempotency-Key"),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionDetailResponse:
    return await service.create_session(
        current_user.user_id, payload, idempotency_key=idempotency_key
    )


@router.get("", response_model=SessionListResponse)
async def list_sessions(
    limit: int = Query(default=20, ge=1, le=50),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionListResponse:
    return await service.list_sessions(current_user.user_id, limit=limit)


@router.get("/insights", response_model=SessionInsightsResponse)
async def get_session_insights(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionInsightsResponse:
    return await service.get_insights(current_user.user_id)


@router.get("/{session_id}", response_model=SessionDetailResponse)
async def get_session(
    session_id: UUID,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionDetailResponse:
    return await service.get_session_detail(current_user.user_id, session_id)


@router.patch("/{session_id}", response_model=SessionDetailResponse)
async def update_session(
    session_id: UUID,
    payload: SessionUpdateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionDetailResponse:
    return await service.update_session(current_user.user_id, session_id, payload)


@router.post("/{session_id}/complete", response_model=SessionDetailResponse)
async def complete_session(
    session_id: UUID,
    payload: SessionCompleteRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionDetailResponse:
    return await service.complete_session(current_user.user_id, session_id, payload)


@router.post("/{session_id}/events", response_model=SessionEventResponse, status_code=201)
async def record_session_event(
    session_id: UUID,
    payload: SessionEventCreateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: SessionService = Depends(get_session_service),
) -> SessionEventResponse:
    return await service.record_event(current_user.user_id, session_id, payload)
