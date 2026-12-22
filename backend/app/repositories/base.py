from typing import Any
from uuid import UUID

from app.database.schema import USER_OWNED_COLLECTIONS


class UserScopedRepository:
    """Application-layer user isolation guard (replaces database-level RLS).

    Every query, update, delete, and insert on a user-owned MongoDB collection
    MUST pass through this helper so the verified JWT user_id is unconditionally
    applied and cannot be spoofed by caller-supplied filter dictionaries.
    """

    def __init__(self, collection_name: str, *, owner_field: str = "user_id") -> None:
        if collection_name not in USER_OWNED_COLLECTIONS:
            raise ValueError(f"Collection '{collection_name}' is not a user-owned collection.")
        if collection_name == "users" and owner_field == "user_id":
            owner_field = "_id"
        self.collection_name = collection_name
        self.owner_field = owner_field

    def scoped_filter(
        self,
        user_id: UUID,
        extra_filter: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        """Return a copy of extra_filter with the owner field forcibly set to user_id."""
        scoped = dict(extra_filter) if extra_filter else {}
        scoped[self.owner_field] = str(user_id)
        return scoped

    def stamp_owner(self, user_id: UUID, document: dict[str, Any]) -> dict[str, Any]:
        """Return a copy of document with the owner field forcibly set to user_id."""
        stamped = dict(document)
        stamped[self.owner_field] = str(user_id)
        return stamped
