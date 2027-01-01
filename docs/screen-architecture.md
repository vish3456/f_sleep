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

## Implementation Status (22 Screens)
- **Implemented (Sprints 2–6 + Phases 3–6 + Pro Upgrade + DSA Suite + Cognitive Logic Core):** Splash, Welcome & Onboarding, Authentication, Interest Selection, Narration Preferences, Timer Configuration, Home Dashboard (time-aware greeting, mood pills, quick-dial timer, **Weighted Prefix Trie + Levenshtein** prompt bar + **O(1) LRU** recents, Exhausted Mode toggle, and studio grid), Session Player (timer ring, 4-stage pacing dots, waveform, **Story video**, **Dream Journey DAG** branching, progressive **Adaptive Speech Rate Deceleration**, **Soundscapes** sheet, OLED **Night dim**, Media3 `PlaybackService` + TTS fallback, gradual 60s fade), Voice Interaction Interface (Trie fuzzy command suggestions), Session Completion, Listening History & **Evening Rhythm Insights**, Share-to-SleepFlow Intake, Saved Content Library, AI Interest Profile, Connected Applications, Exhausted Mode / Auto-YouTube Picker, **Soundscape Studio** (**18th**), **Breathing Studio** (**19th**), **Mind Constellation** (**20th**, Fruchterman-Reingold + PPR + DSU + Dijkstra), **Sleep-Arc DP Studio** (**21st**, 0/1 Knapsack DP), **Cognitive Sleep Architect** (**22nd**, Forward-Chaining Logic Solver `R1`–`R8` + Contradiction Resolver + Beta-Bernoulli Thompson-Sampling Bandit posterior chart + 1-tap full-night launch), and Settings.
