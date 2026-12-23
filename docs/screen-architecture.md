# SleepFlow — Screen Architecture

## Design Language: Midnight Minimal
- Deep navy/near-black backgrounds (`#080B18`, `#0D1226`).
- Low-glare surfaces (`#11172B`, `#1A2140`) with subtle borders (`#283052`).
- Restrained violet primary accent (`#8B7CFF`) and soft lavender highlight (`#C4BCFF`).
- Subtle static star dots and soft vertical gradients — never behind dense text.
- Rounded cards and controls, calm transitions, accessible contrast.
- Avoid bright neon palettes, excessive animations, social-media feeds, endless scrolling, or aggressive notifications.

## Primary Screens (12 Screens — Master Spec §8)
```text
1. Splash
2. Welcome & Onboarding
3. Authentication
4. Interest Selection
5. Narration Preferences
6. Timer Configuration
7. Home Dashboard   ("Start my night" — implemented as Sprint 1 MVVM shell)
8. Session Player
9. Voice Interaction Interface
10. Session Completion
11. Listening History
12. Settings
```

## Navigation Flow
```text
Splash
  └── Welcome & Onboarding
        └── Authentication
              └── Interest Selection
                    └── Narration Preferences
                          └── Timer Configuration
                                └── Home Dashboard
                                      ├── "Start my night" → Session Player
                                      │     ├── Voice Interaction Interface (tap-to-talk overlay)
                                      │     └── Session Completion (optional lightweight feedback)
                                      ├── Listening History
                                      └── Settings (interests, narration, timer, privacy/delete data, account)
```

## Implementation Status (12 Screens)
- **Implemented (Sprints 2–3):** Splash, Welcome & Onboarding, Authentication (Sign Up / Sign In), Interest Selection (11 categories, onboarding + edit modes), Narration Preferences, Timer Configuration, Home Dashboard ("Start my night"), Session Player (TTS narration, chunk controls, timer countdown, `+15 min`, adaptive pacing indicator, transcript toggle, "Another story"), and Session Completion ("Good night" quiet completion view), plus Settings (narration, timer, interests, privacy note, sign out, delete account).
- **Planned (Sprints 4–6):** Voice Interaction Interface (tap-to-talk overlay) and Listening History (plus Media3 background playback upgrade).
