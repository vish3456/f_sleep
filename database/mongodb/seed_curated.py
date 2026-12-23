"""Idempotent seed script for verified public-domain SleepFlow curated catalogue.

Usage (from sleepflow-starter-kit/backend/ in PowerShell):
    .\\.venv\\Scripts\\python.exe ..\\database\\mongodb\\seed_curated.py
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
from app.repositories.content_repository import ContentRepository


async def main() -> int:
    configure_logging(settings.log_level)
    if not settings.is_mongodb_configured:
        print("MONGODB_URI is not set. Configure backend/.env before running seed_curated.py.")
        return 1

    manager = DatabaseConnectionManager(settings)
    await manager.connect()
    try:
        repo = ContentRepository(manager.get_database())
        summary = await repo.ensure_curated_catalog_seeded()
        print("Curated public-domain catalogue seed complete:", summary)
        return 0
    finally:
        await manager.disconnect()


if __name__ == "__main__":
    raise SystemExit(asyncio.run(main()))
