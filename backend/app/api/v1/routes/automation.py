"""REST routes for Universal Phase 6 — Exhausted Mode & Automation (/api/v1/automation)."""

from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.automation import (
    AutomationEventsListResponse,
    AutomationExecuteRequest,
    AutomationExecuteResponse,
    AutomationPlanRequest,
    AutomationPlanResponse,
    AutomationPreferencesResponse,
    AutomationPreferencesUpdateRequest,
    AutomationStatusResponse,
    AutomationStopResponse,
)
from app.services.automation.automation_service import (
    AutomationService,
    get_automation_service,
)

router = APIRouter()


@router.get("/status", response_model=AutomationStatusResponse)
async def get_automation_status(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationStatusResponse:
    return await service.get_status(current_user.user_id)


@router.patch("/preferences", response_model=AutomationPreferencesResponse)
async def update_automation_preferences(
    payload: AutomationPreferencesUpdateRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationPreferencesResponse:
    return await service.update_preferences(current_user.user_id, payload)


@router.post("/plan", response_model=AutomationPlanResponse)
async def plan_automation(
    payload: AutomationPlanRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationPlanResponse:
    return await service.plan(current_user.user_id, payload)


@router.post("/execute", response_model=AutomationExecuteResponse)
async def execute_automation(
    payload: AutomationExecuteRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationExecuteResponse:
    return await service.execute(current_user.user_id, payload)


@router.post("/stop", response_model=AutomationStopResponse)
async def stop_automation(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationStopResponse:
    return await service.stop(current_user.user_id)


@router.get("/events", response_model=AutomationEventsListResponse)
async def list_automation_events(
    limit: int = Query(default=20, ge=1, le=100),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: AutomationService = Depends(get_automation_service),
) -> AutomationEventsListResponse:
    return await service.list_events(current_user.user_id, limit=limit)
