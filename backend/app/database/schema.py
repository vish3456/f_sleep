"""MongoDB Atlas collection schema validators ($jsonSchema) and indexes.

Replaces SQL DDL migrations with idempotent collection creation, JSON Schema
validation rules, compound/unique/partial indexes, and strict privacy guards
(e.g., voice_commands forbids raw audio fields via additionalProperties: false).
"""

from typing import Any

from pymongo import ASCENDING, DESCENDING, IndexModel

REQUIRED_COLLECTIONS: list[str] = [
    # Identity
    "users",
    "user_settings",
    # Personalization & Intelligence
    "user_interests",
    "user_preferences",
    "user_feedback",
    "user_content_signals",
    "user_interest_profiles",
    # Content
    "content_sources",
    "content_items",
    "content_embeddings",
    "saved_content",
    # Sessions
    "sleep_sessions",
    "session_queue",
    "session_events",
    # Voice
    "voice_commands",
    # Generation
    "generation_jobs",
    "generated_content",
    # Integrations (Phase 5)
    "connected_accounts",
    "provider_capabilities",
    # Automation (Phase 6)
    "automation_preferences",
    "automation_events",
    # Story Video Generation
    "story_videos",
]

USER_OWNED_COLLECTIONS: frozenset[str] = frozenset(
    {
        "users",
        "user_settings",
        "user_interests",
        "user_preferences",
        "user_feedback",
        "user_content_signals",
        "user_interest_profiles",
        "sleep_sessions",
        "session_queue",
        "session_events",
        "voice_commands",
        "generation_jobs",
        "generated_content",
        "saved_content",
        "connected_accounts",
        "automation_preferences",
        "automation_events",
        "story_videos",
    }
)

SHARED_CATALOG_COLLECTIONS: frozenset[str] = frozenset(
    {
        "content_sources",
        "content_items",
        "content_embeddings",
        "provider_capabilities",
    }
)

CONTENT_CATEGORIES: list[str] = [
    "science_and_technology",
    "history",
    "mystery",
    "space_and_astronomy",
    "psychology",
    "philosophy",
    "mythology",
    "fiction_and_storytelling",
    "general_knowledge",
    "nature_and_wildlife",
    "educational_podcasts",
]

NARRATION_STYLES: list[str] = ["calm", "warm", "storyteller", "documentary", "whispered"]
SESSION_STAGES: list[str] = ["beginning", "middle", "wind_down", "final"]
EMBEDDING_DIMENSIONS = 768

_UUID_SCHEMA: dict[str, Any] = {"bsonType": "string", "minLength": 36, "maxLength": 36}
_NULLABLE_UUID: dict[str, Any] = {"bsonType": ["string", "null"]}
_NULLABLE_STR: dict[str, Any] = {"bsonType": ["string", "null"]}
_DATE_SCHEMA: dict[str, Any] = {"bsonType": "date"}
_NULLABLE_DATE: dict[str, Any] = {"bsonType": ["date", "null"]}


def _validator(
    required: list[str],
    properties: dict[str, Any],
    *,
    additional_properties: bool = True,
) -> dict[str, Any]:
    return {
        "$jsonSchema": {
            "bsonType": "object",
            "required": required,
            "additionalProperties": additional_properties,
            "properties": properties,
        }
    }


