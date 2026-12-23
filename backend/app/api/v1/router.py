from fastapi import APIRouter

from app.api.v1.routes import (
    auth,
    automation,
    content,
    feedback,
    integrations,
    intelligence,
    profile,
    recommendations,
    sessions,
    voice,
)

api_router = APIRouter()

# Active v1 route groups (Sprints 2-6 + Universal Phases 3-4).
api_router.include_router(auth.router, prefix="/auth", tags=["auth"])
api_router.include_router(profile.router, prefix="/profile", tags=["profile"])
api_router.include_router(content.router, prefix="/content", tags=["content"])
api_router.include_router(intelligence.router, prefix="/intelligence", tags=["intelligence"])
api_router.include_router(integrations.router, prefix="/integrations", tags=["integrations"])
api_router.include_router(automation.router, prefix="/automation", tags=["automation"])
api_router.include_router(
    recommendations.router, prefix="/recommendations", tags=["recommendations"]
)
api_router.include_router(feedback.router, prefix="/feedback", tags=["feedback"])
api_router.include_router(sessions.router, prefix="/sessions", tags=["sessions"])
api_router.include_router(voice.router, prefix="/sessions", tags=["voice"])
