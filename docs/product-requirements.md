# SleepFlow — Product Requirements (v1)

## Product Vision
SleepFlow is an AI-powered Android bedtime companion designed to eliminate unnecessary scrolling, searching, and decision-making before sleeping.

**Core philosophy:** Zero unnecessary scrolling. Zero unnecessary searching. Zero unnecessary decisions.

## Target Experience
1. User opens SleepFlow and taps **Start my night**.
2. SleepFlow prepares a personalized queue from interests, history, narration preferences, and session duration.
3. Content adapts across four pacing stages (Beginning → Middle → Wind-down → Final) — personalization strategies, not medically validated sleep stages.
4. User can interact naturally via user-initiated voice commands (with touch fallbacks).
5. A user-configured hard timer gradually fades audio where supported and stops playback cleanly.
6. User can optionally give lightweight feedback (like, dislike, skip, rating).

## Functional Requirements
### Onboarding, Authentication & Personalization
- Email + password authentication via FastAPI JWT Auth (Argon2id hashed in MongoDB Atlas `users`).
- Name / display name.
- Preferred language (`en` in v1; multilingual support including Hindi planned for future versions).
- Preferred narration style (`calm`, `warm`, `storyteller`, `documentary`, `whispered`) and speaking speed (`0.75`–`1.50`).
- Default session duration (`15`, `30`, `45`, `60`, `90`, `120` min, or custom `5`–`240` min).
- Evolving interest profile across 11 core categories:
  1. Science and technology (`science_and_technology`)
  2. History (`history`)
  3. Mystery (`mystery`)
  4. Space and astronomy (`space_and_astronomy`)
  5. Psychology (`psychology`)
  6. Philosophy (`philosophy`)
  7. Mythology (`mythology`)
  8. Fiction and storytelling (`fiction_and_storytelling`)
  9. General knowledge (`general_knowledge`)
  10. Nature and wildlife (`nature_and_wildlife`)
  11. Educational podcasts (`educational_podcasts`)

### AI Content Intelligence Engine
- **AI-generated original content:** bedtime stories, mystery stories, historical narratives, science explanations, facts, educational narratives, calm philosophical discussions.
- **Curated external content:** legally reusable/licensed podcasts, educational audio, documentaries/summaries, public-domain stories, and permitted article conversions with source attribution and URLs.
- **Selection:** deterministic metadata filtering + weighted scoring first; MongoDB Atlas Vector Search (768-dim cosine) once catalogue size and feedback justify semantic retrieval.
- Chunked generation where practical to minimize time-to-first-audio; cache reusable content. Generated audio assets are managed through the pluggable `StorageProvider` (local disk in dev, S3 / Cloudflare R2 in prod).

### Voice Interaction
- User-initiated tap-to-talk using Android `SpeechRecognizer` (no continuous background listening or wake-word in v1).
- Hybrid routing: rule-based for predictable commands + LLM interpretation for natural language.
- Example commands: "Start my night", "Tell me a mystery story", "Tell me something about space", "Make it shorter", "Make it calmer", "Play the next story", "Repeat that", "Stop everything".
- Touch-based fallback always available.

### Playback & Sleep Session Management
- Android Media3 ExoPlayer + `MediaSessionService` for background playback, lock-screen/notification controls, speed adjustment, gradual fade, recovery, and interruption handling.
- Configurable hard sleep timer is the primary stopping mechanism.
- Optional inactivity helper is heuristic only; phone inactivity must never be treated as proof of sleep.
- App cannot power off or forcibly lock the device.

### History & Feedback
- Track previous sessions, played items, durations, skips, likes/dislikes, and ratings.
- Avoid streaks, social feeds, or manipulative engagement notifications.

## Non-Functional Requirements
- Privacy-first data collection (no raw voice recordings stored by default).
- User data deletion path and transparent explanations.
- Backend timeouts, bounded retries, request validation, structured error envelope, and strict application-layer user isolation (`UserScopedRepository`).
- Accessible Midnight Minimal contrast, scalable typography, and generous touch targets.

## Out of Scope for v1
- Clinical sleep tracking or biometric sleep detection.
- Always-on wake-word listening.
- Wearable integration.
- Social feeds and streaks.
- Automatic device shutdown or forced locking.
- Complex deep-learning recommendation models.
