from app.database.connection import DatabaseConnectionManager, db_manager


def get_db_manager() -> DatabaseConnectionManager:
    """FastAPI dependency returning the shared database connection manager."""
    return db_manager
