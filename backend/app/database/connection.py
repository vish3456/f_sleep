import logging
from typing import Any

import certifi
from pymongo import AsyncMongoClient

from app.core.config import Settings, settings
from app.core.exceptions import ServiceUnavailableError

logger = logging.getLogger("sleepflow.database")


class DatabaseConnectionManager:
    """Manages the PyMongo AsyncMongoClient lifecycle for MongoDB Atlas.

    When MONGODB_URI is unset (local Sprint 1 startup), the manager remains
    gracefully disconnected so health/docs and validation stubs still work.
    """

    def __init__(self, app_settings: Settings) -> None:
        self._settings = app_settings
        self._client: AsyncMongoClient | None = None
        self._db: Any | None = None

    @property
    def is_configured(self) -> bool:
        return self._settings.is_mongodb_configured

    @property
    def is_connected(self) -> bool:
        return self._client is not None and self._db is not None

    async def connect(self) -> None:
        if not self.is_configured:
            logger.info("MONGODB_URI is not configured; starting without MongoDB connection.")
            return
        if self._client is not None:
            return
        self._client = AsyncMongoClient(
            self._settings.mongodb_uri,
            serverSelectionTimeoutMS=self._settings.mongodb_timeout_ms,
            tlsCAFile=certifi.where(),
        )
        self._db = self._client[self._settings.mongodb_db_name]
        logger.info("MongoDB client initialized for database '%s'.", self._settings.mongodb_db_name)

    async def disconnect(self) -> None:
        if self._client is not None:
            await self._client.close()
            self._client = None
            self._db = None
            logger.info("MongoDB client closed.")

    async def ping(self) -> bool:
        if self._client is None:
            return False
        try:
            await self._client.admin.command("ping")
            return True
        except Exception:
            logger.warning("MongoDB ping failed.", exc_info=True)
            return False

    def require_configured(self) -> None:
        if not self.is_configured:
            raise ServiceUnavailableError(
                message="MongoDB database is not configured yet.",
                details={"required_env": ["MONGODB_URI", "MONGODB_DB_NAME"]},
            )

    def get_database(self) -> Any:
        self.require_configured()
        if self._db is None:
            raise ServiceUnavailableError(
                message="MongoDB client is not connected.",
            )
        return self._db


db_manager = DatabaseConnectionManager(settings)
