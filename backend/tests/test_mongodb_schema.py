import json
from pathlib import Path
from uuid import uuid4

import pytest

from app.database.schema import (
    COLLECTION_INDEXES,
    COLLECTION_VALIDATORS,
    EMBEDDING_DIMENSIONS,
    REQUIRED_COLLECTIONS,
    SHARED_CATALOG_COLLECTIONS,
    USER_OWNED_COLLECTIONS,
)
from app.repositories.base import UserScopedRepository

VECTOR_INDEX_PATH = (
    Path(__file__).resolve().parents[2] / "database" / "mongodb" / "atlas_vector_index.json"
)


def test_all_fourteen_master_spec_collections_have_validators_and_indexes():
    assert len(REQUIRED_COLLECTIONS) == 15
    assert set(REQUIRED_COLLECTIONS) == USER_OWNED_COLLECTIONS | SHARED_CATALOG_COLLECTIONS

    for name in REQUIRED_COLLECTIONS:
        assert name in COLLECTION_VALIDATORS, f"Missing validator for {name}"
        assert name in COLLECTION_INDEXES and len(COLLECTION_INDEXES[name]) >= 1, (
            f"Missing indexes for {name}"
        )
        schema = COLLECTION_VALIDATORS[name]["$jsonSchema"]
        assert "created_at" in schema["required"], f"{name} must require created_at"


def test_user_owned_collections_require_owner_id():
    for name in USER_OWNED_COLLECTIONS:
        required = COLLECTION_VALIDATORS[name]["$jsonSchema"]["required"]
        owner_field = "_id" if name == "users" else "user_id"
        assert owner_field in required, f"{name} must require {owner_field}"


def test_voice_commands_forbids_raw_audio_and_extra_properties():
    schema = COLLECTION_VALIDATORS["voice_commands"]["$jsonSchema"]
    assert schema["additionalProperties"] is False
    props = schema["properties"]
    for forbidden in ("raw_audio", "audio_blob", "audio_bytes", "audio_url", "recording_url"):
        assert forbidden not in props, f"voice_commands must not allow {forbidden}"


def test_atlas_vector_index_definition_is_valid():
    assert VECTOR_INDEX_PATH.exists(), "atlas_vector_index.json is missing"
    data = json.loads(VECTOR_INDEX_PATH.read_text(encoding="utf-8"))
    assert data["type"] == "vectorSearch"
    assert data["collectionName"] == "content_embeddings"
    vector_fields = [f for f in data["definition"]["fields"] if f["type"] == "vector"]
    assert len(vector_fields) == 1
    assert vector_fields[0]["path"] == "embedding"
    assert vector_fields[0]["numDimensions"] == EMBEDDING_DIMENSIONS
    assert vector_fields[0]["similarity"] == "cosine"


def test_user_scoped_repository_prevents_owner_spoofing():
    alice = uuid4()
    bob = uuid4()

    sessions_repo = UserScopedRepository("sleep_sessions")
    filtered = sessions_repo.scoped_filter(alice, {"user_id": str(bob), "status": "active"})
    assert filtered["user_id"] == str(alice)
    assert filtered["status"] == "active"

    doc = sessions_repo.stamp_owner(alice, {"user_id": str(bob), "status": "active"})
    assert doc["user_id"] == str(alice)

    users_repo = UserScopedRepository("users")
    assert users_repo.owner_field == "_id"
    assert users_repo.scoped_filter(alice, {"_id": str(bob)})["_id"] == str(alice)

    with pytest.raises(ValueError):
        UserScopedRepository("content_items")
