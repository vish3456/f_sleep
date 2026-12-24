"""Lightweight async in-memory MongoDB double for fast unit/API tests."""

import re
from copy import deepcopy
from typing import Any

from pymongo import DESCENDING
from pymongo.errors import DuplicateKeyError


def _get_nested(doc: dict[str, Any], key: str) -> Any:
    current: Any = doc
    for part in key.split("."):
        if isinstance(current, dict) and part in current:
            current = current[part]
        else:
            return None
    return current


def _matches(doc: dict[str, Any], query: dict[str, Any]) -> bool:
    for key, expected in query.items():
        actual = _get_nested(doc, key) if "." in key else doc.get(key)
        if isinstance(expected, dict):
            if "$in" in expected and actual not in expected["$in"]:
                return False
            if "$nin" in expected and actual in expected["$nin"]:
                return False
            if "$lte" in expected and (actual is None or actual > expected["$lte"]):
                return False
            if "$gte" in expected and (actual is None or actual < expected["$gte"]):
                return False
            if "$regex" in expected:
                flags = re.IGNORECASE if "i" in str(expected.get("$options", "")) else 0
                if not isinstance(actual, str) or re.search(expected["$regex"], actual, flags) is None:
                    return False
        elif isinstance(actual, list):
            if expected not in actual:
                return False
        else:
            if actual != expected:
                return False
    return True


class InMemoryCursor:
    def __init__(self, docs: list[dict[str, Any]]) -> None:
        self._docs = docs

    def sort(self, field: str, direction: int = 1) -> "InMemoryCursor":
        reverse = direction == DESCENDING
        self._docs.sort(key=lambda d: d.get(field, ""), reverse=reverse)
        return self

    async def to_list(self, length: int | None = None) -> list[dict[str, Any]]:
        result = self._docs if length is None else self._docs[:length]
        return [deepcopy(doc) for doc in result]


class InMemoryCollection:
    def __init__(self, unique_keys: list[tuple[str, ...]] | None = None) -> None:
        self._docs: list[dict[str, Any]] = []
        self._unique_keys = unique_keys or []

    async def find_one(self, query: dict[str, Any]) -> dict[str, Any] | None:
        for doc in self._docs:
            if _matches(doc, query):
                return deepcopy(doc)
        return None

    def find(self, query: dict[str, Any]) -> InMemoryCursor:
        matched = [doc for doc in self._docs if _matches(doc, query)]
        return InMemoryCursor(matched)

    async def insert_one(self, document: dict[str, Any]) -> None:
        for key_tuple in self._unique_keys:
            candidate = tuple(document.get(k) for k in key_tuple)
            for existing in self._docs:
                if tuple(existing.get(k) for k in key_tuple) == candidate:
                    raise DuplicateKeyError(f"Duplicate key for {key_tuple}")
        self._docs.append(deepcopy(document))

    async def update_one(self, query: dict[str, Any], update: dict[str, Any]) -> None:
        for doc in self._docs:
            if _matches(doc, query):
                if "$set" in update:
                    doc.update(deepcopy(update["$set"]))
                return

    async def delete_many(self, query: dict[str, Any]) -> int:
        kept = [doc for doc in self._docs if not _matches(doc, query)]
        deleted_count = len(self._docs) - len(kept)
        self._docs = kept
        return deleted_count


class InMemoryMongoDatabase:
    def __init__(self) -> None:
        self._collections: dict[str, InMemoryCollection] = {
            "users": InMemoryCollection(unique_keys=[("_id",), ("email",)]),
            "user_settings": InMemoryCollection(unique_keys=[("user_id",)]),
            "user_preferences": InMemoryCollection(unique_keys=[("user_id",)]),
            "user_interests": InMemoryCollection(unique_keys=[("user_id", "interest_key")]),
            "content_sources": InMemoryCollection(unique_keys=[("_id",), ("name",)]),
            "content_items": InMemoryCollection(unique_keys=[("_id",)]),
            "user_feedback": InMemoryCollection(unique_keys=[("_id",)]),
            "user_content_signals": InMemoryCollection(unique_keys=[("_id",)]),
            "user_interest_profiles": InMemoryCollection(
                unique_keys=[("_id",), ("user_id", "topic")]
            ),
            "content_embeddings": InMemoryCollection(
                unique_keys=[("_id",), ("content_id", "model_name")]
            ),
            "voice_commands": InMemoryCollection(unique_keys=[("_id",)]),
            "sleep_sessions": InMemoryCollection(unique_keys=[("_id",)]),
            "session_queue": InMemoryCollection(
                unique_keys=[("_id",), ("session_id", "sequence_number")]
            ),
            "session_events": InMemoryCollection(unique_keys=[("_id",)]),
            "saved_content": InMemoryCollection(unique_keys=[("_id",)]),
            "generation_jobs": InMemoryCollection(unique_keys=[("_id",)]),
            "generated_content": InMemoryCollection(
                unique_keys=[("_id",), ("generation_job_id", "chunk_index")]
            ),
            "connected_accounts": InMemoryCollection(
                unique_keys=[("_id",), ("user_id", "provider")]
            ),
            "provider_capabilities": InMemoryCollection(
                unique_keys=[("_id",), ("provider",)]
            ),
            "automation_preferences": InMemoryCollection(
                unique_keys=[("_id",), ("user_id",)]
            ),
            "automation_events": InMemoryCollection(unique_keys=[("_id",)]),
            "story_videos": InMemoryCollection(
                unique_keys=[("_id",), ("user_id", "content_id")]
            ),
        }

    def __getitem__(self, name: str) -> InMemoryCollection:
        if name not in self._collections:
            self._collections[name] = InMemoryCollection()
        return self._collections[name]
