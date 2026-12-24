# SleepFlow — Technical Decisions (ADR Log)

## ADR-001: Preserve `sleepflow-starter-kit/` Layout & Avoid Ancestor Git Mutations
- **Decision:** Keep all code inside `sleepflow-starter-kit/` without moving files or running `git init` automatically.
- **Rationale:** The parent workspace (`s_flow/`) currently has no `.git` directory and inherits an unrelated ancestor repository (`C:\Users\rajpu\.git`).

## ADR-002: Modular Monolith Backend (FastAPI)
- **Decision:** Organize the backend as a single FastAPI modular monolith (`api/`, `core/`, `database/`, `models/`, `schemas/`, `repositories/`, `services/`) with thin route handlers.
- **Rationale:** Matches Master Spec §4.2, avoids premature microservices complexity, and keeps domain boundaries explicit.

## ADR-003: Superseded by ADR-010 (MongoDB Schema Validators)
- *Previous Supabase SQL migration decision superseded when switching primary database from Supabase PostgreSQL to MongoDB Atlas.*

## ADR-004: Default Embedding Dimension (`768`, Cosine Similarity)
- **Decision:** Configure `content_embeddings` and `database/mongodb/atlas_vector_index.json` for `768`-dimensional cosine embeddings.
- **Rationale:** Matches common Gemini / sentence-embedding output dimensions for future Atlas Vector Search (Sprint 4+).

## ADR-005: Privacy-First Voice Command Storage
- **Decision:** `voice_commands` uses `additionalProperties: false` in its MongoDB `$jsonSchema` validator and stores only transcripts, intents, parameters, routing mode, and execution status — **no** raw audio fields.
- **Rationale:** Satisfies Master Spec §3.3, §5, and §9 privacy requirements (user-initiated capture only, no always-on listening, no default raw audio retention).

## ADR-006: Android Toolchain Alignment (Gradle 8.13 / AGP 8.13.2 / Kotlin 2.2.0 / SDK 36)
- **Decision:** Align Gradle plugin versions to AGP `8.13.2`, Kotlin `2.2.0`, Compose compiler plugin `2.2.0`, `compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`, and explicit JVM 17 target.
- **Rationale:** Matches the locally installed Android Studio JBR (OpenJDK 21), cached plugins, and installed Android SDK 36 platform.

## ADR-007: Consolidate Design System into `com.sleepflow.core.design`
- **Decision:** Replace the starter `com.sleepflow.ui.theme` package with `com.sleepflow.core.design.theme` and `com.sleepflow.core.design.components`.
- **Rationale:** Matches Master Spec §4.1 package structure and provides a single source of truth for Midnight Minimal tokens and reusable components.

## ADR-008: Superseded by ADR-011 (FastAPI JWT + Argon2id Auth)
- *Previous Supabase JWT placeholder decision superseded by FastAPI-managed JWT + Argon2id authentication.*

## ADR-009: Interchangeable `AIProvider` Interface
- **Decision:** Define an abstract `AIProvider` interface (`app/services/ai/provider.py`) with normalized dataclasses before adding any Gemini or LLM SDK dependency.
- **Rationale:** Keeps content generation and voice intent classification decoupled from a single vendor per Master Spec §7.

## ADR-010: MongoDB Atlas via PyMongo `AsyncMongoClient` (Replaces Supabase PostgreSQL)
- **Decision:** Use **MongoDB Atlas** as SleepFlow's primary database via official `pymongo[srv]>=4.10,<5.0` (`AsyncMongoClient`), avoiding deprecated `motor`. Define all 14 domain collections with strict `$jsonSchema` validators, unique/compound/partial indexes (`backend/app/database/schema.py`), `database/mongodb/init_schema.py`, and `database/mongodb/atlas_vector_index.json`.
- **Rationale:** User selected MongoDB Atlas for schema flexibility and future Atlas Vector Search support. PyMongo's built-in async client is the official forward-looking driver.

## ADR-011: FastAPI JWT + Argon2id Auth & Application-Layer User Isolation
- **Decision:** Implement authentication directly in FastAPI using `PyJWT` (separate `access` and `refresh` token types) and `argon2-cffi` (`Argon2id`) backed by MongoDB's `users` collection. Replace database-level RLS with mandatory application-layer isolation via `UserScopedRepository` (`backend/app/repositories/base.py`), which unconditionally overwrites `user_id` (or `_id` for `users`) from the verified JWT.
- **Rationale:** MongoDB does not ship Supabase-style RLS; centralizing owner scoping in a base repository prevents accidental cross-user data leaks.

