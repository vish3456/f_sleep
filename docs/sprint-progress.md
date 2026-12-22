# SleepFlow — Sprint Progress

## Roadmap Status
| Sprint | Focus | Status |
|---|---|---|
| **Sprint 1** | Foundation (repo, backend, MongoDB Atlas schema, JWT/Argon2id auth, StorageProvider, Android shell, Midnight Minimal, docs) | **Complete** |
| **Sprint 2** | Onboarding, `/api/v1/auth/*`, Personalization & MongoDB Profile APIs | **Complete** |
| Sprint 3 | AI Content Generation, TTS Narration & S3/R2 Audio Storage | Pending |
| Sprint 4 | Recommendation Engine & Curated Content (+ Atlas Vector Search later) | Pending |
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

## Sprint 3 Entry Checklist (AI Content Generation & Narration)
1. Configure `AI_MODEL_NAME` and `GEMINI_API_KEY` (or chosen provider key) in `backend/.env`.
2. Implement concrete `AIProvider` adapter under `backend/app/services/ai/`.
3. Build chunked bedtime content generation pipeline (`services/generation/`), safety/quality checks, and `generation_jobs` / `generated_content` MongoDB persistence.
4. Add `/api/v1/content/generate`, `GET /api/v1/content/{content_id}`, and Android TextToSpeech initial narration preview.