COLLECTION_VALIDATORS: dict[str, dict[str, Any]] = {
    "users": _validator(
        ["_id", "email", "password_hash", "account_status", "created_at", "updated_at"],
        {
            "_id": _UUID_SCHEMA,
            "email": {"bsonType": "string", "minLength": 3, "maxLength": 320},
            "password_hash": {"bsonType": "string", "minLength": 10},
            "display_name": _NULLABLE_STR,
            "onboarding_completed_at": _NULLABLE_DATE,
            "account_status": {"enum": ["active", "suspended", "pending_deletion"]},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "user_settings": _validator(
        [
            "_id",
            "user_id",
            "language_code",
            "default_session_minutes",
            "narration_style",
            "narration_speed",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "language_code": {"bsonType": "string", "minLength": 2, "maxLength": 10},
            "default_session_minutes": {"bsonType": "int", "minimum": 5, "maximum": 240},
            "narration_style": {"enum": NARRATION_STYLES},
            "narration_speed": {"bsonType": ["double", "int"], "minimum": 0.75, "maximum": 1.5},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "user_interests": _validator(
        ["_id", "user_id", "interest_key", "preference_score", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "interest_key": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "preference_score": {"bsonType": ["double", "int"], "minimum": 0.0, "maximum": 1.0},
            "created_at": _DATE_SCHEMA,
        },
    ),
    "user_preferences": _validator(
        [
            "_id",
            "user_id",
            "preferred_content_mode",
            "preferred_intensity",
            "enable_inactivity_helper",
            "inactivity_minutes",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "preferred_content_mode": {"enum": ["ai_generated", "curated", "hybrid"]},
            "preferred_intensity": {"enum": ["very_low", "low", "moderate"]},
            "enable_inactivity_helper": {"bsonType": "bool"},
            "inactivity_minutes": {"bsonType": "int", "minimum": 5, "maximum": 180},
            "excluded_categories": {"bsonType": "array", "items": {"bsonType": "string"}},
            "preferences_json": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "user_feedback": _validator(
        ["_id", "user_id", "feedback_type", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "content_id": _NULLABLE_UUID,
            "session_id": _NULLABLE_UUID,
            "feedback_type": {"enum": ["like", "dislike", "skip", "rating"]},
            "rating": {"bsonType": ["int", "null"], "minimum": 1, "maximum": 5},
            "note": _NULLABLE_STR,
            "created_at": _DATE_SCHEMA,
        },
    ),
    "user_content_signals": _validator(
        [
            "_id",
            "user_id",
            "provider",
            "signal_type",
            "signal_strength",
            "consent_context",
            "observed_at",
            "created_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "provider": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "content_id": _NULLABLE_UUID,
            "topic": _NULLABLE_STR,
            "category": _NULLABLE_STR,
            "signal_type": {
                "enum": [
                    "explicit_like", "explicit_dislike", "explicit_interest",
                    "saved_content", "shared_content", "session_completed",
                    "session_skipped", "search_query", "manual_override",
                ]
            },
            "signal_strength": {"bsonType": ["double", "int"], "minimum": -1.0, "maximum": 1.0},
            "consent_context": {"bsonType": "string", "minLength": 1, "maxLength": 120},
            "observed_at": _DATE_SCHEMA,
            "created_at": _DATE_SCHEMA,
        },
    ),
    "user_interest_profiles": _validator(
        [
            "_id",
            "user_id",
            "topic",
            "score",
            "confidence",
            "source",
            "horizon",
            "is_avoided",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "topic": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "category": _NULLABLE_STR,
            "score": {"bsonType": ["double", "int"], "minimum": 0.0, "maximum": 1.0},
            "confidence": {"bsonType": ["double", "int"], "minimum": 0.0, "maximum": 1.0},
            "source": {
                "enum": [
                    "onboarding", "explicit_feedback", "shared_opt_in",
                    "session_history", "manual_edit", "inferred",
                ]
            },
            "horizon": {"enum": ["long_term", "emerging", "session_specific"]},
            "is_avoided": {"bsonType": "bool"},
            "signal_count": {"bsonType": "int", "minimum": 0},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "content_sources": _validator(
        ["_id", "name", "source_type", "license_type", "is_verified_reusable", "is_active", "created_at", "updated_at"],
        {
            "_id": _UUID_SCHEMA,
            "name": {"bsonType": "string", "minLength": 1},
            "source_type": {"enum": ["ai_generated", "external_curated", "public_domain"]},
            "base_url": _NULLABLE_STR,
            "license_type": {"bsonType": "string", "minLength": 1},
            "attribution_template": _NULLABLE_STR,
            "is_verified_reusable": {"bsonType": "bool"},
            "is_active": {"bsonType": "bool"},
            "metadata": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "content_items": _validator(
        [
            "_id",
            "title",
            "category",
            "content_type",
            "source_type",
            "language_code",
            "intensity_level",
            "is_published",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "title": {"bsonType": "string", "minLength": 1},
            "description": _NULLABLE_STR,
            "category": {"enum": CONTENT_CATEGORIES},
            "content_type": {"enum": ["story", "fact", "podcast", "meditation", "article"]},
            "source_type": {"enum": ["ai_generated", "external_curated"]},
            "source_id": _NULLABLE_UUID,
            "content_text": _NULLABLE_STR,
            "audio_url": _NULLABLE_STR,
            "duration_seconds": {"bsonType": ["int", "null"], "minimum": 1},
            "language_code": {"bsonType": "string", "minLength": 2, "maxLength": 10},
            "narration_style": {"bsonType": ["string", "null"]},
            "intensity_level": {"enum": ["very_low", "low", "moderate"]},
            "session_stage_fit": {"bsonType": "array", "items": {"enum": SESSION_STAGES}},
            "source_name": _NULLABLE_STR,
            "source_url": _NULLABLE_STR,
            "attribution": _NULLABLE_STR,
            "generation_model": _NULLABLE_STR,
            "generation_version": _NULLABLE_STR,
            "safety_metadata": {"bsonType": "object"},
            "generation_metadata": {"bsonType": "object"},
            "is_published": {"bsonType": "bool"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "content_embeddings": _validator(
        ["_id", "content_id", "model_name", "embedding", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "content_id": _UUID_SCHEMA,
            "model_name": {"bsonType": "string", "minLength": 1},
            "embedding": {
                "bsonType": "array",
                "minItems": EMBEDDING_DIMENSIONS,
                "maxItems": EMBEDDING_DIMENSIONS,
                "items": {"bsonType": ["double", "int"]},
            },
            "created_at": _DATE_SCHEMA,
        },
    ),
    "sleep_sessions": _validator(
        [
            "_id",
            "user_id",
            "status",
            "current_stage",
            "started_at",
            "configured_duration_minutes",
            "content_mode",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "status": {"enum": ["active", "completed", "stopped", "interrupted"]},
            "current_stage": {"enum": SESSION_STAGES},
            "started_at": _DATE_SCHEMA,
            "ended_at": _NULLABLE_DATE,
            "configured_duration_minutes": {"bsonType": "int", "minimum": 5, "maximum": 240},
            "content_mode": {"enum": ["ai_generated", "curated", "hybrid"]},
            "idempotency_key": _NULLABLE_STR,
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "session_queue": _validator(
        ["_id", "user_id", "session_id", "content_id", "sequence_number", "status", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "session_id": _UUID_SCHEMA,
            "content_id": _UUID_SCHEMA,
            "sequence_number": {"bsonType": "int", "minimum": 1},
            "status": {"enum": ["queued", "playing", "played", "skipped", "failed"]},
            "started_at": _NULLABLE_DATE,
            "completed_at": _NULLABLE_DATE,
            "created_at": _DATE_SCHEMA,
        },
    ),
    "session_events": _validator(
        ["_id", "user_id", "session_id", "event_type", "event_data", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "session_id": _UUID_SCHEMA,
            "event_type": {"bsonType": "string", "minLength": 1},
            "event_data": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
        },
    ),
    # Privacy guardrail: additionalProperties=False strictly blocks raw audio fields.
    "voice_commands": _validator(
        ["_id", "user_id", "transcript", "routing_mode", "execution_status", "created_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "session_id": _NULLABLE_UUID,
            "transcript": {"bsonType": "string", "minLength": 1},
            "detected_intent": _NULLABLE_STR,
            "intent_parameters": {"bsonType": "object"},
            "routing_mode": {"enum": ["rule_based", "llm", "fallback"]},
            "confidence": {"bsonType": ["double", "int", "null"], "minimum": 0.0, "maximum": 1.0},
            "execution_status": {"enum": ["received", "executed", "ignored", "failed"]},
            "created_at": _DATE_SCHEMA,
        },
        additional_properties=False,
    ),
    "generation_jobs": _validator(
        ["_id", "user_id", "status", "provider", "model_name", "created_at", "updated_at"],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "session_id": _NULLABLE_UUID,
            "status": {"enum": ["queued", "running", "succeeded", "failed", "cancelled"]},
            "provider": {"bsonType": "string", "minLength": 1},
            "model_name": {"bsonType": "string", "minLength": 1},
            "model_version": _NULLABLE_STR,
            "prompt_version": _NULLABLE_STR,
            "request_params": {"bsonType": "object"},
            "input_tokens": {"bsonType": ["int", "null"], "minimum": 0},
            "output_tokens": {"bsonType": ["int", "null"], "minimum": 0},
            "estimated_cost_usd": {"bsonType": ["double", "int", "null"], "minimum": 0.0},
            "latency_ms": {"bsonType": ["int", "null"], "minimum": 0},
            "error_message": _NULLABLE_STR,
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
            "completed_at": _NULLABLE_DATE,
        },
    ),
    "generated_content": _validator(
        [
            "_id",
            "user_id",
            "generation_job_id",
            "chunk_index",
            "chunk_text",
            "model_name",
            "safety_status",
            "created_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "generation_job_id": _UUID_SCHEMA,
            "content_item_id": _NULLABLE_UUID,
            "chunk_index": {"bsonType": "int", "minimum": 0},
            "chunk_text": {"bsonType": "string"},
            "audio_storage_key": _NULLABLE_STR,
            "model_name": {"bsonType": "string", "minLength": 1},
            "model_version": _NULLABLE_STR,
            "safety_status": {"enum": ["pending", "approved", "flagged", "rejected"]},
            "safety_report": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
        },
    ),
    "saved_content": _validator(
        [
            "_id",
            "user_id",
            "provider",
            "title",
            "content_type",
            "category",
            "topics",
            "language_code",
            "bedtime_suitability",
            "playback_capability",
            "influence_recommendations",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "provider": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "provider_content_id": _NULLABLE_STR,
            "external_url": _NULLABLE_STR,
            "normalized_url": _NULLABLE_STR,
            "title": {"bsonType": "string", "minLength": 1, "maxLength": 240},
            "description": _NULLABLE_STR,
            "creator": _NULLABLE_STR,
            "thumbnail_url": _NULLABLE_STR,
            "content_type": {
                "enum": [
                    "video", "audio", "podcast", "audiobook",
                    "article", "post", "story", "fact", "meditation",
                ]
            },
            "category": {"enum": CONTENT_CATEGORIES},
            "topics": {"bsonType": "array", "items": {"bsonType": "string"}},
            "language_code": {"bsonType": "string", "minLength": 2, "maxLength": 10},
            "duration_seconds": {"bsonType": ["int", "null"], "minimum": 1},
            "bedtime_suitability": {"enum": ["high", "medium", "low"]},
            "suitability_note": _NULLABLE_STR,
            "playback_capability": {"enum": ["native_audio", "external_handoff", "read_aloud"]},
            "influence_recommendations": {"bsonType": "bool"},
            "user_confirmed_topics": {"bsonType": "bool"},
            "raw_shared_text": _NULLABLE_STR,
            "provider_metadata": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "connected_accounts": _validator(
        [
            "_id",
            "user_id",
            "provider",
            "connection_status",
            "scopes",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "provider": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "provider_user_id": _NULLABLE_STR,
            "display_label": _NULLABLE_STR,
            "encrypted_access_token": _NULLABLE_STR,
            "encrypted_refresh_token": _NULLABLE_STR,
            "expires_at": _NULLABLE_DATE,
            "scopes": {"bsonType": "array", "items": {"bsonType": "string"}},
            "connection_status": {
                "enum": ["connected", "pending", "expired", "revoked", "error"]
            },
            "provider_config": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "provider_capabilities": _validator(
        [
            "_id",
            "provider",
            "display_name",
            "category",
            "auth_type",
            "capabilities",
            "limitations",
            "is_active",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "provider": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "display_name": {"bsonType": "string", "minLength": 1, "maxLength": 120},
            "category": {
                "enum": [
                    "native",
                    "podcast",
                    "video",
                    "music",
                    "audiobook",
                    "reading",
                    "social",
                    "news",
                ]
            },
            "auth_type": {"enum": ["none", "oauth2", "rss_url"]},
            "capabilities": {"bsonType": "array", "items": {"bsonType": "string"}},
            "limitations": {"bsonType": "array", "items": {"bsonType": "string"}},
            "is_active": {"bsonType": "bool"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "automation_preferences": _validator(
        [
            "_id",
            "user_id",
            "exhausted_mode_enabled",
            "automation_mode",
            "preferred_provider",
            "auto_handoff_youtube",
            "allow_native_fallback",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "exhausted_mode_enabled": {"bsonType": "bool"},
            "automation_mode": {"enum": ["assisted", "automatic", "smart_hybrid"]},
            "preferred_provider": {"enum": ["youtube", "sleepflow", "hybrid"]},
            "auto_handoff_youtube": {"bsonType": "bool"},
            "max_video_duration_minutes": {"bsonType": "int", "minimum": 5, "maximum": 240},
            "allow_native_fallback": {"bsonType": "bool"},
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
    "automation_events": _validator(
        [
            "_id",
            "user_id",
            "automation_mode",
            "trigger",
            "status",
            "created_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "session_id": _NULLABLE_UUID,
            "automation_mode": {"enum": ["assisted", "automatic", "smart_hybrid"]},
            "trigger": {"bsonType": "string", "minLength": 1, "maxLength": 64},
            "search_query": _NULLABLE_STR,
            "selected_provider": _NULLABLE_STR,
            "selected_content_id": _NULLABLE_STR,
            "selected_title": _NULLABLE_STR,
            "handoff_url": _NULLABLE_STR,
            "status": {
                "enum": [
                    "planned",
                    "executed",
                    "handed_off",
                    "fallback_native",
                    "stopped",
                    "failed",
                ]
            },
            "reason": _NULLABLE_STR,
            "metadata": {"bsonType": "object"},
            "created_at": _DATE_SCHEMA,
        },
    ),
    "story_videos": _validator(
        [
            "_id",
            "user_id",
            "content_id",
            "title",
            "provider",
            "render_mode",
            "status",
            "aspect_ratio",
            "scenes",
            "created_at",
            "updated_at",
        ],
        {
            "_id": _UUID_SCHEMA,
            "user_id": _UUID_SCHEMA,
            "content_id": _UUID_SCHEMA,
            "title": {"bsonType": "string", "minLength": 1, "maxLength": 240},
            "language_code": {"bsonType": "string", "minLength": 2, "maxLength": 10},
            "provider": {"enum": ["ambient_cinema", "veo"]},
            "model_name": {"bsonType": "string", "minLength": 1},
            "render_mode": {"enum": ["ambient_cinema", "veo_clip"]},
            "status": {"enum": ["ready", "rendering", "failed"]},
            "aspect_ratio": {"enum": ["16:9", "9:16"]},
            "total_duration_seconds": {"bsonType": "int", "minimum": 1},
            "video_url": _NULLABLE_STR,
            "external_operation_name": _NULLABLE_STR,
            "scenes": {"bsonType": "array", "items": {"bsonType": "object"}},
            "disclosure": _NULLABLE_STR,
            "error_message": _NULLABLE_STR,
            "created_at": _DATE_SCHEMA,
            "updated_at": _DATE_SCHEMA,
        },
    ),
}

COLLECTION_INDEXES: dict[str, list[IndexModel]] = {
    "users": [
        IndexModel([("email", ASCENDING)], unique=True, name="uniq_users_email"),
    ],
    "user_settings": [
        IndexModel([("user_id", ASCENDING)], unique=True, name="uniq_user_settings_user_id"),
    ],
    "user_interests": [
        IndexModel(
            [("user_id", ASCENDING), ("interest_key", ASCENDING)],
            unique=True,
            name="uniq_user_interests_user_key",
        ),
    ],
    "user_preferences": [
        IndexModel([("user_id", ASCENDING)], unique=True, name="uniq_user_preferences_user_id"),
    ],
    "user_feedback": [
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_feedback_user_created",
        ),
    ],
    "user_content_signals": [
        IndexModel(
            [("user_id", ASCENDING), ("observed_at", DESCENDING)],
            name="idx_signals_user_observed",
        ),
    ],
    "user_interest_profiles": [
        IndexModel(
            [("user_id", ASCENDING), ("topic", ASCENDING)],
            unique=True,
            name="uniq_interest_profiles_user_topic",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("score", DESCENDING)],
            name="idx_interest_profiles_user_score",
        ),
    ],
    "content_sources": [
        IndexModel([("name", ASCENDING)], unique=True, name="uniq_content_sources_name"),
    ],
    "content_items": [
        IndexModel(
            [("category", ASCENDING), ("language_code", ASCENDING), ("is_published", ASCENDING)],
            name="idx_content_cat_lang_pub",
        ),
        IndexModel([("source_id", ASCENDING)], name="idx_content_source_id"),
        IndexModel([("intensity_level", ASCENDING)], name="idx_content_intensity"),
    ],
    "content_embeddings": [
        IndexModel(
            [("content_id", ASCENDING), ("model_name", ASCENDING)],
            unique=True,
            name="uniq_content_embeddings_content_model",
        ),
    ],
    "sleep_sessions": [
        IndexModel(
            [("user_id", ASCENDING), ("started_at", DESCENDING)],
            name="idx_sessions_user_started",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("idempotency_key", ASCENDING)],
            unique=True,
            partialFilterExpression={"idempotency_key": {"$type": "string"}},
            name="uniq_sessions_user_idempotency",
        ),
    ],
    "session_queue": [
        IndexModel(
            [("session_id", ASCENDING), ("sequence_number", ASCENDING)],
            unique=True,
            name="uniq_session_queue_seq",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("session_id", ASCENDING)],
            name="idx_session_queue_user_session",
        ),
    ],
    "session_events": [
        IndexModel(
            [("session_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_session_events_session_created",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_session_events_user_created",
        ),
    ],
    "voice_commands": [
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_voice_commands_user_created",
        ),
        IndexModel(
            [("session_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_voice_commands_session_created",
        ),
    ],
    "generation_jobs": [
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_generation_jobs_user_created",
        ),
        IndexModel(
            [("status", ASCENDING), ("created_at", DESCENDING)],
            name="idx_generation_jobs_status_created",
        ),
    ],
    "generated_content": [
        IndexModel(
            [("generation_job_id", ASCENDING), ("chunk_index", ASCENDING)],
            unique=True,
            name="uniq_generated_content_job_chunk",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("content_item_id", ASCENDING)],
            name="idx_generated_content_user_item",
        ),
    ],
    "saved_content": [
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_saved_content_user_created",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("normalized_url", ASCENDING)],
            unique=True,
            partialFilterExpression={"normalized_url": {"$type": "string"}},
            name="uniq_saved_content_user_url",
        ),
    ],
    "connected_accounts": [
        IndexModel(
            [("user_id", ASCENDING), ("provider", ASCENDING)],
            unique=True,
            name="uniq_connected_accounts_user_provider",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("updated_at", DESCENDING)],
            name="idx_connected_accounts_user_updated",
        ),
    ],
    "provider_capabilities": [
        IndexModel(
            [("provider", ASCENDING)],
            unique=True,
            name="uniq_provider_capabilities_provider",
        ),
    ],
    "automation_preferences": [
        IndexModel(
            [("user_id", ASCENDING)],
            unique=True,
            name="uniq_automation_preferences_user_id",
        ),
    ],
    "automation_events": [
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_automation_events_user_created",
        ),
    ],
    "story_videos": [
        IndexModel(
            [("user_id", ASCENDING), ("content_id", ASCENDING)],
            unique=True,
            name="uniq_story_videos_user_content",
        ),
        IndexModel(
            [("user_id", ASCENDING), ("created_at", DESCENDING)],
            name="idx_story_videos_user_created",
        ),
    ],
}


async def apply_mongodb_schema(db: Any) -> dict[str, int]:
    """Idempotently apply collection validators and indexes to a MongoDB database."""
    existing = set(await db.list_collection_names())
    created = 0
    updated = 0
    indexes_applied = 0

    for name in REQUIRED_COLLECTIONS:
        validator = COLLECTION_VALIDATORS[name]
        if name not in existing:
            await db.create_collection(
                name,
                validator=validator,
                validationLevel="strict",
                validationAction="error",
            )
            created += 1
        else:
            await db.command(
                {
                    "collMod": name,
                    "validator": validator,
                    "validationLevel": "strict",
                    "validationAction": "error",
                }
            )
            updated += 1

        models = COLLECTION_INDEXES.get(name, [])
        if models:
            await db[name].create_indexes(models)
            indexes_applied += len(models)

    return {
        "collections_total": len(REQUIRED_COLLECTIONS),
        "collections_created": created,
        "collections_updated": updated,
        "indexes_applied": indexes_applied,
    }
