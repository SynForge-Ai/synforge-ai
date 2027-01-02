"""Error responses in the shape of contracts/internal.yaml."""

from uuid import uuid4

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.tokens import InvalidToken


def error_response(
    status: int, code: str, message: str, details: list[dict[str, str]] | None = None
) -> JSONResponse:
    error = {"code": code, "message": message, "details": details or [], "requestId": str(uuid4())}
    return JSONResponse({"error": error}, status_code=status)


async def _invalid_token(request: Request, error: InvalidToken) -> JSONResponse:
    return error_response(401, "UNAUTHENTICATED", "The token is missing, expired or not valid for this call.")


async def _validation_failed(request: Request, error: RequestValidationError) -> JSONResponse:
    # Only the place and the rule: the input can hold an API key.
    details = [{"field": ".".join(map(str, e["loc"][1:])), "issue": e["msg"]} for e in error.errors()]
    return error_response(400, "VALIDATION_FAILED", "The request is not valid.", details)


def install(app: FastAPI) -> None:
    app.add_exception_handler(InvalidToken, _invalid_token)
    app.add_exception_handler(RequestValidationError, _validation_failed)
