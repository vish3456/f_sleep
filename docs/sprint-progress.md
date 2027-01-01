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

## Universal Spec Phase 4 Checklist (User Interest Intelligence & Semantic Retrieval)
- [x] Extended MongoDB Atlas schema to **17 collections** adding owner-scoped `user_content_signals` and `user_interest_profiles` (unique `(user_id, topic)`).
- [x] Added interchangeable `EmbeddingProvider` + `DeterministicHashEmbeddingProvider` (768-dim L2-normalized bilingual EN/HI concept vectors matching `atlas_vector_index.json`).
- [x] Added `/api/v1/intelligence/analyze`, `GET /interests`, `PATCH /interests/{topic}`, `POST /feedback`, and `DELETE /interests` with provenance, confidence, horizons (`long_term`/`emerging`/`session_specific`), and `is_avoided` controls.
- [x] Upgraded `RecommendationService` with cached `content_embeddings`, cosine `semantic_similarity`, `avoided_penalty`, and `GET /api/v1/recommendations`.
- [x] Added offline recommendation evaluation harness (`services/recommendation/evaluator.py`: `Precision@K`, `Recall@K`, `NDCG@K`, coverage, diversity, novelty, temporal split).
- [x] Added Android **AI Interest Profile** screen (`InterestIntelligenceScreen` reachable from Settings) to inspect scores/confidence/provenance, avoid/allow topics, and reset inferred interests.

## Universal Spec Phase 5 Checklist (Universal Provider Integrations)
- [x] Added `cryptography>=43.0,<46.0` and optional integration settings (`TOKEN_ENCRYPTION_KEY`, `OAUTH_REDIRECT_BASE_URL`, `YOUTUBE_CLIENT_ID`/`SECRET`, `SPOTIFY_CLIENT_ID`/`SECRET`) to `config.py` and `.env.example`.
- [x] Extended MongoDB Atlas schema to **19 collections** (15 user-owned + 4 shared) adding `connected_accounts` (cascade-deleted on `DELETE /api/v1/profile`) and `provider_capabilities`.
- [x] Added Fernet token encryption & short-lived signed JWT OAuth2 `state` helpers in `backend/app/core/token_crypto.py` (never exposing provider tokens to Android).
- [x] Built modular provider framework (`backend/app/integrations/`): `ContentProvider` ABC, `ProviderRegistry`, `SleepFlowNativeProvider`, zero-OAuth SSRF/XXE-guarded `RssPodcastProvider` (RSS 2.0 + Atom, 2 MB cap), capability-honest `YouTubeProvider` (external handoff per ToS), and `SpotifyProvider` (Premium active-device limitation disclosed).
- [x] Mounted `/api/v1/integrations` routes (`GET ""`, `GET /{provider}`, `GET /{provider}/capabilities`, `POST /{provider}/authorize`, `GET /{provider}/callback`, `POST /{provider}/discover`, `DELETE /{provider}`).
- [x] Added Android **Connected Applications** screen (`ConnectedAppsScreen`, **16th screen**, reachable from Settings) with capability chips, honest limitations, RSS/Podcast connect dialog + episode discovery, OAuth browser launch when configured, and disconnect.
- [x] Backend `pytest -v`: **58/58 passed** (12.36s); Android `gradlew.bat testDebugUnitTest assembleDebug`: **37/37 passed** (13 suites, 0 failures) & `BUILD SUCCESSFUL`.

## Universal Spec Phase 6 Checklist (Exhausted Mode & Universal Automation Engine)
- [x] Added optional `YOUTUBE_API_KEY` config and official YouTube Data API v3 search (`search` + `videos` ISO-8601 duration enrichment, `parse_iso8601_duration`, `build_smart_search_url`) in [youtube/provider.py](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/backend/app/integrations/youtube/provider.py).
- [x] Extended MongoDB Atlas schema to **21 collections** (17 user-owned + 4 shared) adding `automation_preferences` and `automation_events` (both cascade-deleted on `DELETE /api/v1/profile`).
- [x] Built `AutomationRepository`, `AutomationService`, and `/api/v1/automation` routes (`GET /status`, `PATCH /preferences`, `POST /plan`, `POST /execute`, `POST /stop`, `GET /events`) combining interest profiles, explicit interests, saved YouTube creators/titles, language (`en`/`hi`), Shorts filtering (`< 3 min`), avoided-topic penalty, and `Smart Hybrid`/`Automatic`/`Assisted` modes.
- [x] Added graceful zero-key fallback: ranks user's saved YouTube videos first or returns a personalized `youtube.com/results?search_query=...` smart-search handoff with honest setup guidance and ToS disclosure.
- [x] Added Android **Exhausted Mode** toggle card on `HomeScreen` and dedicated **Exhausted Mode** screen (`ExhaustedModeScreen`, **17th screen**) with auto-run on toggle ON, `#1 Pick` match card, auto-launch handoff to YouTube, **Pick another**, and **SleepFlow audio** fallback.
- [x] Backend `pytest -v`: **63/63 passed** (19.76s); Android `gradlew.bat testDebugUnitTest assembleDebug`: **39/39 passed** (14 suites, 0 failures) & `BUILD SUCCESSFUL`.

