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

## Intelligence & Semantic Profiling (`/api/v1/intelligence`) — Implemented (Universal Phase 4)

| Method | Path | Summary |
|---|---|---|
| `POST` | `/api/v1/intelligence/analyze` | Classifies content category, topics, EN/HI language, bedtime suitability, and verifies 768-dim embedding. |
| `GET` | `/api/v1/intelligence/interests` | Returns user's provenance-tracked profile partitioned into `long_term`, `emerging`, `avoided` + recent signals (auto-hydrates from onboarding). |
| `PATCH` | `/api/v1/intelligence/interests/{topic}` | Lets user manually adjust score, horizon, or mark/unmark a topic as avoided at bedtime (`confidence = 1.0`, `source = "manual_edit"`). |
| `POST` | `/api/v1/intelligence/feedback` | Records an authorized signal in `user_content_signals` and evolves `user_interest_profiles` (`emerging` → `long_term` after 3 signals). |
| `DELETE` | `/api/v1/intelligence/interests` | Resets all inferred interest profiles and signals for the authenticated user. |
| `GET` | `/api/v1/intelligence/constellation` | Builds the user's weighted Knowledge Graph using **Personalized PageRank** (`α=0.85`), **Disjoint Set Union** clustering, and **Dijkstra** semantic bridges (optional `source_topic` / `target_topic` query params highlight a custom bridge). |
| `POST` | `/api/v1/intelligence/reason-night` | Runs the **Forward-Chaining Logic Constraint Solver (`R1`–`R8`)** resolving avoided-topic collisions (via Dijkstra graph pivot), arousal mismatches, and short-window packing into an executable `NightBlueprint` with proof trace. |

---

## Recommendations & Feedback (`/api/v1/recommendations`, `/api/v1/feedback`) — Implemented (Sprint 4 + Phase 4)

All endpoints require `Authorization: Bearer <access-jwt>`.

| Method | Path | Summary |
|---|---|---|
| `GET` / `POST` | `/api/v1/recommendations` | Returns a normalized weighted-scoring queue (`0.28*interest + 0.15*semantic + 0.17*duration + 0.18*feedback + 0.12*novelty + 0.10*stage_style - avoided_penalty`) with cached 768-dim embeddings, `breakdown`, and `reason`. |
| `POST` | `/api/v1/recommendations/sleep-arc` | Runs a bounded **0/1 Knapsack DP** (`O(N * W)`) + **Monotonic Calm-Descent** sequencer (`gentle` / `balanced` / `deep_drop`) returning timeline slots, fill utilization, smoothness score, and DP telemetry. |
| `POST` | `/api/v1/recommendations/bandit-pick` | Runs the **Beta-Bernoulli Contextual Multi-Armed Bandit** with temperature-blended **Thompson Sampling** & **Bayesian UCB** across 11 categories, returning posterior `μ ± σ`, decision mode (`exploit`/`explore`/`avoided`), and winning item. |
| `GET` | `/api/v1/recommendations/bandit-state` | Returns current Bayesian posterior state across all 11 category arms without fetching story chunks. |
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
| `GET` | `/api/v1/sessions/insights` | Returns non-clinical **Evening Rhythm Insights** (total evenings, calm minutes, average timer, category affinity shares, calm tip, and disclaimer). Registered before `/{session_id}`. |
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

## Universal Provider Integration Endpoints (`/api/v1/integrations`) — Implemented (Universal Phase 5)

All routes except the signed-`state` OAuth2 callback require `Authorization: Bearer <access-jwt>`. Encrypted OAuth tokens (`encrypted_access_token`, `encrypted_refresh_token`) are **never** serialized in any API response.

