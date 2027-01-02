"""One set of errors for every provider (Reference section 9.9)."""

import asyncio
import math
from typing import Literal

import httpx

Category = Literal[
    "auth_invalid", "invalid_request", "content_filtered", "context_exceeded",
    "rate_limited", "timeout", "provider_unavailable",
]
_RETRYABLE = {"rate_limited", "timeout", "provider_unavailable"}
_CONTEXT_HINTS = ("context_length", "context length", "context window", "prompt is too long")


class LlmError(Exception):
    """A failed model call. It never holds the provider's message, which may contain the key or the prompt."""

    def __init__(self, category: Category, http_status: int | None = None, retry_after: float | None = None):
        super().__init__(category if http_status is None else f"{category} (HTTP {http_status})")
        self.category = category
        self.http_status = http_status
        self.retry_after = retry_after

    @property
    def retryable(self) -> bool:
        return self.category in _RETRYABLE


class InvalidModelOutput(Exception):
    """The answer was still unusable after one repair. The step fails."""


def normalise(error: Exception) -> LlmError | None:
    """Translate a provider or network error. None means it is not one, but a bug that must not be hidden."""
    if isinstance(error, LlmError):
        return error
    if isinstance(error, (asyncio.TimeoutError, TimeoutError, httpx.TimeoutException)):
        return LlmError("timeout")

    status = _status(error)
    if status is not None:
        return LlmError(_category(status, str(error).lower()), status, _retry_after(error))

    # The provider SDKs wrap network errors in classes of their own.
    names = {cls.__name__ for cls in type(error).__mro__}
    if "APITimeoutError" in names:
        return LlmError("timeout")
    if isinstance(error, (httpx.TransportError, ConnectionError)) or "APIConnectionError" in names:
        return LlmError("provider_unavailable")
    return None


def _category(status: int, message: str) -> Category:
    if status in (401, 403):
        return "auth_invalid"
    if status == 429:
        return "rate_limited"
    if status in (408, 504):
        return "timeout"
    if status >= 500:
        return "provider_unavailable"
    if status == 413 or any(hint in message for hint in _CONTEXT_HINTS):
        return "context_exceeded"
    return "invalid_request"


def _status(error: Exception) -> int | None:
    for value in (
        getattr(error, "status_code", None),
        getattr(error, "code", None),
        getattr(getattr(error, "response", None), "status_code", None),
    ):
        if isinstance(value, int) and 400 <= value <= 599:
            return value
    return None


def _retry_after(error: Exception) -> float | None:
    headers = getattr(getattr(error, "response", None), "headers", None) or {}
    try:
        seconds = float(headers.get("retry-after"))
    except (TypeError, ValueError):
        return None
    return seconds if math.isfinite(seconds) and seconds >= 0 else None
