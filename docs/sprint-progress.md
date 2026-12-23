# SleepFlow — Sprint Progress

## Roadmap Status
| Sprint | Focus | Status |
|---|---|---|
| **Sprint 1** | Foundation (repo, backend, MongoDB Atlas schema, JWT/Argon2id auth, StorageProvider, Android shell, Midnight Minimal, docs) | **Complete** |
| **Sprint 2** | Onboarding, `/api/v1/auth/*`, Personalization & MongoDB Profile APIs | **Complete** |
| **Sprint 3** | AI Content Generation, Safety Checks, Content APIs & Android TTS Player | **Complete** |
| **Sprint 4** | Recommendation Engine, Curated Public-Domain Content & Feedback | **Complete** |
| **Sprint 5** | Voice Interaction (SpeechRecognizer + Hybrid Intent Router) | **Complete** |
| **Sprint 6** | Media3 Playback & Sleep Session Management | **Complete** |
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
- [x] Verified public-domain curated catalogue (`services/content/curated_seed.py` — 3 sources, 8 English + 8 Hindi calm items with UUID5 IDs, `source_url`, and `attribution`) + `database/mongodb/seed_curated.py` CLI.
- [x] Deterministic weighted-scoring recommendation engine (`0.35*interest + 0.20*duration + 0.20*feedback + 0.15*novelty + 0.10*stage_style`) supporting `hybrid`, `curated`, and `ai_generated` modes.
- [x] `FeedbackRepository` & `FeedbackService` persisting `user_feedback` and dynamically evolving `user_interests.preference_score` (`[0.05, 1.00]`).
- [x] `/api/v1/recommendations`, `/api/v1/recommendations/next`, and `/api/v1/feedback` (`POST`/`GET`) routes mounted.
- [x] Android `RecommendationRepositoryImpl`, personalized queue auto-loading in `SessionPlayerViewModel`, curated source attribution, personalization reason, **Like** / **Not for me** controls, skip tracking, and **Up next** preview card.
- [x] Full Hindi (`hi`) language support end-to-end: normalized `en`/`hi` validation, Devanagari bedtime prompts (`PROMPT_VERSION = "v2"`), 33 Hindi fallback story templates, 8 Hindi public-domain curated items, Hindi safety patterns, and Android Language selector across Onboarding, Settings, Home, and Player.
- [x] Sleep-inducing voice tuning (`SleepVoiceProfiles`): **Deep Sleep** (`whispered` wire key) & **Calm** presets with lower warm pitch, softer volume, adaptive stage deceleration, English/Devanagari sentence-boundary breathing pauses, and best installed calm voice selection.
- [x] Long-form story upgrade (`PROMPT_VERSION = "v3"`, `CURATED_CATALOG_VERSION = 2`): 6–9 rich immersive chapters across AI generation (`maxOutputTokens = 6144`, `60s` timeout / `65s` Android read timeout), all 16 curated public-domain items (in-place MongoDB upgrade preserving `_id`/feedback), all 66 local fallback stories (33 EN + 33 HI), calibrated `1.75 w/s` duration estimates, and seamless all-night auto-advance playback until the final 90 seconds of the sleep timer.
- [x] Fixed FastAPI `RequestValidationError` serialization via `jsonable_encoder` for Pydantic `@model_validator` errors.
- [x] Backend `pytest` (**32/32 passed**) + live probe verified.
- [x] Android `testDebugUnitTest` (**16/16 passed**) + `assembleDebug` (`BUILD SUCCESSFUL`) verified.

