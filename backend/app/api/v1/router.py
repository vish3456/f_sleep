from fastapi import APIRouter

from app.api.v1.routes import auth, content, feedback, profile, recommendations, voice

api_router = APIRouter()

# Sprint 2-5 active route groups.
api_router.include_router(auth.router, prefix="/auth", tags=["auth"])
api_router.include_router(profile.router, prefix="/profile", tags=["profile"])
api_router.include_router(content.router, prefix="/content", tags=["content"])
api_router.include_router(
    recommendations.router, prefix="/recommendations", tags=["recommendations"]
)
api_router.include_router(feedback.router, prefix="/feedback", tags=["feedback"])
api_router.include_router(voice.router, prefix="/sessions", tags=["voice"])

# Planned v1 route groups (added incrementally in Sprint 6):
# - /sessions          (Sprint 6)
