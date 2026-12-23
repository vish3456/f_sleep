from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND_ENV_FILE = Path(__file__).resolve().parents[2] / ".env"


class Settings(BaseSettings):
    app_name: str = "SleepFlow API"
    app_version: str = "0.1.0"
    app_env: str = "local"
    api_v1_prefix: str = "/api/v1"
    log_level: str = "INFO"
    cors_origins: str = "http://localhost:3000"
    request_timeout_seconds: int = 30

    # MongoDB Atlas configuration (backend-only; never expose URI to Android).
    mongodb_uri: str = ""
    mongodb_db_name: str = "sleepflow"
    mongodb_timeout_ms: int = 5000

    # FastAPI JWT authentication configuration.
    jwt_secret_key: str = ""
    jwt_algorithm: str = "HS256"
    jwt_access_token_expire_minutes: int = 30
    jwt_refresh_token_expire_days: int = 30

    # Pluggable audio storage configuration (local dev or S3 / Cloudflare R2 in prod).
    storage_provider: str = "local"
    storage_local_dir: str = "./storage"
    storage_bucket_name: str = ""
    storage_endpoint_url: str = ""
    storage_access_key_id: str = ""
    storage_secret_access_key: str = ""

    # AI provider settings (behind interchangeable AIProvider interface).
    ai_provider: str = "gemini"
    ai_model_name: str = "gemini-3.5-flash-lite"
    ai_allow_local_fallback: bool = True
    ai_max_retries: int = 2
    gemini_api_key: str = ""

    model_config = SettingsConfigDict(
        env_file=BACKEND_ENV_FILE,
        env_file_encoding="utf-8",
        extra="ignore",
    )

    @property
    def cors_origin_list(self) -> list[str]:
        return [origin.strip() for origin in self.cors_origins.split(",") if origin.strip()]

    @property
    def is_mongodb_configured(self) -> bool:
        return bool(self.mongodb_uri.strip())

    @property
    def is_auth_configured(self) -> bool:
        return len(self.jwt_secret_key.strip()) >= 32

    @property
    def is_ai_configured(self) -> bool:
        if self.ai_provider.lower() == "gemini":
            return bool(self.gemini_api_key.strip())
        return False


settings = Settings()
