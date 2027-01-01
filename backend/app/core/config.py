from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND_ENV_FILE = Path(__file__).resolve().parents[2] / ".env"


class Settings(BaseSettings):
    app_name: str = "SleepFlow API"
    app_version: str = "0.1.0"
    app_env: str = "local"
    api_v1_prefix: str = "/api/v1"
    log_level: str = "INFO"
    cors_origins: str = "https://f-sleep.onrender.com,http://localhost:3000"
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

    # Story-based video generation (ambient_cinema | veo | hybrid).
    video_provider: str = "ambient_cinema"
    video_model_name: str = "veo-2.0-generate-001"
    video_image_model_name: str = "gemini-2.5-flash-image"
    video_generate_scene_images: bool = True
    video_allow_storyboard_fallback: bool = True

    # Universal provider integrations (backend-only secrets; never expose to Android).
    token_encryption_key: str = ""
    oauth_redirect_base_url: str = "https://f-sleep.onrender.com"
    youtube_client_id: str = ""
    youtube_client_secret: str = ""
    youtube_api_key: str = ""
    spotify_client_id: str = ""
    spotify_client_secret: str = ""

    # Production hardening: per-client sliding-window rate limiting (Phase 8).
    rate_limit_enabled: bool = True
    rate_limit_per_minute: int = 120
    rate_limit_auth_per_minute: int = 20
    rate_limit_ai_per_minute: int = 30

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

    @property
    def is_cloud_video_configured(self) -> bool:
        return self.video_provider.lower() in {"veo", "hybrid"} and bool(
            self.gemini_api_key.strip()
        )

    @property
    def is_youtube_configured(self) -> bool:
        return bool(self.youtube_client_id.strip() and self.youtube_client_secret.strip())

    @property
    def is_youtube_search_configured(self) -> bool:
        return bool(self.youtube_api_key.strip())

    @property
    def is_spotify_configured(self) -> bool:
        return bool(self.spotify_client_id.strip() and self.spotify_client_secret.strip())


settings = Settings()
