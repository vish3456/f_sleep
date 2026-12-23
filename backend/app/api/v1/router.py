from fastapi import APIRouter

from app.api.v1.routes import auth, content, feedback, profile, recommendations

api_router = APIRouter()

# Sprint 2-4 active route groups.
api_router.include_router(auth.router, prefix="/auth", tags=["auth"])
api_router.include_router(profile.router, prefix="/profile", tags=["profile"])
api_router.include_router(content.router, prefix="/content", tags=["content"])
api_router.include_router(
    recommendations.router, prefix="/recommendations", tags=["recommendations"]
)
api_router.include_router(feedback.router, prefix="/feedback", tags=["feedback"])

# Planned v1 route groups (added incrementally in Sprints 5-6):
# - /sessions          (Sprint 6)
# - /sessions/{session_id}/commands (Sprint 5)