## Universal Spec Phase 8 Checklist (Testing & Production Readiness)
- [x] Added per-client sliding-window rate limiter (`backend/app/core/rate_limit.py`: `auth` 20/min, `ai` 30/min, `api` 120/min; `/health`, `/health/ready`, `/docs`, `/openapi.json` exempt) and defensive security headers (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store` on `/api/v1/*`) in [main.py](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/backend/app/main.py).
- [x] Added `backend/tests/conftest.py` autouse rate-limiter reset fixture and [test_production_hardening.py](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/backend/tests/test_production_hardening.py) (security headers, 429 enforcement, `Retry-After`, `X-Request-ID`, secret hygiene).
- [x] Added Android `DataStoreOfflineCacheStore` ([OfflineCacheStore.kt](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/android/app/src/main/java/com/sleepflow/data/local/OfflineCacheStore.kt)) wired into `ProfileRepositoryImpl`, `RecommendationRepositoryImpl`, and `AuthRepositoryImpl` (falls back strictly on `IOException`, clears on `logout()`/`deleteAccount()`), plus [OfflineCacheResilienceTest.kt](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/android/app/src/test/java/com/sleepflow/data/repository/OfflineCacheResilienceTest.kt) (tested via real Retrofit + OkHttp interceptor).
- [x] Added Android release ProGuard rules ([proguard-rules.pro](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/android/app/proguard-rules.pro)), bumped `versionName = "1.0.0-rc1"`, and authored [deployment-runbook.md](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/docs/deployment-runbook.md).
- [x] Backend `pytest -v`: **67/67 passed** (17.21s); Android `gradlew.bat testDebugUnitTest assembleDebug`: **41/41 passed** (15 suites, 0 failures) & `BUILD SUCCESSFUL`.

## Story-Based Video Generation Checklist
- [x] Added optional `VIDEO_PROVIDER` (`ambient_cinema` | `veo` | `hybrid`), `VIDEO_MODEL_NAME` (`veo-2.0-generate-001`), and `VIDEO_ALLOW_STORYBOARD_FALLBACK` config + `.env.example`, and routed `/video` requests into the `"ai"` rate-limit bucket.
- [x] Extended MongoDB Atlas schema to **22 collections** (18 user-owned + 4 shared) adding owner-scoped `story_videos` (unique `(user_id, content_id)`, cascade-deleted on `DELETE /api/v1/profile`).
- [x] Built `backend/app/services/video/` (`StoryVideoProvider` ABC, bilingual EN/HI `storyboard.py`, zero-cost `AmbientCinemaVideoProvider`, `VeoVideoProvider` for Gemini API `predictLongRunning` + operation polling, and `StoryVideoService` handling both AI-generated and curated stories with honest fallback).
- [x] Mounted `GET /api/v1/content/videos`, `POST /api/v1/content/{content_id}/video`, and `GET /api/v1/content/{content_id}/video` (with `/videos` before `/{content_id}`).
- [x] Added `androidx.media3:media3-ui:1.5.1`, `StoryVideoDtos.kt`, `StoryVideoStage.kt` (live low-glare Compose `Canvas` animations for all 8 nocturnal atmospheres + looping muted Media3 `PlayerView` for Veo MP4 clips + fullscreen Cinema dialog + fade-out dimming), and **Story video** toggle chip inside `SessionPlayerScreen`.
- [x] Backend `pytest -v`: **71/71 passed** (20.61s); Android `gradlew.bat testDebugUnitTest assembleDebug`: **42/42 passed** (15 suites, 0 failures) & `BUILD SUCCESSFUL`.

## Status
All planned Universal SleepFlow phases (Sprints 1–6, Universal Phases 3–6 & 8, adaptive Midnight Minimal app icon, live Render URL, Story-Based Video Generation fixes, and the **SleepFlow Pro Experience Upgrade**) are complete and being verified below.

## Pro Experience Upgrade Checklist
- [x] Added `GET /api/v1/sessions/insights` (`CategoryAffinityItem`, `SessionInsightsResponse` with non-clinical disclaimer, registered before `/{session_id}`).
- [x] Upgraded `MidnightComponents.kt` (breathing nebula aura, twinkling stars, gradient glass cards, haptic gradient primary button, `SleepFlowQuickTile`) and added `material-icons-extended`.
- [x] Built real on-device procedural `AudioTrack` **Ambient Soundscape Mixer** (6 channels, 5 presets, fade sync) as reusable `SoundscapeMixerSheet` + **Soundscape Studio** (**18th screen**).
- [x] Built interactive **Guided Breathing Studio** (**19th screen**) with glowing multi-petal orb, 4-7-8 / Box Calm / Coherent Slow, gentle haptics, and story handoff.
- [x] Upgraded `HomeScreen` (time-aware greeting, mood pills, quick-dial timer, custom AI story prompt + spark chips, 2-column studio grid), `SessionPlayerScreen` (circular timer ring, 4-stage dots, 18-bar waveform, quick Pro bar, OLED **Night dim**), and `HistoryScreen` (**Evening Rhythm Insights** card).
- [x] Added smooth `fadeIn`/`fadeOut` transitions in `SleepFlowNavHost` and custom story launch parameters.
- [x] Added backend insights isolation/auth tests and Android `BreathingStudioViewModelTest` + `SoundscapeStateTest`.

## DSA Algorithmic Intelligence Upgrade Checklist (21 Screens)
- [x] Built backend **Knowledge Graph** (`interest_graph.py`): **Personalized PageRank** (`α=0.85`), **Disjoint Set Union**, and **Dijkstra** bridges + `GET /api/v1/intelligence/constellation`.
- [x] Built backend **0/1 Knapsack DP Sleep-Arc Optimizer** (`sleep_arc_optimizer.py`): bounded `O(N * W)` DP + monotonic calm-descent ordering + `POST /api/v1/recommendations/sleep-arc`.
- [x] Built pure-Kotlin **Weighted Prefix Trie + Wagner-Fischer Levenshtein + O(1) LRU Cache** (`CommandTrieEngine.kt`), **Dream Journey DAG** (`DreamJourneyDag.kt`), and **Fruchterman-Reingold + Dijkstra** engine (`ConstellationGraphEngine.kt`).
- [x] Built **Mind Constellation** (**20th screen**, draggable starfield + glowing golden Dijkstra bridges + telemetry) and **Sleep-Arc DP Studio** (**21st screen**, exponential curve Canvas + duration/slope optimizer + DP trace + 1-tap play handoff).
- [x] Upgraded `HomeScreen` (Trie/Levenshtein instant matches, LRU recent prompts, Constellation & Sleep-Arc tiles), `SessionPlayerScreen` (**Branch** DAG modal + dream trail breadcrumb + Trie voice suggestions + Sleep-Arc queue handoff), and `SleepFlowNavHost`.
- [x] Added `test_dsa_algorithms.py` + `CommandTrieEngineTest`, `DreamJourneyDagTest`, `ConstellationGraphEngineTest`.

## Cognitive Logic Core Checklist (22 Screens)
- [x] Built backend **Contextual Beta-Bernoulli Bandit** (`contextual_bandit.py`, Thompson Sampling + Bayesian UCB) at `POST /api/v1/recommendations/bandit-pick` & `GET /bandit-state`.
- [x] Built backend **Forward-Chaining Logic Constraint Solver (`R1`–`R8`)** (`bedtime_reasoner.py`) with Dijkstra avoided-topic pivot & arousal-mismatch conflict resolution at `POST /api/v1/intelligence/reason-night`.
- [x] Built pure-Kotlin **`BinaryPriorityHeap<T>`**, **`computeAdaptiveSpeechRate`**, and offline mirrors in `BedtimeLogicEngine.kt`; wired progressive speech deceleration into `SessionPlayerViewModel`.
- [x] Built **Cognitive Sleep Architect** (**22nd screen**, `CognitiveArchitectScreen.kt`) with live Beta posterior uncertainty `Canvas`, conflict alerts, proof trace, and 1-tap full-night launch (soundscape + story + voice + speed + timer + Night Dim).
- [x] Fixed deprecated `Icons.AutoMirrored.Rounded.VolumeOff/VolumeUp` warnings in `SoundscapeMixerSheet.kt`.
- [x] Added `test_cognitive_logic.py` and `BedtimeLogicEngineTest.kt`.