## ADR-012: Pluggable `StorageProvider` for Generated Audio Assets
- **Decision:** Define `StorageProvider` (`backend/app/services/storage/provider.py`) with `LocalDiskStorageProvider` (including path-traversal protection) for dev/tests and `S3CompatibleStorageProvider` as the Sprint 3 production slot for AWS S3 / Cloudflare R2.
- **Rationale:** Avoids storing large binary audio blobs inside MongoDB documents while keeping object storage interchangeable and backend-controlled.

## ADR-013: Android Manual DI, Kotlinx Serialization & Debug-Only Cleartext Config
- **Decision:** Use a lightweight manual `AppContainer` (`SleepFlowApplication.container`), `kotlinx-serialization-json` + Retrofit `converter-kotlinx-serialization`, DataStore token persistence, and `res/xml/network_security_config.xml` (release blocks all cleartext; debug allows cleartext only via local dev config).
- **Rationale:** Avoids annotation-processing overhead (Hilt/KAPT) in early sprints, matches Kotlin 2.2 cleanly, and keeps release builds HTTPS-only while letting emulator/LAN testing reach the local FastAPI server.

## ADR-014: Gemini REST Adapter, Local Calm Fallback & Android TextToSpeech
- **Decision:** Implement `GeminiAIProvider` using `httpx.AsyncClient` with `x-goog-api-key` header auth (never URL query params), structured JSON mode, bounded retries, token/cost/latency tracking, and `LocalCalmAIProvider` as an opt-out fallback (`AI_ALLOW_LOCAL_FALLBACK=true`). On Android, wrap system `TextToSpeech` behind `NarrationEngine` with `<action android:name="android.intent.action.TTS_SERVICE" />` declared under `<queries>`.
- **Rationale:** Lets developers test the complete Sprint 3 generation-to-narration flow immediately without blocking on API billing/keys, switches cleanly to live Gemini once `GEMINI_API_KEY` is added, and keeps narration swappable for server-side TTS + Media3 in Sprint 6.

## ADR-015: Deterministic Weighted Recommendation Engine & Verified Public-Domain Seed
- **Decision:** Implement a transparent deterministic weighted scorer (`0.35*interest + 0.20*duration + 0.20*feedback + 0.15*novelty + 0.10*stage_style`) backed by 8 verified public-domain curated items across 3 sources (Project Gutenberg, NASA Science Public Domain, Wikimedia Public Domain Texts) with deterministic UUID5 IDs and explicit `source_url` / `attribution`. User feedback (`like`/`dislike`/`skip`/`rating`) dynamically evolves `user_interests.preference_score` clamped to `[0.05, 1.00]`.
- **Rationale:** Matches Master Spec §3.2C (avoid premature deep-learning rankers), respects licensing/attribution guardrails, and lets queues work cleanly in `hybrid`, `curated`, and `ai_generated` modes. Also fixed FastAPI `RequestValidationError` serialization via `jsonable_encoder(exc.errors())` so Pydantic `@model_validator` errors cleanly return HTTP `422` instead of `500`.

## ADR-016: Hindi (`hi`) Language Support & Acoustic Sleep-Voice Tuning Within Atlas Schema Bounds
- **Decision:** Add full Hindi (`hi`, Devanagari script) support across API validation (`en`/`hi` with alias normalization), bedtime LLM prompts (`PROMPT_VERSION = "v2"`), Hindi safety checks, 33 `LocalCalmAIProvider` Hindi templates, 8 Hindi curated public-domain items, and Android UI selectors (Onboarding, Settings, Home, Player). Keep backend `NarrationStyle` wire enum keys and `narration_speed` range (`0.75–1.50`) unchanged to stay 100% compatible with the live MongoDB Atlas `$jsonSchema` validator; relabel `WHISPERED` as **Deep Sleep** on Android and perform acoustic modulation (lower pitch `0.78`, slower effective rate down to `0.62x`, softer volume, adaptive stage deceleration, English/Devanagari sentence breathing pauses, and best-voice selection) inside `SleepVoiceProfiles` / `AndroidTtsNarrationEngine`.
- **Rationale:** Delivers a calm, sleep-inducing English and Hindi experience immediately without requiring live database validator migrations or breaking API contracts.

