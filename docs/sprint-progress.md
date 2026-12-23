# SleepFlow — Sprint Progress

## Roadmap Status
| Sprint | Focus | Status |
|---|---|---|
| **Sprint 1** | Foundation (repo, backend, MongoDB Atlas schema, JWT/Argon2id auth, StorageProvider, Android shell, Midnight Minimal, docs) | **Complete** |
| **Sprint 2** | Onboarding, `/api/v1/auth/*`, Personalization & MongoDB Profile APIs | **Complete** |
| **Sprint 3** | AI Content Generation, Safety Checks, Content APIs & Android TTS Player | **Complete** |
| **Sprint 4** | Recommendation Engine, Curated Public-Domain Content & Feedback | **Complete** |
| Sprint 5 | Voice Interaction (SpeechRecognizer + Hybrid Intent Router) | Pending |
| Sprint 6 | Media3 Playback & Sleep Session Management | Pending |
| Sprint 7 | End-to-End Integration, Offline & Privacy Testing | Pending |
| Sprint 8 | MVP Release Preparation | Pending |

## Sprint 1 Checklist
- [x] Existing starter kit audited and migrated from Supabase to **MongoDB Atlas** (`pymongo[srv]` `AsyncMongoClient`).
- [x] Backend modular monolith packages established (`core/`, `database/`, `models/`, `schemas/`, `repositories/`, `services/{ai,storage,generation,recommendation,personalization,content,voice,sessions}/`).
- [x] FastAPI JWT auth (`PyJWT`) + `Argon2id` password hashing (`argon2-cffi`) implemented in `app/core/security.py`.
- [x] Pluggable `StorageProvider` (`LocalDiskStorageProvider` + `S3CompatibleStorageProvider` stub) added in `app/services/storage/`.
- [x] 14-collection MongoDB `$jsonSchema` validators, compound/unique/partial indexes, `UserScopedRepository` isolation guard, `init_schema.py`, and `atlas_vector_index.json` created.
- [x] Obsolete `supabase/` folder and Postgres migration test removed.
- [x] Android `core/design` Midnight Minimal design system, domain models, MVVM `HomeRoute`/`HomeViewModel` shell, `testDebugUnitTest` (5/5 passed), and `assembleDebug` (`BUILD SUCCESSFUL`) verified.
- [x] All 7 living documentation files synchronized to MongoDB Atlas.
- [x] Backend `pytest` (25/25 passed) + live `uvicorn` probe verified (HTTP 200 on `/health`, `/health/ready`, `/docs`, `/api/v1/profile` with `X-Request-ID`).
- [ ] Live MongoDB Atlas `init_schema.py` execution (requires your `MONGODB_URI` in `backend/.env`).

## Sprint 2 Checklist
- [x] `decode_refresh_token` added to `app/core/security.py`.
- [x] MongoDB `UserRepository` (`UserScopedRepository`-guarded across all 11 user-owned collections on delete).
- [x] `/api/v1/auth/register`, `/login`, `/refresh`, `/me` and protected `/api/v1/profile` (`GET`/`PATCH`/`DELETE`), `/api/v1/profile/interests` (`GET`/`POST`) implemented.
- [x] Android Navigation Compose, Retrofit + OkHttp + `AuthInterceptor` (single-refresh on `401`), DataStore `TokenStore`, `kotlinx-serialization`, and debug-only cleartext network security config added.
- [x] Android screens built: Splash, Welcome, Auth (Sign Up / Sign In), Interests (11 categories, onboarding + edit), Narration Preferences, Timer Config, personalized Home Dashboard, and Settings (with Sign Out + Delete Account).
- [x] Backend `pytest` (22/22 passed) + live probe (`/health` 200, `/health/ready` `"ready"`, `/api/v1/profile` 401 unauth) verified.
- [x] Android `testDebugUnitTest` (11/11 passed) + `assembleDebug` (`BUILD SUCCESSFUL`) verified.

## Sprint 3 Checklist
- [x] `AIProvider` extended with chunking, token, cost, latency, and prompt-version metadata.
- [x] `GeminiAIProvider` (REST via `httpx`, `x-goog-api-key` header auth, JSON mode, bounded retries) and `LocalCalmAIProvider` fallback implemented behind `resolve_ai_provider`.
- [x] Bedtime safety & quality validator (`services/generation/safety.py`) blocks distressing text and prohibited clinical sleep claims.
- [x] MongoDB `ContentRepository` (`generation_jobs`, `generated_content`, `content_items`) + `/api/v1/content/generate`, `GET /content`, `POST /content/search`, `GET /content/{content_id}` implemented with caching.
- [x] Android `AndroidTtsNarrationEngine` (`TTS_SERVICE` manifest query), `ContentRepositoryImpl`, `SessionPlayerViewModel`, `SessionPlayerScreen` (adaptive pacing indicator, timer countdown, `+15 min`, chunk controls, transcript toggle, "Another story", quiet Session Complete view) wired directly to Home's **Start my night**.
- [x] Backend `pytest` (**27/27 passed**) + live probe verified.
- [x] Android `testDebugUnitTest` (**14/14 passed**) + `assembleDebug` (`BUILD SUCCESSFUL`) verified.

## Sprint 4 Checklist
- [x] Verified public-domain curated catalogue (`services/content/curated_seed.py` — 3 sources, 8 calm items with UUID5 IDs, `source_url`, and `attribution`) + `database/mongodb/seed_curated.py` CLI.
- [x] Deterministic weighted-scoring recommendation engine (`0.35*interest + 0.20*duration + 0.20*feedback + 0.15*novelty + 0.10*stage_style`) supporting `hybrid`, `curated`, and `ai_generated` modes.
- [x] `FeedbackRepository` & `FeedbackService` persisting `user_feedback` and dynamically evolving `user_interests.preference_score` (`[0.05, 1.00]`).
- [x] `/api/v1/recommendations`, `/api/v1/recommendations/next`, and `/api/v1/feedback` (`POST`/`GET`) routes mounted.
- [x] Android `RecommendationRepositoryImpl`, personalized queue auto-loading in `SessionPlayerViewModel`, curated source attribution, personalization reason, **Like** / **Not for me** controls, skip tracking, and **Up next** preview card.
- [x] Fixed FastAPI `RequestValidationError` serialization via `jsonable_encoder` for Pydantic `@model_validator` errors.
- [x] Backend `pytest` (**32/32 passed**) + live probe verified.
- [x] Android `testDebugUnitTest` (**16/16 passed**) + `assembleDebug` (`BUILD SUCCESSFUL`) verified.

## Sprint 5 Entry Checklist (Voice Interaction)
1. Build hybrid backend intent router (`services/voice/`): deterministic rule-based commands + `AIProvider.classify_intent(...)` fallback.
2. Add `POST /api/v1/sessions/{session_id}/commands` logging transcripts/intents (NO raw audio) in `voice_commands`.
3. Add Android `SpeechRecognizer` wrapper with on-demand `RECORD_AUDIO` permission request (tap-to-talk only, zero background listening) and voice command overlay in `SessionPlayerScreen`.
