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
| `PATCH` | `/api/v1/profile` | Implemented | Partial update of display name, `onboarding_completed`, language (`en`, `hi`; aliases like `hi-IN` normalize to `hi`), timer (`5–240`), narration style/speed (`0.75–1.50`), content mode, intensity, inactivity helper, and excluded categories. |
| `DELETE` | `/api/v1/profile` | Implemented | Permanently deletes all user-owned records across all 11 user-owned collections. |
| `GET` | `/api/v1/profile/interests` | Implemented | Returns saved interest keys and `preference_score` items. |
| `POST` | `/api/v1/profile/interests` | Implemented | Replaces selected interests (max 30), trimming/lowercasing/deduplicating while preserving existing scores. |

---

## Content & Generation Endpoints (`/api/v1/content`) — Implemented (Sprint 3)

All `/api/v1/content*` routes require `Authorization: Bearer <access-jwt>`.

| Method | Path | Summary |
|---|---|---|
| `POST` | `/api/v1/content/generate` | Runs the AI pipeline (user context → cache check → `AIProvider` → bedtime safety check → `generation_jobs` + `generated_content` + `content_items` persistence). Falls back to `LocalCalmAIProvider` when `GEMINI_API_KEY` is unset and `AI_ALLOW_LOCAL_FALLBACK=true`. |
| `GET` | `/api/v1/content` | Lists published content items (filterable by `category`, `content_type`, `limit`). |
| `POST` | `/api/v1/content/search` | Searches published content using metadata filters and case-insensitive title match. |
| `POST` | `/api/v1/content/shared` | Ingests a shared URL/text (`ACTION_SEND`), enforces SSRF-safe scheme/host checks, normalizes tracking params, deduplicates, fetches public oEmbed/OpenGraph metadata when accessible, classifies category/topics/bedtime suitability, and saves to `saved_content` (`influence_recommendations` defaults to `false`). |
| `GET` | `/api/v1/content/saved` | Lists user's saved/shared library items (filterable by `provider`, `category`, `limit`). |
| `POST` | `/api/v1/content/saved` | Saves an existing SleepFlow `content_items` entry or manual shared item (`201 Created`). |
| `PATCH` | `/api/v1/content/saved/{saved_id}` | Updates title, confirms/edits category & topics, and applies opt-in `influence_recommendations` consent (nudging `user_interests` only when toggled on). |
| `DELETE` | `/api/v1/content/saved/{saved_id}` | Deletes an item from the user's saved library (owner-isolated). |
| `GET` | `/api/v1/content/{content_id}` | Returns published content item, ordered approved chunks, and `full_text`. |

---

## Recommendations & Feedback (`/api/v1/recommendations`, `/api/v1/feedback`) — Implemented (Sprint 4)

All endpoints require `Authorization: Bearer <access-jwt>`.

| Method | Path | Summary |
|---|---|---|
| `POST` | `/api/v1/recommendations` | Returns a deterministic weighted-scoring queue (`0.35*interest + 0.20*duration + 0.20*feedback + 0.15*novelty + 0.10*stage_style`) across `hybrid`, `curated`, or `ai_generated` modes with transparent `breakdown` and `reason`. Auto-seeds verified public-domain catalogue when needed. |
| `GET` | `/api/v1/recommendations/next` | Returns the top recommended item (respecting `exclude_content_ids`) with ordered chunks ready for narration. |
| `POST` | `/api/v1/feedback` | Records `like`, `dislike`, `skip`, or `rating` (1–5) (`201 Created`) and evolves `user_interests.preference_score`. |
| `GET` | `/api/v1/feedback` | Lists authenticated user's feedback history (newest first). |

---

## Sleep Session Endpoints (`/api/v1/sessions`) — Implemented (Sprint 6)

All session endpoints require `Authorization: Bearer <access-jwt>` and isolate data per user via `UserScopedRepository`.

| Method | Path | Summary |
|---|---|---|
| `POST` | `/api/v1/sessions` | Creates a sleep session (`201 Created`; supports `Idempotency-Key` header), optional initial queue items, and `"session_started"` event. |
| `GET` | `/api/v1/sessions` | Lists user's previous sessions (newest first) with `items_played_count`. |
| `GET` | `/api/v1/sessions/{session_id}` | Returns session summary, enriched queue items, and recent events. |
| `PATCH` | `/api/v1/sessions/{session_id}` | Updates configured timer, adaptive stage, or active/interrupted state. |
| `POST` | `/api/v1/sessions/{session_id}/complete` | Idempotently marks session `completed` or `stopped` with UTC `ended_at`. |
| `POST` | `/api/v1/sessions/{session_id}/events` | Records playback/timer events (`201 Created`) and syncs `session_queue` item statuses (`item_started`, `item_completed`, `item_skipped`, `item_failed`). |

---

## Voice Command Endpoints (`/api/v1/sessions/{session_id}/commands`) — Implemented (Sprint 5)

All voice endpoints require `Authorization: Bearer <access-jwt>` and store **only** transcripts, validated intents, parameters, routing mode, confidence, and execution status in `voice_commands` (`additionalProperties: false`; zero raw audio retained).

| Method | Path | Summary |
|---|---|---|
| `POST` | `/api/v1/sessions/{session_id}/commands` | Accepts user-initiated transcript (English or Hindi), runs deterministic rule-based router first with validated `AIProvider.classify_intent(...)` LLM fallback, persists command log, and returns structured `VoiceCommandResponse`. |
| `GET` | `/api/v1/sessions/{session_id}/commands` | Lists authenticated user's voice command history for the session (newest first, owner-isolated). |

---

## Planned Endpoints (Sprint 6)

### Sessions (Sprint 6)
| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/sessions` | Create sleep session (supports `Idempotency-Key` header). |
| `GET` | `/api/v1/sessions` | List user's previous sessions (paginated). |
| `GET` | `/api/v1/sessions/{session_id}` | Fetch session details, stage, and queue. |
| `PATCH` | `/api/v1/sessions/{session_id}` | Update configured timer, stage, or active state. |
| `POST` | `/api/v1/sessions/{session_id}/complete` | Mark session completed/stopped with UTC `ended_at`. |
| `POST` | `/api/v1/sessions/{session_id}/events` | Record playback/interaction event. |

## Shared Enums
- **`ContentCategory` (11):** `science_and_technology`, `history`, `mystery`, `space_and_astronomy`, `psychology`, `philosophy`, `mythology`, `fiction_and_storytelling`, `general_knowledge`, `nature_and_wildlife`, `educational_podcasts`
- **`NarrationStyle` (5):** `calm`, `warm`, `storyteller`, `documentary`, `whispered` *(displayed on Android as **Deep Sleep** with ultra-slow, low-pitch, breath-paced TTS tuning)*
- **`SupportedLanguages` (2):** `en` (English), `hi` (हिन्दी / Hindi)
- **`SessionStage` (4):** `beginning`, `middle`, `wind_down`, `final` *(adaptive personalization strategies, not clinical sleep stages)*