## ADR-017: Hybrid Privacy-First Voice Command Architecture (English & Hindi)
- **Decision:** Route user-initiated voice transcripts through a deterministic English + Hindi rule-based matcher (`services/voice/intent_router.py`) before calling `AIProvider.classify_intent(...)` as a fallback. Strictly whitelist LLM-returned intents and parameter shapes/bounds (`validate_llm_intent`), degrade gracefully to `routing_mode="fallback"` / `unknown` / `ignored` on LLM outages, and persist only the 10 schema-approved fields in `voice_commands` (`additionalProperties: false`, zero raw audio). On Android, wrap `SpeechRecognizer` behind `VoiceInputEngine` with on-demand `RECORD_AUDIO` permission, zero background listening, quick touch-command chips, and a typed-command alternative inside a `ModalBottomSheet`.
- **Rationale:** Keeps predictable bedtime commands instantaneous and cost-free, protects session state from unvalidated LLM output, satisfies Master Spec §3.3 & §9 privacy rules, and works gracefully when mic access or speech services are unavailable.

## ADR-018: Dual-Path Media3 PlaybackService, Gradual Ease-Out Fade & Idempotent Sleep Sessions
- **Decision:** Add a Media3 `ExoPlayer` + `MediaSessionService` (`PlaybackService.kt`) with audio-focus and becoming-noisy handling, connected from `AndroidTtsNarrationEngine` via `MediaController`. Synthesize narration chunks to pruned app-cache WAV files for real-time Media3 volume fading, lock-screen/notification controls, and background playback, falling back automatically to direct sentence-paced `TextToSpeech` if synthesis or service binding fails. Persist sleep sessions via `/api/v1/sessions` with `Idempotency-Key` deduplication and automatic `session_queue` status sync from session events.
- **Rationale:** Meets Master Spec §3.5–3.6 (Android owns playback, configurable hard timer + gradual fade, zero forced lock/power-off) while keeping offline and emulator playback resilient.

## ADR-019: Share-to-SleepFlow (`ACTION_SEND`) With SSRF-Safe Normalization & Explicit Consent
- **Decision:** Add the 15th MongoDB collection `saved_content` (owner-scoped via `UserScopedRepository`, cascade-deleted on `DELETE /api/v1/profile`, unique partial index on `(user_id, normalized_url)`). Validate shared URLs strictly (`http`/`https` only, blocking loopback/private/link-local/`.local` hosts from outbound fetches), strip tracking params, fetch public oEmbed/OpenGraph metadata with bounded timeouts/size caps, and classify category/topics/bedtime suitability. Treat sharing as **separate from liking**: `influence_recommendations` defaults to `false` and only updates `user_interests` when the user explicitly opts in via UI consent toggle.
- **Rationale:** Delivers universal content ingestion across YouTube, Spotify, Reddit, podcasts, books, and browsers without fragile scraping, unauthorized APIs, SSRF risk, or silent profile skewing.

## ADR-020: Provenance-Tracked Interest Profiles & 768-Dim Bilingual Semantic Embeddings
- **Decision:** Add `user_content_signals` and `user_interest_profiles` (17 collections total, 14 user-owned) with explicit `source`, `confidence`, `horizon` (`long_term`/`emerging`/`session_specific`), and `is_avoided` flags. Introduce an interchangeable `EmbeddingProvider` interface backed initially by `DeterministicHashEmbeddingProvider` (768-dim L2-normalized bilingual English/Hindi concept + char n-gram vectors matching `atlas_vector_index.json`), persist vectors in `content_embeddings`, upgrade recommendation scoring to blend metadata + semantic similarity minus avoided-topic penalties, and add a temporal-split offline evaluator (`services/recommendation/evaluator.py`).
- **Rationale:** Enables transparent, user-correctable interest learning and real semantic ranking immediately offline/in-tests, while keeping the 768-dim schema ready to swap in Gemini/cloud embeddings and Atlas Vector Search without changing recommendation callers.

