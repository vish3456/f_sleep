# Android Module Implementation Plan

## Module Strategy
Use a single `:app` module with clean package boundaries while the codebase is young. Split into Gradle sub-modules only when build speed or ownership boundaries justify it.

## Package Structure (`com.sleepflow`)
```text
com.sleepflow/
├── core/
│   ├── network/        # NetworkConfig (Sprint 1), Retrofit/OkHttp + JWT interceptor (Sprint 2+)
│   ├── database/       # Room database (Sprint 2+)
│   ├── permissions/    # PermissionPolicy (Sprint 1), mic rationale helpers (Sprint 5)
│   ├── common/         # AppResult, DispatcherProvider (Sprint 1)
│   └── design/         # Midnight Minimal theme tokens & reusable components (Sprint 1)
│       ├── theme/      # Color.kt, Type.kt, Shape.kt, Spacing.kt, Theme.kt
│       └── components/ # MidnightComponents.kt
├── data/
│   ├── local/          # Room DAOs & secure JWT token storage (Sprint 2+)
│   ├── remote/         # FastAPI DTOs & Retrofit services (Sprint 2+)
│   └── repository/
├── domain/
│   ├── model/          # SleepDomainModels.kt (Sprint 1)
│   ├── repository/
│   └── usecase/
├── features/
│   ├── onboarding/
│   ├── authentication/
│   ├── home/           # HomeUiState, HomeViewModel, HomeScreen (Sprint 1 MVVM shell)
│   ├── interests/
│   ├── voice/
│   ├── content/
│   ├── playback/
│   ├── sleep/
│   ├── history/
│   └── settings/
├── services/
│   └── PlaybackService.kt   # Media3 MediaSessionService (Sprint 6)
└── MainActivity.kt
```

## Toolchain Baseline
- Gradle wrapper: `8.13`
- AGP: `8.13.2`
- Kotlin & Compose compiler plugin: `2.2.0`
- `compileSdk`: `36`, `targetSdk`: `35`, `minSdk`: `26`, JVM target: `17`
- Compose BOM: `2024.12.01`

## Implemented Dependencies (Sprints 1–2)
- Sprint 1: Jetpack Compose + Material 3, Activity Compose, Lifecycle ViewModel Compose, JUnit, `kotlinx-coroutines-test`.
- Sprint 2: Navigation Compose (`2.8.5`), DataStore Preferences (`1.1.2`), Retrofit (`2.11.0`) + OkHttp (`4.12.0`) + `AuthInterceptor` (Bearer JWT + `X-Request-ID`), `kotlinx-serialization-json` (`1.8.0`).

## Planned Dependencies (Sprints 3–6)
- Sprint 2+ optional: Room offline cache when session history/catalogue caching is introduced.
- Sprint 5: `SpeechRecognizer` wrapper with runtime `RECORD_AUDIO` permission request on user tap only.
- Sprint 6: AndroidX Media3 ExoPlayer + MediaSession + `MediaSessionService`.

## Implementation Guardrails
- No business logic inside `@Composable` functions.
- Never embed database URIs, JWT secrets, or storage keys in the Android app.
- Request `RECORD_AUDIO` only when the user initiates voice input (never declared prematurely in Sprint 1).
- No always-on listening or wake-word service in v1.
- Never equate screen inactivity with sleep or claim the app can power off the device.
