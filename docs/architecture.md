# SleepFlow — Technical Architecture

## System Overview
```text
┌──────────────────────────────────────────────────────────┐
│                  Android Application                     │
│ Jetpack Compose UI (Midnight Minimal — core/design)      │
│ MVVM + Clean Architecture (ViewModel + StateFlow)        │
│ Voice capture (SpeechRecognizer, user-initiated)         │
│ Media3 ExoPlayer + MediaSessionService | Session timer   │
│ Retrofit/OkHttp (JWT Bearer) | Room | DataStore          │
└───────────────────────────┬──────────────────────────────┘
                            │ HTTPS / JSON (/api/v1)
┌───────────────────────────▼──────────────────────────────┐
│              FastAPI Backend (Modular Monolith)          │
│ api/v1/routes -> services -> repositories -> database    │
│ core/ (config, logging, exceptions, JWT + Argon2id auth) │
│ UserScopedRepository (application-layer user isolation)  │
│ Request ID middleware | Standardized error envelope      │
│ AIProvider (services/ai) | StorageProvider (storage)     │
└─────────────┬──────────────────────────┬─────────────────┘
              │                          │
┌─────────────▼────────────┐   ┌─────────▼─────────────────┐
│ MongoDB Atlas            │   │ External Providers        │
│ 14 collections + indexes │   │ AI (Gemini/etc., Sprint 3)│
│ $jsonSchema validators   │   │ Audio Storage (Local/S3/R2│
│ Atlas Vector Search (768)│   │ via StorageProvider)      │
└──────────────────────────┘   └───────────────────────────┘
```

## Responsibility Boundaries
### Android (`android/app/src/main/java/com/sleepflow/`)
- `core/`: `network/`, `database/`, `permissions/`, `common/`, `design/` (`theme/`, `components/`).
- `data/`: `local/`, `remote/`, `repository/` (DTOs, caches, API implementations).
- `domain/`: `model/`, `repository/`, `usecase/`.
- `features/`: `onboarding/`, `authentication/`, `home/`, `interests/`, `voice/`, `content/`, `playback/`, `sleep/`, `history/`, `settings/`.
- `services/`: `PlaybackService.kt` (Media3 `MediaSessionService`).
- `MainActivity.kt`.

### Backend (`backend/app/`)
- `api/v1/routes/` & `api/v1/router.py` — thin HTTP controllers.
- `core/` — `config.py`, `logging.py`, `exceptions.py`, `security.py` (Argon2id + PyJWT).
- `database/` — `connection.py` (PyMongo `AsyncMongoClient`), `dependencies.py`, `schema.py` (`$jsonSchema` validators + indexes).
- `models/` — persistence document models (Sprint 2+).
- `schemas/` — Pydantic request/response contracts (`common.py`, `profile.py`).
- `repositories/` — `base.py` (`UserScopedRepository` isolation guard) + domain repositories (Sprint 2+).
- `services/` — `ai/`, `storage/`, `generation/`, `recommendation/`, `personalization/`, `content/`, `voice/`, `sessions/`.
- `main.py` — app factory with MongoDB lifespan, CORS, `X-Request-ID` middleware, exception handlers, `/health`, `/health/ready`.

### Database (`database/mongodb/`)
- MongoDB Atlas with 14 collections across Identity, Personalization, Content, Sessions, Voice, and Generation.
- Strict `$jsonSchema` validation and compound/unique/partial indexes applied via `init_schema.py`.
- Application-layer user isolation enforced by `UserScopedRepository` on every user-owned query/write (using the verified JWT `user_id`).
- Atlas Vector Search (`vector(768)`, cosine similarity) configured via `atlas_vector_index.json` for Sprint 4+ semantic retrieval.

## Adaptive Session Pacing Model
`BEGINNING → MIDDLE → WIND_DOWN → FINAL → STOPPED / COMPLETED`

These four stages are personalization pacing strategies (NOT medically validated sleep stages). The user-configured hard timer is the primary stopping mechanism.

## Recommendation Baseline
Start with deterministic metadata filtering and transparent weighted scoring:
`score = w1*interest_similarity + w2*duration_fit + w3*feedback_score + w4*novelty + w5*stage_fit`

Introduce Atlas Vector Search semantic similarity only when catalogue size and user feedback warrant it.

## API Conventions
- Prefix: `/api/v1` (system probes at `/health` and `/health/ready`).
- UUID string identifiers (`_id`) and UTC datetime timestamps.
- Standardized error envelope: `{"error": {"code", "message", "details", "request_id"}}`.
- `X-Request-ID` correlation header on every response.
- `Idempotency-Key` support for session creation.
- MongoDB credentials, JWT secret, and storage keys strictly backend-only.
