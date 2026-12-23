# SleepFlow — Production Deployment Runbook (Phase 8)

This runbook covers deploying the **SleepFlow FastAPI + MongoDB Atlas backend** and building the **Android release APK/AAB**.

## 1. MongoDB Atlas Bootstrap
1. Provision a MongoDB Atlas cluster (M0+ for staging, M10+ recommended for production) with TLS enabled and IP allowlist restricted to your backend egress IPs.
2. Create a least-privilege database user (`readWrite` on `sleepflow`).
3. Apply `$jsonSchema` validators and indexes across all **21 collections** (17 user-owned + 4 shared):
   ```powershell
   .\backend\.venv\Scripts\python.exe .\database\mongodb\init_schema.py
   ```
4. Seed the verified public-domain English & Hindi curated catalogue:
   ```powershell
   .\backend\.venv\Scripts\python.exe .\database\mongodb\seed_curated.py
   ```
5. In **Atlas → Search & Vector Search**, create the 768-dim cosine vector index from [atlas_vector_index.json](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/database/mongodb/atlas_vector_index.json).

## 2. Backend Environment Variables Matrix
| Variable | Required | Notes |
|---|---|---|
| `APP_ENV` | Yes | `production` |
| `CORS_ORIGINS` | Yes | Exact allowed HTTPS origins (comma-separated), e.g. `https://f-sleep.onrender.com`. |
| `MONGODB_URI` | Yes | Atlas SRV URI — backend-only, never expose to Android. |
| `MONGODB_DB_NAME` | Yes | `sleepflow` |
| `JWT_SECRET_KEY` | Yes | Random secret ≥ 32 chars (rotate via secret manager). |
| `TOKEN_ENCRYPTION_KEY` | Recommended | Valid Fernet key (or ≥ 32 chars) for encrypting provider OAuth tokens in `connected_accounts`. |
| `OAUTH_REDIRECT_BASE_URL` | Optional | Public HTTPS base URL for OAuth callbacks (`https://f-sleep.onrender.com`). |
| `GEMINI_API_KEY` | Optional | Enables live Gemini story & voice-intent generation (falls back locally when `AI_ALLOW_LOCAL_FALLBACK=true`). |
| `YOUTUBE_API_KEY` | Optional | Enables live YouTube Data API v3 search in Exhausted Mode. |
| `YOUTUBE_CLIENT_ID` / `YOUTUBE_CLIENT_SECRET` | Optional | Enables official YouTube OAuth2 sign-in. |
| `SPOTIFY_CLIENT_ID` / `SPOTIFY_CLIENT_SECRET` | Optional | Enables official Spotify OAuth2 sign-in. |
| `RATE_LIMIT_ENABLED` | Yes | `true` in production. |
| `RATE_LIMIT_PER_MINUTE` | Yes | Default `120` (general `/api/v1/*`). |
| `RATE_LIMIT_AUTH_PER_MINUTE` | Yes | Default `20` (`/api/v1/auth/*`). |
| `RATE_LIMIT_AI_PER_MINUTE` | Yes | Default `30` (content generate, automation execute, voice commands). |

> **Scaling note:** The built-in `SlidingWindowRateLimiter` is per-process. For multi-worker or multi-replica deployments, place Redis or an API gateway rate limiter in front of the workers.

## 3. Running the Backend in Production
Always terminate TLS at a reverse proxy (Caddy, Nginx, Cloudflare, or cloud load balancer) and run behind explicit worker counts:
```bash
gunicorn app.main:app \
  --worker-class uvicorn.workers.UvicornWorker \
  --workers 2 \
  --bind 0.0.0.0:8000 \
  --timeout 60
```
Verify probes after startup (live deployment: `https://f-sleep.onrender.com`):
- `GET https://f-sleep.onrender.com/health` → `200 OK` (`{"status":"ok", ...}`)
- `GET https://f-sleep.onrender.com/health/ready` → `200 OK` (`mongodb_configured: true`, `auth_configured: true`, zero secrets leaked)
- OpenAPI docs: `https://f-sleep.onrender.com/docs`

## 4. Android Release Build & Signing
1. Production & default debug API base URL in [build.gradle.kts](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/android/app/build.gradle.kts) points to `https://f-sleep.onrender.com/api/v1/` (override locally via `-PapiBaseUrl=...` or `android/local.properties`).
2. Configure a release keystore outside source control and pass signing properties via environment variables or CI secrets.
3. Build and verify:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleRelease
   ```
   ProGuard/R8 keep rules for `kotlinx.serialization`, Retrofit/OkHttp, and Media3 live in [proguard-rules.pro](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/android/app/proguard-rules.pro).

## 5. Security & Privacy Verification Checklist
- [ ] `backend/.env` and `android/local.properties` excluded from git and CI logs.
- [ ] Responses include `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, and `Cache-Control: no-store` on `/api/v1/*`.
- [ ] `DELETE /api/v1/profile` wipes all **17 user-owned MongoDB collections** and Android clears `TokenStore` + `OfflineCacheStore`.
- [ ] `voice_commands` enforces `additionalProperties: false` (zero raw audio stored).
- [ ] Shared links never silently alter interests (`influence_recommendations` defaults `false`).
- [ ] Provider OAuth tokens are Fernet-encrypted at rest and never returned in API responses.

## 6. Known External Provider Limitations
- **YouTube:** Terms of Service prohibit background audio extraction and third-party audio playback; SleepFlow opens YouTube videos via external app handoff / deep link only. Watch history is not exposed by YouTube Data API v3.
- **Spotify:** Playback control via Spotify Web API requires Spotify Premium and an active Spotify Connect device; SleepFlow defaults to external app handoff and never bypasses DRM.
- **RSS & Podcasts:** Supports public, unauthenticated RSS 2.0 / Atom feeds up to 2 MB (SSRF and XXE guarded).
- **Sleep Detection:** Inactivity is never treated as clinical proof of sleep; playback stops via the user's configured hard sleep timer and gradual volume fade.