| Method | Path | Summary |
|---|---|---|
| `GET` | `/api/v1/integrations` | Lists all registered providers (`sleepflow`, `rss_podcast`, `youtube`, `spotify`) with capabilities, honest limitations, `is_configured`, and user connection status. |
| `GET` | `/api/v1/integrations/{provider}` | Returns single provider status merged with the authenticated user's connection metadata. |
| `GET` | `/api/v1/integrations/{provider}/capabilities` | Returns capability registry entry, OAuth scopes, playback mode, and limitations (`404` on unknown provider). |
| `POST` | `/api/v1/integrations/{provider}/authorize` | For `rss_podcast`: SSRF-validates & XML-parses public RSS/Atom URL and connects immediately. For OAuth2 (`youtube`, `spotify`): returns signed `state` + `authorization_url` when configured, or `503` with setup hint when credentials are unset. |
| `GET` | `/api/v1/integrations/{provider}/callback` | Validates short-lived signed JWT `state` bound to `(user_id, provider)`, exchanges OAuth code, and stores Fernet-encrypted tokens in `connected_accounts`. |
| `POST` | `/api/v1/integrations/{provider}/discover` | Discovers or searches normalized items from a connected provider (e.g., RSS/Atom podcast episodes). |
| `DELETE` | `/api/v1/integrations/{provider}` | Revokes and deletes the authenticated user's `connected_accounts` record (`422` for built-in `sleepflow`). |

---

## Universal Automation / Exhausted Mode Endpoints (`/api/v1/automation`) — Implemented (Universal Phase 6)

All automation endpoints require `Authorization: Bearer <access-jwt>`.

| Method | Path | Summary |
|---|---|---|
| `GET` | `/api/v1/automation/status` | Returns user's Exhausted Mode preferences, YouTube live search availability, top/avoided topics, and recent automation events. |
| `PATCH` | `/api/v1/automation/preferences` | Updates `exhausted_mode_enabled`, `automation_mode` (`smart_hybrid`/`automatic`/`assisted`), `preferred_provider`, `auto_handoff_youtube`, `max_video_duration_minutes`, and `allow_native_fallback`. |
| `POST` | `/api/v1/automation/plan` | Builds user interest context, generates a calm YouTube search query, ranks live API + saved YouTube candidates (or graceful smart-search fallback), and returns `#1` pick + alternatives without launching. |
| `POST` | `/api/v1/automation/execute` | Executes Exhausted Mode auto-pick, records `automation_events` + `automation_pick` signal, returns `should_auto_open_handoff` (`true` for `smart_hybrid`/`automatic`, `false` until confirmed for `assisted`), and YouTube ToS disclosure. |
| `POST` | `/api/v1/automation/stop` | Turns `exhausted_mode_enabled` off and logs a `stopped` event. |
| `GET` | `/api/v1/automation/events` | Lists authenticated user's recent automation events (newest first, owner-isolated). |

---

## Story Video Generation Endpoints (`/api/v1/content/*/video*`) — Implemented

All story video endpoints require `Authorization: Bearer <access-jwt>`.

| Method | Path | Summary |
|---|---|---|
| `GET` | `/api/v1/content/videos` | Lists the authenticated user's generated story videos (newest first, owner-isolated). |
| `POST` | `/api/v1/content/{content_id}/video` | Generates or returns cached chapter-synced **Ambient Story Cinema** (`render_mode: ambient_cinema`, zero cloud cost) or starts a long-running **Google Veo** MP4 render (`render_mode: veo_clip`) with honest fallback disclosure if unavailable. |
| `GET` | `/api/v1/content/{content_id}/video` | Returns stored story video; if `status == "rendering"`, polls Google Veo operation status and transitions to `ready` + `video_url` once completed. |

---

## Shared Enums
- **`ContentCategory` (11):** `science_and_technology`, `history`, `mystery`, `space_and_astronomy`, `psychology`, `philosophy`, `mythology`, `fiction_and_storytelling`, `general_knowledge`, `nature_and_wildlife`, `educational_podcasts`
- **`NarrationStyle` (5):** `calm`, `warm`, `storyteller`, `documentary`, `whispered` *(displayed on Android as **Deep Sleep** with ultra-slow, low-pitch, breath-paced TTS tuning)*
- **`SupportedLanguages` (2):** `en` (English), `hi` (हिन्दी / Hindi)
- **`SessionStage` (4):** `beginning`, `middle`, `wind_down`, `final` *(adaptive personalization strategies, not clinical sleep stages)*
