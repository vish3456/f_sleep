from uuid import UUID

from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.voice import (
    VoiceCommandHistoryResponse,
    VoiceCommandRequest,
    VoiceCommandResponse,
)
from app.services.voice.voice_service import VoiceService, get_voice_service

router = APIRouter()


@router.post("/{session_id}/commands", response_model=VoiceCommandResponse)
async def submit_voice_command(
    session_id: UUID,
    payload: VoiceCommandRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: VoiceService = Depends(get_voice_service),
) -> VoiceCommandResponse:
    return await service.handle_command(current_user.user_id, session_id, payload)


@router.get("/{session_id}/commands", response_model=VoiceCommandHistoryResponse)
async def list_voice_commands(
    session_id: UUID,
    limit: int = Query(default=30, ge=1, le=100),
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: VoiceService = Depends(get_voice_service),
) -> VoiceCommandHistoryResponse:
    return await service.list_session_commands(current_user.user_id, session_id, limit=limit)
