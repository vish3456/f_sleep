# SleepFlow

SleepFlow is an AI-powered, Android-first bedtime companion designed to eliminate unnecessary scrolling, searching, and decision-making before sleep.

> "Your interests. Your stories. Your quiet time. Without the endless scrolling."

## Architecture
- **Android (`android/`)** — Native Kotlin + Jetpack Compose + Material 3 + MVVM / Clean Architecture. Owns UI, permissions, user-initiated voice capture, playback, timers, and local persistence.
- **Backend (`backend/`)** — Python + FastAPI modular monolith (`api`, `core`, `database`, `models`, `schemas`, `repositories`, `services`). Owns FastAPI JWT authentication (Argon2id password hashing), user profiles, content intelligence, recommendations, voice command interpretation, and session orchestration.
- **Database (`database/mongodb/`)** — **MongoDB Atlas** accessed via PyMongo `AsyncMongoClient`, with `$jsonSchema` validation, compound/unique/partial indexes, Atlas Vector Search readiness (768-dim cosine index), and strict application-layer user isolation (`UserScopedRepository`) across all 22 collections (18 user-owned + 4 shared).
- **Storage (`backend/app/services/storage/`)** — Pluggable `StorageProvider` interface (`LocalDiskStorageProvider` for dev; S3 / Cloudflare R2 adapter slot for production).
- **AI Layer (`backend/app/services/ai/`)** — Interchangeable `AIProvider` interface so Gemini or another LLM provider can be swapped without coupling domain logic.

## Repository Layout
```text
sleepflow-starter-kit/
├── android/
├── backend/
├── database/mongodb/
│   ├── init_schema.py
│   └── atlas_vector_index.json
├── docs/
│   ├── product-requirements.md
│   ├── architecture.md
│   ├── database-schema.md
│   ├── api-contract.md
│   ├── android-module-plan.md
│   ├── screen-architecture.md
│   ├── deployment-runbook.md
│   ├── sprint-1-plan.md
│   ├── sprint-progress.md
│   └── technical-decisions.md
└── .gitignore
```

## Prerequisites
- Android Studio (with bundled JBR OpenJDK 21 / JDK 17+) and Android SDK 36
- Python 3.11+
- MongoDB Atlas cluster (M0 free tier works great) or local MongoDB instance

## Backend Quick Start
```powershell
cd sleepflow-starter-kit/backend
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements-dev.txt
copy .env.example .env
pytest -v
uvicorn app.main:app --reload
```
- **Production Backend (Render):** `https://f-sleep.onrender.com` (API base: `https://f-sleep.onrender.com/api/v1/`)
- OpenAPI docs: `http://127.0.0.1:8000/docs` (local) · `https://f-sleep.onrender.com/docs` (live)
- Liveness probe: `http://127.0.0.1:8000/health` (local) · `https://f-sleep.onrender.com/health` (live)
- Readiness probe: `http://127.0.0.1:8000/health/ready` (local) · `https://f-sleep.onrender.com/health/ready` (live)

## MongoDB Atlas Schema Bootstrap
1. Set `MONGODB_URI`, `MONGODB_DB_NAME=sleepflow`, and a random 32+ char `JWT_SECRET_KEY` in `backend/.env`.
2. From `sleepflow-starter-kit/`, apply `$jsonSchema` validators and indexes for all 22 collections:
   ```powershell
   .\backend\.venv\Scripts\python.exe .\database\mongodb\init_schema.py
   ```
   Or from `sleepflow-starter-kit\backend\`:
   ```powershell
   .\.venv\Scripts\python.exe ..\database\mongodb\init_schema.py
   ```
3. *(Sprint 4+)* In MongoDB Atlas → **Search & Vector Search**, create the vector index defined in `database/mongodb/atlas_vector_index.json`.

## Android Quick Start
```powershell
cd sleepflow-starter-kit/android
# Set JAVA_HOME to Android Studio JBR (or JDK 17) and ANDROID_HOME to your Android SDK
.\gradlew.bat testDebugUnitTest assembleDebug
```
Both debug (default) and release builds target `https://f-sleep.onrender.com/api/v1/`. To point a debug build at a local backend instead, pass `-PapiBaseUrl=http://10.0.2.2:8000/api/v1/` or set `api.base.url` in `android/local.properties`.

## Configuration
Copy `backend/.env.example` to `backend/.env`. Never commit `.env` or secrets. Keep `MONGODB_URI`, `JWT_SECRET_KEY`, and storage/AI credentials strictly on the backend.

