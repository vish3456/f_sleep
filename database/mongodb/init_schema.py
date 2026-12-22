"""Idempotent MongoDB Atlas schema bootstrap script.

Applies $jsonSchema validators and indexes for all 14 SleepFlow collections.
Usage (from sleepflow-starter-kit/ in PowerShell):
    .\backend\.venv\Scripts\python.exe .\database\mongodb\init_schema.py

Usage (from sleepflow-starter-kit/backend/ in PowerShell):
    .\.venv\Scripts\python.exe ..\database\mongodb\init_schema.py
"""

import asyncio
import sys
from pathlib import Path

BACKEND_DIR = Path(__file__).resolve().parents[2] / "backend"
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

from app.core.config import settings
from app.core.logging import configure_logging
from app.database.connection import DatabaseConnectionManager
from app.database.schema import apply_mongodb_schema


async def main() -> int:
    configure_logging(settings.log_level)
    if not settings.is_mongodb_configured:
        print(
            "MONGODB_URI is not set. Configure backend/.env before running init_schema.py."
        )
        return 1

    manager = DatabaseConnectionManager(settings)
    await manager.connect()
    try:
        reachable = await manager.ping()
        if not reachable:
            print("Failed to reach MongoDB deployment. Check MONGODB_URI and network access.")
            return 1
        summary = await apply_mongodb_schema(manager.get_database())
        print("MongoDB schema bootstrap complete:", summary)
        print(
            "Next (Sprint 4+): create Atlas Vector Search index using "
            "database/mongodb/atlas_vector_index.json in MongoDB Atlas."
        )
        return 0
    finally:
        await manager.disconnect()


if __name__ == "__main__":
    raise SystemExit(asyncio.run(main()))
