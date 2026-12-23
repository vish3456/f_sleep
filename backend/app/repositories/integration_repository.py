"""Owner-scoped MongoDB repository for connected_accounts & shared provider_capabilities."""

from datetime import datetime, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends
from pymongo import DESCENDING

from app.database.connection import DatabaseConnectionManager
from app.database.dependencies import get_db_manager
from app.integrations.base_provider import ProviderDescriptor
from app.repositories.base import UserScopedRepository


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


class IntegrationRepository:
    """Persists user connected accounts (with encrypted tokens) and capability registry."""

    def __init__(self, db: Any) -> None:
        self._db = db
        self._accounts_guard = UserScopedRepository("connected_accounts")

    async def sync_provider_capabilities(self, descriptors: list[ProviderDescriptor]) -> None:
        now = _utc_now()
        for desc in descriptors:
            existing = await self._db["provider_capabilities"].find_one(
                {"provider": desc.provider}
            )
            payload = {
                "provider": desc.provider,
                "display_name": desc.display_name,
                "category": desc.category,
                "auth_type": desc.auth_type.value,
                "capabilities": [cap.value for cap in desc.capabilities],
                "limitations": list(desc.limitations),
                "is_active": True,
                "updated_at": now,
            }
            if existing is None:
                await self._db["provider_capabilities"].insert_one(
                    {"_id": str(uuid4()), **payload, "created_at": now}
                )
            else:
                await self._db["provider_capabilities"].update_one(
                    {"_id": existing["_id"]},
                    {"$set": payload},
                )

    async def list_user_connections(self, user_id: UUID) -> list[dict[str, Any]]:
        return await (
            self._db["connected_accounts"]
            .find(self._accounts_guard.scoped_filter(user_id))
            .sort("updated_at", DESCENDING)
            .to_list(length=100)
        )

    async def get_connection(self, user_id: UUID, provider: str) -> dict[str, Any] | None:
        return await self._db["connected_accounts"].find_one(
            self._accounts_guard.scoped_filter(
                user_id, {"provider": provider.strip().lower()}
            )
        )

    async def upsert_connection(
        self,
        *,
        user_id: UUID,
        provider: str,
        connection_status: str,
        scopes: list[str],
        provider_user_id: str | None = None,
        display_label: str | None = None,
        encrypted_access_token: str | None = None,
        encrypted_refresh_token: str | None = None,
        expires_at: datetime | None = None,
        provider_config: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        normalized_provider = provider.strip().lower()
        now = _utc_now()
        existing = await self.get_connection(user_id, normalized_provider)
        config = dict(provider_config) if provider_config is not None else {}

        if existing is None:
            doc = self._accounts_guard.stamp_owner(
                user_id,
                {
                    "_id": str(uuid4()),
                    "provider": normalized_provider,
                    "provider_user_id": provider_user_id,
                    "display_label": display_label,
                    "encrypted_access_token": encrypted_access_token,
                    "encrypted_refresh_token": encrypted_refresh_token,
                    "expires_at": expires_at,
                    "scopes": list(scopes),
                    "connection_status": connection_status,
                    "provider_config": config,
                    "created_at": now,
                    "updated_at": now,
                },
            )
            await self._db["connected_accounts"].insert_one(doc)
            return doc

        updates = {
            "provider_user_id": (
                provider_user_id
                if provider_user_id is not None
                else existing.get("provider_user_id")
            ),
            "display_label": (
                display_label
                if display_label is not None
                else existing.get("display_label")
            ),
            "encrypted_access_token": encrypted_access_token,
            "encrypted_refresh_token": encrypted_refresh_token,
            "expires_at": expires_at,
            "scopes": list(scopes),
            "connection_status": connection_status,
            "provider_config": config,
            "updated_at": now,
        }
        await self._db["connected_accounts"].update_one(
            self._accounts_guard.scoped_filter(user_id, {"_id": existing["_id"]}),
            {"$set": updates},
        )
        return {**existing, **updates}

    async def delete_connection(self, user_id: UUID, provider: str) -> bool:
        result = await self._db["connected_accounts"].delete_many(
            self._accounts_guard.scoped_filter(
                user_id, {"provider": provider.strip().lower()}
            )
        )
        deleted_count = (
            int(result.deleted_count) if hasattr(result, "deleted_count") else int(result)
        )
        return deleted_count > 0


def get_integration_repository(
    db_manager: DatabaseConnectionManager = Depends(get_db_manager),
) -> IntegrationRepository:
    return IntegrationRepository(db_manager.get_database())
