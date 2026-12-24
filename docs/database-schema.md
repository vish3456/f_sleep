# SleepFlow — Database Schema (MongoDB Atlas)

SleepFlow uses **MongoDB Atlas** accessed through the official **PyMongo `AsyncMongoClient`**. All documents use **UUID string `_id` keys**, **UTC `date` (`ISODate`) timestamps**, strict **`$jsonSchema` collection validators**, explicit **unique/compound/partial indexes**, and **application-layer user isolation** via `UserScopedRepository`.

## Bootstrap Assets
- Schema & index definitions: [schema.py](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/backend/app/database/schema.py)
- Idempotent bootstrap CLI: [init_schema.py](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/database/mongodb/init_schema.py)
- Atlas Vector Search definition: [atlas_vector_index.json](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/database/mongodb/atlas_vector_index.json)

## Domain Collections (22 Total)

### Identity (User-Owned)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `users` | `_id` | `_id` (UUID), `email`, `password_hash` (Argon2id), `display_name`, `onboarding_completed_at`, `account_status` (`active`/`suspended`/`pending_deletion`), `created_at`, `updated_at` | Unique `email` |
| `user_settings` | `user_id` | `_id`, `user_id`, `language_code`, `default_session_minutes` (5–240), `narration_style`, `narration_speed` (0.75–1.50), `created_at`, `updated_at` | Unique `user_id` |

### Personalization (User-Owned)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `user_interests` | `user_id` | `_id`, `user_id`, `interest_key`, `preference_score` (0–1), `created_at` | Unique `(user_id, interest_key)` |
| `user_preferences` | `user_id` | `_id`, `user_id`, `preferred_content_mode`, `preferred_intensity`, `enable_inactivity_helper`, `inactivity_minutes` (5–180), `excluded_categories`, `preferences_json`, `created_at`, `updated_at` | Unique `user_id` |
| `user_feedback` | `user_id` | `_id`, `user_id`, `content_id`, `session_id`, `feedback_type` (`like`/`dislike`/`skip`/`rating`), `rating` (1–5), `note`, `created_at` | `(user_id, created_at DESC)` |
| `user_content_signals` | `user_id` | `_id`, `user_id`, `provider`, `content_id`, `topic`, `category`, `signal_type`, `signal_strength` (-1..1), `consent_context`, `observed_at`, `created_at` | `(user_id, observed_at DESC)` |
| `user_interest_profiles` | `user_id` | `_id`, `user_id`, `topic`, `category`, `score` (0..1), `confidence` (0..1), `source`, `horizon` (`long_term`/`emerging`/`session_specific`), `is_avoided`, `signal_count`, `created_at`, `updated_at` | Unique `(user_id, topic)`, `(user_id, score DESC)` |

### Content (Shared Catalogue — Admin/Backend Writes Only)
| Collection | Key Fields & Constraints | Indexes |
|---|---|---|
| `content_sources` | `_id`, `name`, `source_type` (`ai_generated`/`external_curated`/`public_domain`), `base_url`, `license_type`, `attribution_template`, `is_verified_reusable`, `is_active`, `metadata`, `created_at`, `updated_at` | Unique `name` |
| `content_items` | `_id`, `title`, `description`, `category` (11 enums), `content_type`, `source_type`, `source_id`, `content_text`, `audio_url`, `duration_seconds`, `language_code`, `narration_style`, `intensity_level`, `session_stage_fit`, `source_name`, `source_url`, `attribution`, `generation_model`, `generation_version`, `safety_metadata`, `generation_metadata`, `is_published`, `created_at`, `updated_at` | `(category, language_code, is_published)`, `source_id`, `intensity_level` |
| `content_embeddings` | `_id`, `content_id`, `model_name`, `embedding` (array of exactly `768` numbers), `created_at` | Unique `(content_id, model_name)` + Atlas Vector Search (`content_embeddings_vector_idx`, cosine, 768 dims) |

### Saved & Shared Library (User-Owned — Phase 3)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `saved_content` | `user_id` | `_id`, `user_id`, `provider`, `provider_content_id`, `external_url`, `normalized_url`, `title`, `description`, `creator`, `thumbnail_url`, `content_type`, `category`, `topics`, `language_code`, `duration_seconds`, `bedtime_suitability` (`high`/`medium`/`low`), `suitability_note`, `playback_capability` (`native_audio`/`external_handoff`/`read_aloud`), `influence_recommendations` (default `false`), `user_confirmed_topics`, `raw_shared_text`, `provider_metadata`, `created_at`, `updated_at` | `(user_id, created_at DESC)`, Partial unique `(user_id, normalized_url)` where `normalized_url` is string |

