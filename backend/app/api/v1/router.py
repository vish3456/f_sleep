from fastapi import APIRouter

from app.api.v1.routes import auth, profile

api_router = APIRouter()

# Sprint 2 active route groups.
api_router.include_router(auth.router, prefix="/auth", tags=["auth"])
api_router.include_router(profile.router, prefix="/profile", tags=["profile"])

# Planned v1 route groups (added incrementally in Sprints 3-6):
# - /content           (Sprint 3 & Sprint 4)
# - /recommendations   (Sprint 4)
# - /sessions          (Sprint 4 & Sprint 6)
# - /feedback          (Sprint 4)
# - /sessions/{session_id}/commands (Sprint 5)