## Sprint Status
- **Sprint 1 — Foundation:** Complete (MongoDB Atlas schema, JWT/Argon2id helpers, `StorageProvider`, Midnight Minimal design system, Gradle 8.13 wrapper).
- **Sprint 2 — Onboarding, Auth & Personalization:** Complete (`/api/v1/auth/*`, MongoDB-backed `/api/v1/profile*` with `DELETE /api/v1/profile`, Android Splash → Welcome → Auth → Interests → Narration → Timer → Home → Settings flow).
- **Sprint 3 — AI Content Generation & Narration:** Complete (`GeminiAIProvider` using `gemini-3.5-flash-lite` + `LocalCalmAIProvider` 66-story EN/HI fallback, long-form 5–9 chapter prompts, safety checks, `/api/v1/content/*`, Android `TextToSpeech` `SessionPlayerScreen`).
- **Sprint 4 — Recommendation Engine, Curated Content & Hindi/Voice:** Complete (16 verified public-domain curated items in EN/HI, deterministic weighted scoring, `/api/v1/recommendations*`, `/api/v1/feedback`, Hindi `hi` support, **Deep Sleep** / **Calm** acoustic TTS tuning).
- **Sprint 5 — Voice Interaction:** Complete (user-initiated `SpeechRecognizer` tap-to-talk with `en-IN`/`en-US`/`hi-IN`, multi-hypothesis `alternatives`, hybrid English/Hinglish/Hindi rule-based + validated LLM router, `POST`/`GET /api/v1/sessions/{session_id}/commands`, quick touch commands & text fallback).
- **Sprint 6 — Media3 Playback, Sessions & Listening History:** Complete (`PlaybackService` with `Media3 ExoPlayer` + `MediaSessionService`, 60s gradual ease-out fade, `/api/v1/sessions` CRUD + idempotency + events, **Listening History** screen).
- **Universal Phase 3 — Share-to-SleepFlow & Saved Content Library:** Complete (`saved_content`, SSRF-safe URL normalization & oEmbed/OpenGraph metadata, `/api/v1/content/shared` + `/saved`, Android `ACTION_SEND` receiver, `ShareIntakeScreen` with explicit consent toggle, `SavedLibraryScreen`, and player **Save** chip).
- **Universal Phase 4 — User Interest Intelligence & Semantic Retrieval:** Complete (17-collection schema with `user_content_signals` & `user_interest_profiles`, 768-dim bilingual `EmbeddingProvider`, `/api/v1/intelligence/*`, semantic + avoided-penalty recommendation scoring, temporal-split offline evaluator, Android **AI Interest Profile** screen).
- **Universal Phase 5 — Universal Provider Integrations:** Complete (19-collection schema with `connected_accounts` & `provider_capabilities`, `ContentProvider` registry, Fernet-encrypted OAuth tokens + signed JWT `state` callbacks, zero-OAuth SSRF/XXE-safe **RSS & Podcasts** adapter, capability-honest **YouTube** & **Spotify** adapters, `/api/v1/integrations/*`, Android **Connected Apps** screen — 16 screens total).
- **Universal Phase 6 — Exhausted Mode & Universal Automation Engine:** Complete (21-collection schema with `automation_preferences` & `automation_events`, official YouTube Data API v3 search via optional `YOUTUBE_API_KEY` or OAuth token, transparent bedtime ranking + Shorts filter + avoided-topic penalty, saved-library & smart-search fallback, `/api/v1/automation/*`, Home toggle & Android **Exhausted Mode** screen — 17 screens total).
- **Universal Phase 8 — Testing & Production Readiness:** Complete (sliding-window rate limiting + security headers, Android `DataStoreOfflineCacheStore` for offline profile & story continuity, ProGuard release rules, hardening test suites, and [deployment-runbook.md](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/docs/deployment-runbook.md)).
- **Story-Based Video Generation:** Complete (22-collection schema with `story_videos`, bilingual EN/HI storyboard director, AI-illustrated Ken Burns **Ambient Story Cinema** + vivid Compose `Canvas` fallback synced to every chapter, authenticated **Google Veo** MP4 stream proxy via Media3 `PlayerView`, `/api/v1/content/{id}/video` & `/videos`, and **Story video** / fullscreen controls inside `SessionPlayerScreen`).
- **Pro Experience Upgrade (19 Screens):** Complete (on-device 6-channel procedural `AudioTrack` **Ambient Soundscape Mixer** & **Soundscape Studio**, animated multi-petal **Breathing Studio** (`4-7-8`, Box Calm, Coherent Slow), **Evening Rhythm Insights** (`GET /api/v1/sessions/insights`, non-clinical), upgraded Midnight Minimal design system with nebula aura/twinkling stars/glass borders/haptics, Home mood pills + quick-dial timer + custom story prompt, and Session Player circular timer ring + 18-bar waveform + OLED **Night dim**).
- **DSA Algorithmic Intelligence Upgrade (21 Screens):** Complete (backend **Personalized PageRank + Disjoint Set Union + Dijkstra** Knowledge Graph at `GET /api/v1/intelligence/constellation`, **0/1 Knapsack DP** `O(N * W)` Sleep-Arc optimizer at `POST /api/v1/recommendations/sleep-arc`, pure-Kotlin **Weighted Prefix Trie + Levenshtein + O(1) LRU Cache**, **Dream Journey DAG** story branching, interactive **Mind Constellation** (**20th screen**) with Fruchterman-Reingold physics, and **Sleep-Arc DP Studio** (**21st screen**)).
- **Cognitive Logic Core (22 Screens):** Complete (backend **Beta-Bernoulli Contextual Bandit** with Thompson Sampling + Bayesian UCB at `/api/v1/recommendations/bandit-pick` & `/bandit-state`, **Forward-Chaining Logic Constraint Solver (`R1`–`R8`)** with Dijkstra conflict resolution at `POST /api/v1/intelligence/reason-night`, pure-Kotlin **`BinaryPriorityHeap`**, progressive **adaptive speech-rate deceleration**, and **Cognitive Sleep Architect** (**22nd screen**) with 1-tap full-night launch).

## Product Guardrails
- Inactivity is **not** proof of sleep.
- SleepFlow cannot power off or forcibly lock the device; it stops playback when the configured session timer ends.
- Voice capture is user-initiated only; no always-on wake-word listening in v1.
- Raw voice recordings are not stored by default (`voice_commands` enforces `additionalProperties: false`).
- Curated external content must be legally reusable/licensed and preserve source attribution.