### Sessions (User-Owned)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `sleep_sessions` | `user_id` | `_id`, `user_id`, `status` (`active`/`completed`/`stopped`/`interrupted`), `current_stage` (`beginning`/`middle`/`wind_down`/`final`), `started_at`, `ended_at`, `configured_duration_minutes` (5–240), `content_mode`, `idempotency_key`, `created_at`, `updated_at` | `(user_id, started_at DESC)`, Partial unique `(user_id, idempotency_key)` where `idempotency_key` is string |
| `session_queue` | `user_id` | `_id`, `user_id`, `session_id`, `content_id`, `sequence_number` (>=1), `status` (`queued`/`playing`/`played`/`skipped`/`failed`), `started_at`, `completed_at`, `created_at` | Unique `(session_id, sequence_number)`, `(user_id, session_id)` |
| `session_events` | `user_id` | `_id`, `user_id`, `session_id`, `event_type`, `event_data`, `created_at` | `(session_id, created_at DESC)`, `(user_id, created_at DESC)` |

### Voice (User-Owned — Privacy Enforced)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `voice_commands` | `user_id` | `_id`, `user_id`, `session_id`, `transcript`, `detected_intent`, `intent_parameters`, `routing_mode` (`rule_based`/`llm`/`fallback`), `confidence` (0–1), `execution_status`, `created_at` | `(user_id, created_at DESC)`, `(session_id, created_at DESC)` |

> **Strict privacy enforcement**: `voice_commands` uses `additionalProperties: false` in its `$jsonSchema` validator and has **no** raw audio/recording fields. MongoDB rejects inserts containing unexpected audio fields.

### Generation (User-Owned)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `generation_jobs` | `user_id` | `_id`, `user_id`, `session_id`, `status`, `provider`, `model_name`, `model_version`, `prompt_version`, `request_params`, `input_tokens`, `output_tokens`, `estimated_cost_usd`, `latency_ms`, `error_message`, `created_at`, `updated_at`, `completed_at` | `(user_id, created_at DESC)`, `(status, created_at DESC)` |
| `generated_content` | `user_id` | `_id`, `user_id`, `generation_job_id`, `content_item_id`, `chunk_index` (>=0), `chunk_text`, `audio_storage_key`, `model_name`, `model_version`, `safety_status`, `safety_report`, `created_at` | Unique `(generation_job_id, chunk_index)`, `(user_id, content_item_id)` |

### Universal Provider Integrations (Phase 5)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `connected_accounts` | `user_id` (user-owned) | `_id`, `user_id`, `provider`, `provider_user_id`, `display_label`, `encrypted_access_token` (Fernet), `encrypted_refresh_token` (Fernet), `expires_at`, `scopes`, `connection_status` (`connected`/`pending`/`expired`/`revoked`/`error`), `provider_config`, `created_at`, `updated_at` | Unique `(user_id, provider)`, `(user_id, updated_at DESC)` |
| `provider_capabilities` | Shared catalogue | `_id`, `provider`, `display_name`, `category`, `auth_type` (`none`/`oauth2`/`rss_url`), `capabilities`, `limitations`, `is_active`, `created_at`, `updated_at` | Unique `provider` |

### Universal Automation / Exhausted Mode (Phase 6)
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `automation_preferences` | `user_id` (user-owned) | `_id`, `user_id`, `exhausted_mode_enabled`, `automation_mode` (`assisted`/`automatic`/`smart_hybrid`), `preferred_provider` (`youtube`/`sleepflow`/`hybrid`), `auto_handoff_youtube`, `max_video_duration_minutes` (5–240), `allow_native_fallback`, `created_at`, `updated_at` | Unique `user_id` |
| `automation_events` | `user_id` (user-owned) | `_id`, `user_id`, `session_id`, `automation_mode`, `trigger`, `search_query`, `selected_provider`, `selected_content_id`, `selected_title`, `handoff_url`, `status` (`planned`/`executed`/`handed_off`/`fallback_native`/`stopped`/`failed`), `reason`, `metadata`, `created_at` | `(user_id, created_at DESC)` |

### Story Video Generation
| Collection | Owner Field | Key Fields & Constraints | Indexes |
|---|---|---|---|
| `story_videos` | `user_id` (user-owned) | `_id`, `user_id`, `content_id`, `title`, `language_code`, `provider` (`ambient_cinema`/`veo`), `model_name`, `render_mode` (`ambient_cinema`/`veo_clip`), `status` (`ready`/`rendering`/`failed`), `aspect_ratio` (`16:9`/`9:16`), `total_duration_seconds`, `video_url`, `external_operation_name`, `scenes` (chapter-synced atmosphere, palette, motion, caption, visual prompt), `disclosure`, `error_message`, `created_at`, `updated_at` | Unique `(user_id, content_id)`, `(user_id, created_at DESC)` |

## User Data Isolation (Replacing Database RLS)
All 18 user-owned collections must be queried and written through [UserScopedRepository](file:///c:/Users/rajpu/OneDrive/Desktop/s_flow/sleepflow-starter-kit/backend/app/repositories/base.py). It copies caller filters and **unconditionally overwrites** the owner field (`user_id`, or `_id` for `users`) with the verified JWT `AuthenticatedUser.user_id`.

## Verification Status
Validators, indexes, isolation guard, and `atlas_vector_index.json` are verified locally by `backend/tests/test_mongodb_schema.py`. Run `database/mongodb/init_schema.py` against your MongoDB Atlas cluster once `MONGODB_URI` is configured in `backend/.env`.