## ADR-021: Capability-Honest Universal Provider Framework & Fernet Encrypted Token Storage
- **Decision:** Introduce `backend/app/integrations/` (`ContentProvider` ABC, `ProviderDescriptor`, `ProviderRegistry`) decoupling external content adapters from recommendation and session services. Extend MongoDB Atlas to **19 collections** (15 user-owned + 4 shared) adding `connected_accounts` (cascade-deleted on `DELETE /api/v1/profile`) and `provider_capabilities`. Encrypt provider OAuth access/refresh tokens at rest with `cryptography.fernet.Fernet` (`TOKEN_ENCRYPTION_KEY`, or domain-separated derivation from `JWT_SECRET_KEY` in local dev), bind OAuth callbacks to short-lived signed JWT `state` tokens, and never serialize tokens to Android. Ship a zero-OAuth working **RSS/Podcast** adapter (SSRF + XXE guarded, 2 MB cap) alongside capability-honest **YouTube** (`youtube.readonly`, external handoff per YouTube ToS) and **Spotify** (external handoff default; Premium active-device requirement disclosed) adapters that return HTTP `503` when server OAuth credentials are unset.
- **Rationale:** Satisfies Universal Master Spec §4.2, §4.3, §5.3, §7, and §11 without inventing unsupported third-party APIs, bypassing DRM, scraping behind auth, or exposing sensitive tokens to the mobile client.

## ADR-022: Exhausted Mode & Universal Automation Engine (Official YouTube Search + Smart Fallback)
- **Decision:** Implement `AutomationService` (`backend/app/services/automation/automation_service.py`) and MongoDB collections `automation_preferences` + `automation_events` (**21 collections total**, 17 user-owned). When Exhausted Mode is turned ON, SleepFlow constructs a calm query from the user's top interest profiles, explicit interests, saved YouTube creators/titles, language (`en`/`hi`), and session timer, queries the official **YouTube Data API v3** (`YOUTUBE_API_KEY` or connected OAuth token, enriching durations via `/videos` and filtering Shorts `< 3 min`), ranks candidates transparently (`0.34*interest/semantic + 0.24*suitability + 0.18*duration_fit + 0.14*novelty + 0.10*creator - 0.40*avoided`), and respects `Smart Hybrid`, `Automatic`, and `Assisted` modes. When live YouTube search isn't configured, it ranks the user's own saved YouTube videos first or returns a personalized `youtube.com/results?search_query=...` smart-search handoff with clear setup guidance.
- **Rationale:** Eliminates scrolling and decision fatigue when the user is exhausted while strictly honoring YouTube ToS (no scraping, no audio extraction, explicit external handoff disclosure, and 1-tap SleepFlow native audio fallback).

## ADR-023: Rate Limiting, Security Headers & Android Offline Cache Resilience (Phase 8)
- **Decision:** Add an inner FastAPI middleware enforcing per-client sliding-window rate limits (`auth`: 20/min, `ai`: 30/min, `api`: 120/min; health/docs exempt) and defensive headers (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store` on `/api/v1/*`), ordered inside `request_id_middleware` so `429` responses retain `X-Request-ID`. On Android, add `DataStoreOfflineCacheStore` (Kotlinx Serialization JSON) wired into `ProfileRepositoryImpl`, `RecommendationRepositoryImpl`, and `AuthRepositoryImpl`, serving cached profiles and bedtime stories **only** on `IOException` (never masking `401`/`403` auth errors) and clearing cache on `logout()` and `deleteAccount()`.
- **Rationale:** Protects auth and AI/automation endpoints from abuse while ensuring bedtime listening degrades gracefully during nighttime Wi-Fi drops, keeping dependencies minimal without requiring Room migrations.

## ADR-024: Dual-Mode Story Video Generation (Ambient Story Cinema + Interchangeable Veo Adapter)
- **Decision:** Add the 22nd MongoDB collection `story_videos` (18 user-owned, cascade-deleted on `DELETE /api/v1/profile`) and an interchangeable `StoryVideoProvider` abstraction (`backend/app/services/video/`). Default to zero-cost **Ambient Story Cinema** (`build_story_scenes` mapping bilingual EN/HI story chapters to low-glare nocturnal atmospheres, 3-stop hex palettes, motion styles, captions, and Veo-ready visual prompts rendered live via Jetpack Compose `Canvas` inside `StoryVideoStage.kt` with full-screen Cinema dialog and fade-out dimming). Support real cloud MP4 video clips via `VeoVideoProvider` (`predictLongRunning` + operation polling via `GEMINI_API_KEY` when `VIDEO_PROVIDER=veo|hybrid` and Veo billing is enabled), playing looping muted MP4s through Media3 `ExoPlayer`/`PlayerView` (`media3-ui:1.5.1`) and falling back gracefully to Ambient Story Cinema with honest disclosure if cloud rendering is unavailable.
- **Rationale:** Delivers beautiful chapter-synchronized bedtime video immediately on Render free tier with zero extra billing, while keeping a clean plug-in path for Google Veo MP4 generation.
