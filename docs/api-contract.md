# SleepFlow — API Contract

**Base path:** `/api/v1` (system probes live at root)  
**Format:** JSON (`application/json`)  
**IDs & Timestamps:** UUID strings and UTC ISO-8601 timestamps  
**Tracing:** Every response includes `X-Request-ID` (echoed when supplied or generated server-side).

## Standardized Error Envelope
All error responses (`4xx` / `5xx`) use a single envelope:

```json
{
  "error": {
    "code": "validation_error",
    "message": "Request validation failed.",
    "details": [],
    "request_id": "550e8400-e29b-41d4-a716-446655440000"
  }
}
```

Standard codes: `not_found` (404), `unauthorized` (401), `forbidden` (403), `validation_error` (422), `conflict` (409), `service_unavailable` (503), `internal_server_error` (500).

## Authentication & Security
- **FastAPI JWT Auth** with **Argon2id** password hashing (`argon2-cffi`) and **PyJWT** access/refresh tokens (`app/core/security.py`).
- Protected routes require `Authorization: Bearer <access-jwt>`. Refresh tokens (`type: "refresh"`) are rejected on access-token routes.
- MongoDB URI, `JWT_SECRET_KEY`, storage credentials, and AI keys are strictly backend-only.

---

## System Endpoints (Implemented — Sprint 1)

### `GET /health`
Returns liveness status, service identifier, version, and environment.
```json
{
  "status": "ok",
  "service": "sleepflow-api",
  "version": "0.1.0",
  "environment": "local"
}
```

### `GET /health/ready`
Returns configuration readiness flags without exposing URIs or secrets.
```json
{
  "status": "degraded",
  "mongodb_configured": false,
  "auth_configured": false,
  "ai_configured": false,
  "storage_provider": "local"
}
```

---

## Authentication Endpoints (`/api/v1/auth`) — Implemented (Sprint 2)

| Method | Path | Auth | Summary |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public | Creates MongoDB `users` (Argon2id hash) + default `user_settings` & `user_preferences`; returns `201` with access/refresh tokens + user. Duplicate email → `409`. |
| `POST` | `/api/v1/auth/login` | Public | Verifies credentials; returns `200` with access/refresh tokens + user. Invalid creds → `401`. |
| `POST` | `/api/v1/auth/refresh` | Public | Validates refresh token (`type: "refresh"`), checks active user, returns rotated access/refresh tokens. |
| `GET` | `/api/v1/auth/me` | Bearer JWT | Returns authenticated `AuthUserResponse`. |

---

## Profile & Interests (`/api/v1/profile`) — Implemented (Sprint 2, MongoDB-backed)

All `/api/v1/profile*` routes require `Authorization: Bearer <access-jwt>` and isolate data via `UserScopedRepository`.

| Method | Path | Status | Summary |
|---|---|---|---|
| `GET` | `/api/v1/profile` | Implemented | Returns merged user profile, settings, preferences, and saved interests. |
| `PATCH` | `/api/v1/profile` | Implemented | Partial update of display name, `onboarding_completed`, language, timer (`5–240`), narration style/speed (`0.75–1.50`), content mode, intensity, inactivity helper, and excluded categories. |
| `DELETE` | `/api/v1/profile` | Implemented | Permanently deletes all user-owned records across all 11 user-owned collections. |
| `GET` | `/api/v1/profile/interests` | Implemented | Returns saved interest keys and `preference_score` items. |
| `POST` | `/api/v1/profile/interests` | Implemented | Replaces selected interests (max 30), trimming/lowercasing/deduplicating while preserving existing scores. |

---

## Planned Endpoints (Sprints 3–6)

### Sessions (Sprint 4 & 6)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/sessions` | Create sleep session (supports `Idempotency-Key` header). |
| `GET` | `/api/v1/sessions` | List user's previous sessions (paginated). |
| `GET` | `/api/v1/sessions/{session_id}` | Fetch session details, stage, and queue. |
| `PATCH` | `/api/v1/sessions/{session_id}` | Update configured timer, stage, or active state. |
| `POST` | `/api/v1/sessions/{session_id}/complete` | Mark session completed/stopped with UTC `ended_at`. |
| `POST` | `/api/v1/sessions/{session_id}/events` | Record playback/interaction event. |

### Content (Sprint 3 & 4)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/content/generate` | Trigger chunked AI content generation job (stores audio via `StorageProvider`). |
| `GET` | `/api/v1/content/{content_id}` | Retrieve content item with attribution & safety metadata. |
| `GET` | `/api/v1/content` | Filter published content catalogue. |
| `POST` | `/api/v1/content/search` | Metadata search (Atlas Vector Search added once catalogue warrants it). |

### Recommendations (Sprint 4)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/recommendations` | Build ranked queue using deterministic weighted score. |
| `GET` | `/api/v1/recommendations/next` | Fetch next recommended item for current session context. |

### Voice (Sprint 5)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/sessions/{session_id}/commands` | Interpret user-initiated voice transcript (rule-based + LLM fallback) and return structured command action. |

### Feedback (Sprint 4)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/feedback` | Record `like`, `dislike`, `skip`, or `rating` (1–5) to evolve personalization profile. |

## Shared Enums
- **`ContentCategory` (11):** `science_and_technology`, `history`, `mystery`, `space_and_astronomy`, `psychology`, `philosophy`, `mythology`, `fiction_and_storytelling`, `general_knowledge`, `nature_and_wildlife`, `educational_podcasts`
- **`NarrationStyle` (5):** `calm`, `warm`, `storyteller`, `documentary`, `whispered`
- **`SessionStage` (4):** `beginning`, `middle`, `wind_down`, `final` *(adaptive personalization strategies, not clinical sleep stages)*
