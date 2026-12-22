# Sprint 1 — Foundation

## Objective
Create a clean, reproducible, architecture-aligned foundation so Android, FastAPI backend, and MongoDB Atlas database can evolve independently without rework.

## Sprint 1 Scope
1. Repository layout preserved under `sleepflow-starter-kit/`.
2. FastAPI modular monolith backend (`core`, `database`, `models`, `schemas`, `repositories`, `services`, `api/v1/routes`), Argon2id + PyJWT auth helpers, `/health`, `/health/ready`, validated `/api/v1/profile` stubs, `AIProvider` interface, `StorageProvider` interface (`local` + `s3` stub), `pytest` suite, and `.env.example`.
3. MongoDB Atlas schema module (`backend/app/database/schema.py`), `UserScopedRepository` isolation guard (`backend/app/repositories/base.py`), `database/mongodb/init_schema.py`, and `database/mongodb/atlas_vector_index.json` covering all 14 Master Spec §5 collections.
4. Android Gradle 8.13 wrapper, toolchain alignment (AGP 8.13.2 / Kotlin 2.2.0 / `compileSdk 36` / `targetSdk 35`), `core/design` Midnight Minimal design system, `core/common`, `core/network`, `core/permissions`, `domain/model`, MVVM Home shell, and JUnit tests.
5. Complete living documentation set (`README.md` + 7 Master Spec §11 docs).

## Definition of Done
- Backend `pytest` suite passes and live `uvicorn` probe returns HTTP 200 for `/health`, `/health/ready`, `/docs`, and `/api/v1/profile`.
- Schema tests confirm all 14 collections have `$jsonSchema` validators + indexes, `voice_commands` blocks raw audio fields, `atlas_vector_index.json` is valid (768 dims, cosine), and `UserScopedRepository` prevents owner spoofing.
- Security tests confirm Argon2id hashing and JWT token roundtrip/expiry/signature/type validation.
- Android `gradlew.bat testDebugUnitTest assembleDebug` succeeds and produces a debug APK.
- No secrets committed; no claims of clinical sleep detection or device power-off.

## Explicitly Deferred to Later Sprints
Live LLM calls, TTS narration, `/api/v1/auth/*` endpoints wired to MongoDB `users`, S3/R2 storage adapter, Media3 playback service, `SpeechRecognizer` integration, recommendation ranking, and production deployment.
