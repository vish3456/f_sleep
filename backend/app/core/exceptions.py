import logging
from typing import Any

from fastapi import FastAPI, Request
from fastapi.encoders import jsonable_encoder
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

logger = logging.getLogger("sleepflow.exceptions")


class SleepFlowError(Exception):
    """Base domain/application exception producing a standardized error envelope."""

    def __init__(
        self,
        code: str,
        message: str,
        status_code: int = 500,
        details: Any | None = None,
    ) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code
        self.details = details


class NotFoundError(SleepFlowError):
    def __init__(self, message: str = "Resource not found.", details: Any | None = None) -> None:
        super().__init__(code="not_found", message=message, status_code=404, details=details)


class UnauthorizedError(SleepFlowError):
    def __init__(self, message: str = "Authentication required.", details: Any | None = None) -> None:
        super().__init__(code="unauthorized", message=message, status_code=401, details=details)


class ForbiddenError(SleepFlowError):
    def __init__(self, message: str = "Access forbidden.", details: Any | None = None) -> None:
        super().__init__(code="forbidden", message=message, status_code=403, details=details)


class ValidationError(SleepFlowError):
    def __init__(self, message: str = "Validation failed.", details: Any | None = None) -> None:
        super().__init__(code="validation_error", message=message, status_code=422, details=details)


class ConflictError(SleepFlowError):
    def __init__(self, message: str = "Resource conflict.", details: Any | None = None) -> None:
        super().__init__(code="conflict", message=message, status_code=409, details=details)


class ServiceUnavailableError(SleepFlowError):
    def __init__(
        self,
        message: str = "Service is temporarily unavailable.",
        details: Any | None = None,
    ) -> None:
        super().__init__(
            code="service_unavailable",
            message=message,
            status_code=503,
            details=details,
        )


def _get_request_id(request: Request) -> str | None:
    return getattr(request.state, "request_id", None)


def _error_response(
    request: Request,
    *,
    status_code: int,
    code: str,
    message: str,
    details: Any | None = None,
) -> JSONResponse:
    return JSONResponse(
        status_code=status_code,
        content={
            "error": {
                "code": code,
                "message": message,
                "details": details,
                "request_id": _get_request_id(request),
            }
        },
    )


def register_exception_handlers(app: FastAPI) -> None:
    """Attach standardized JSON error envelope handlers to the FastAPI app."""

    @app.exception_handler(SleepFlowError)
    async def handle_sleepflow_error(request: Request, exc: SleepFlowError) -> JSONResponse:
        return _error_response(
            request,
            status_code=exc.status_code,
            code=exc.code,
            message=exc.message,
            details=exc.details,
        )

    @app.exception_handler(RequestValidationError)
    async def handle_validation_error(
        request: Request, exc: RequestValidationError
    ) -> JSONResponse:
        return _error_response(
            request,
            status_code=422,
            code="validation_error",
            message="Request validation failed.",
            details=jsonable_encoder(exc.errors()),
        )

    @app.exception_handler(StarletteHTTPException)
    async def handle_http_exception(
        request: Request, exc: StarletteHTTPException
    ) -> JSONResponse:
        code = "not_found" if exc.status_code == 404 else "http_error"
        message = str(exc.detail) if exc.detail else "HTTP error occurred."
        return _error_response(
            request,
            status_code=exc.status_code,
            code=code,
            message=message,
        )

    @app.exception_handler(Exception)
    async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
        logger.exception("Unhandled exception for request_id=%s", _get_request_id(request))
        return _error_response(
            request,
            status_code=500,
            code="internal_server_error",
            message="An unexpected error occurred.",
        )
