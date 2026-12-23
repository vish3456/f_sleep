from app.core.config import Settings, settings
from app.core.exceptions import ServiceUnavailableError
from app.services.ai.gemini_provider import GeminiAIProvider
from app.services.ai.local_provider import LocalCalmAIProvider
from app.services.ai.provider import AIProvider


def resolve_ai_provider(app_settings: Settings) -> AIProvider:
    """Resolve the active AIProvider implementation from runtime settings."""
    provider = app_settings.ai_provider.strip().lower()

    if provider == "local":
        return LocalCalmAIProvider()

    if provider == "gemini" and app_settings.gemini_api_key.strip():
        return GeminiAIProvider(
            api_key=app_settings.gemini_api_key,
            model_name=app_settings.ai_model_name,
            timeout_seconds=float(app_settings.request_timeout_seconds),
            max_retries=app_settings.ai_max_retries,
        )

    if app_settings.ai_allow_local_fallback:
        return LocalCalmAIProvider()

    raise ServiceUnavailableError(
        message="AI content provider is not configured.",
        details={"provider": provider, "required_env": ["GEMINI_API_KEY"]},
    )


def get_ai_provider() -> AIProvider:
    return resolve_ai_provider(settings)
