"""REST routes for Universal Provider Integrations (/api/v1/integrations)."""

from fastapi import APIRouter, Depends, Query

from app.core.security import AuthenticatedUser, get_current_user
from app.schemas.integration import (
    ProviderAuthorizeRequest,
    ProviderAuthorizeResponse,
    ProviderCallbackResponse,
    ProviderCapabilitiesResponse,
    ProviderDisconnectResponse,
    ProviderDiscoverRequest,
    ProviderDiscoverResponse,
    ProviderIntegrationItemResponse,
    ProviderListResponse,
)
from app.services.integrations.integration_service import (
    IntegrationService,
    get_integration_service,
)

router = APIRouter()


@router.get("", response_model=ProviderListResponse)
async def list_integrations(
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderListResponse:
    return await service.list_integrations(current_user.user_id)


@router.get("/{provider}", response_model=ProviderIntegrationItemResponse)
async def get_integration(
    provider: str,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderIntegrationItemResponse:
    return await service.get_integration(current_user.user_id, provider)


@router.get("/{provider}/capabilities", response_model=ProviderCapabilitiesResponse)
async def get_provider_capabilities(
    provider: str,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderCapabilitiesResponse:
    return service.get_capabilities(provider)


@router.post("/{provider}/authorize", response_model=ProviderAuthorizeResponse)
async def authorize_provider(
    provider: str,
    payload: ProviderAuthorizeRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderAuthorizeResponse:
    return await service.authorize_provider(current_user.user_id, provider, payload)


@router.get("/{provider}/callback", response_model=ProviderCallbackResponse)
async def oauth_callback(
    provider: str,
    code: str | None = Query(default=None),
    state: str | None = Query(default=None),
    error: str | None = Query(default=None),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderCallbackResponse:
    return await service.handle_oauth_callback(
        provider=provider,
        code=code,
        state=state,
        error=error,
    )


@router.post("/{provider}/discover", response_model=ProviderDiscoverResponse)
async def discover_provider_content(
    provider: str,
    payload: ProviderDiscoverRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderDiscoverResponse:
    return await service.discover_content(current_user.user_id, provider, payload)


@router.delete("/{provider}", response_model=ProviderDisconnectResponse)
async def disconnect_provider(
    provider: str,
    current_user: AuthenticatedUser = Depends(get_current_user),
    service: IntegrationService = Depends(get_integration_service),
) -> ProviderDisconnectResponse:
    return await service.disconnect_provider(current_user.user_id, provider)
