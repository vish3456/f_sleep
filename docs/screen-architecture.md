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

## Implementation Status (17 Screens)
- **Implemented (Sprints 2–6 + Phases 3–6):** Splash, Welcome & Onboarding, Authentication (Sign Up / Sign In), Interest Selection (11 categories, onboarding + edit modes), Narration Preferences (English + Hindi, Deep Sleep/Calm voice presets), Timer Configuration, Home Dashboard ("Start my night" + **Exhausted Mode · Auto-pick YouTube** toggle), Session Player (Media3 `PlaybackService` + TTS fallback, gradual 60s fade, personalized queue, Like/Not for me/Save, quick voice/language switch, transcript toggle), Voice Interaction Interface (tap-to-talk `ModalBottomSheet` + quick touch commands + typed alternative), Session Completion ("Good night" summary view), Listening History (`HistoryScreen`), Share-to-SleepFlow Intake (`ShareIntakeScreen` via `ACTION_SEND` `text/plain` with topic confirmation & explicit consent toggle), Saved Content Library (`SavedLibraryScreen`), AI Interest Profile (`InterestIntelligenceScreen` reachable from Settings to inspect confidence/provenance, avoid/allow topics, and reset inferred interests), Connected Applications (`ConnectedAppsScreen` reachable from Settings with honest capability chips, provider limitations, zero-OAuth RSS/Podcast feed connector + episode discovery, OAuth launch when configured, and disconnect), Exhausted Mode / Auto-YouTube Picker (`ExhaustedModeScreen`, **17th screen**, with ON/OFF switch, `Smart Hybrid`/`Automatic`/`Assisted` mode chips, `#1 Pick` card with match %, reason, YouTube deep-link handoff, "Pick another", and 1-tap SleepFlow native audio fallback), and Settings (language, narration, timer, interests, privacy note, sign out, delete account).