## Sprint 5 Checklist (Voice Interaction)
- [x] Backend `schemas/voice.py` (14 `VoiceIntent` values, `RoutingMode`, `ExecutionStatus`, normalized language validation).
- [x] Privacy-first `VoiceRepository` enforcing the exact 10 `voice_commands` keys (`additionalProperties: false`, zero raw audio fields, owner-scoped).
- [x] Hybrid intent router (`services/voice/intent_router.py` + `voice_service.py`): deterministic English + Hindi rule-based matcher with strictly validated `AIProvider.classify_intent(...)` LLM fallback and graceful `fallback`/`unknown`/`ignored` degradation.
- [x] Mounted `POST` and `GET /api/v1/sessions/{session_id}/commands` routes with Bearer JWT auth and updated `GeminiAIProvider.classify_intent(...)` schema prompt.
- [x] Android `RECORD_AUDIO` permission + `RecognitionService` query, `VoiceDtos`, `VoiceRepositoryImpl`, `AndroidSpeechRecognizerEngine` (user-initiated tap-to-talk only, zero background listening, `en-US` / `hi-IN`).
- [x] Midnight Minimal `ModalBottomSheet` in `SessionPlayerScreen` with privacy rationale, tap-to-speak button, live partial transcript, quick touch-command chips, text input alternative, and deterministic execution for all 14 intents.

## Sprint 6 Checklist (Media3 Playback & Sleep Session Management)
- [x] Backend `schemas/session.py`, owner-scoped `SessionRepository`, `SessionService`, and `/api/v1/sessions` routes (`POST`, `GET`, `GET /{id}`, `PATCH /{id}`, `POST /{id}/complete`, `POST /{id}/events`) with `Idempotency-Key` support and `session_queue` status sync.
- [x] Android Media3 dependencies (`media3-exoplayer`, `media3-session`, `media3-common` `1.5.1`), `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `POST_NOTIFICATIONS` manifest permissions, and `PlaybackService` (`MediaSessionService` with audio focus and becoming-noisy auto-pause).
- [x] Dual-path `AndroidTtsNarrationEngine`: synthesizes chunks to cached WAVs and plays via Media3 `MediaController` (lock-screen/notification metadata, background playback, smooth real-time fade volume) with automatic direct-TTS fallback.
- [x] `SleepFadeCalculator` gradual 60-second ease-out volume fade, `fade_started` / `item_started` / `item_completed` / `item_skipped` / `timer_extended` backend sync, `"Gently fading out..."` player indicator, and calm session summary on completion.
- [x] Calm Midnight Minimal **Listening History** screen (`HistoryRoute` / `HistoryViewModel` / `HistoryScreen`) wired from Home and `SleepFlowNavHost`.

## Universal Spec Phase 3 Checklist (Share-to-SleepFlow & Saved Content Library)
- [x] Extended MongoDB Atlas schema to **15 collections** adding owner-scoped `saved_content` (`idx_saved_content_user_created`, unique partial `uniq_saved_content_user_url`, cascade-deleted on `DELETE /api/v1/profile`).
- [x] Added SSRF-safe URL validator/normalizer (tracking-param stripping, YouTube/Spotify/Reddit/Audible/Kindle/Podcast/Web detection, public-host check) and injectable oEmbed/OpenGraph metadata fetcher with graceful `metadata_accessible: false` handling.
- [x] Added deterministic content intelligence classifier (category, topics, EN/HI language detection, `bedtime_suitability` + note) and consent-gated `influence_recommendations` (`false` by default).
- [x] Mounted `/api/v1/content/shared`, `GET/POST /api/v1/content/saved`, `PATCH/DELETE /api/v1/content/saved/{saved_id}` (before `/{content_id}`).
- [x] Implemented Android `ACTION_SEND` (`text/plain`) receiver (`ShareIntentParser`, `MainActivity` `singleTop` + `onNewIntent`), `ShareIntakeScreen` (topic/category confirmation + explicit recommendation consent switch), `SavedLibraryScreen` (provider badge, suitability, consent toggle, external handoff, delete), and **Save** chip in `SessionPlayerScreen`.

## Next Milestone (Universal Spec Phase 4 — User Interest Intelligence & Semantic Retrieval)
1. Add `user_content_signals` and provenance-tracked `user_interest_profiles` collections + `/api/v1/intelligence/*` (analyze, inspect, correct, reset, delete).
2. Wire embedding generation + Atlas Vector Search / cosine similarity retrieval.
3. Add offline recommendation evaluation harness (`Precision@K`, `Recall@K`, `NDCG@K`, diversity, novelty).
