"""Client for the Java platform's /internal API (contracts/internal.yaml).

Covers budget and events. Tools, checkpoints and failover follow with their Java side in Phase 3.
"""

import asyncio
import logging
import os
from collections.abc import Awaitable, Callable
from typing import Annotated, Any, Literal
from uuid import UUID

import httpx
from pydantic import BaseModel, ConfigDict, Field, TypeAdapter, ValidationError

from llm.config import Purpose

log = logging.getLogger(__name__)

_ATTEMPTS = 3
_Text = Annotated[str, Field(min_length=1)]


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)


class ReserveRequest(_Strict):
    employeeId: UUID | None
    purpose: Purpose
    model: _Text
    estimatedInputTokens: int = Field(ge=0)
    maxOutputTokens: int = Field(ge=1)
    appliedGuidanceIds: list[UUID]


class Guidance(_Strict):
    messageId: UUID
    body: _Text


class Reserved(_Strict):
    result: Literal["reserved"]
    reservationId: UUID
    reservedMicroUsd: int = Field(ge=0)
    guidance: list[Guidance]


class ApprovalRequired(_Strict):
    result: Literal["approval_required"]
    approvalId: UUID


class Halted(_Strict):
    result: Literal["halted"]
    action: Literal["pause", "cancel"]


ReserveResponse = Reserved | ApprovalRequired | Halted


class SettleRequest(_Strict):
    reservationId: UUID
    model: _Text
    inputTokens: int = Field(ge=0)
    outputTokens: int = Field(ge=0)
    providerRequestId: str | None
    promptVersion: _Text


class _SettleResponse(_Strict):
    costMicroUsd: int = Field(ge=0)


class PlatformError(Exception):
    """`code` is null when the platform could not be reached or gave an unexpected answer."""

    def __init__(self, status: int | None, code: str | None):
        super().__init__(f"Platform call failed: {code or 'unavailable'} (HTTP {status})")
        self.status = status
        self.code = code


class PlatformClient:
    """Use one per run or service call. It holds the token in memory only.

    An idempotency key must come from the graph node, so that a node that runs again sends the same key. After a
    wait (`halted` or `approval_required`) use a new key: the old one keeps returning the old answer.
    """

    def __init__(
        self,
        token: str,
        *,
        base_url: str | None = None,
        transport: httpx.AsyncBaseTransport | None = None,
        sleep: Callable[[float], Awaitable[None]] = asyncio.sleep,
    ):
        self._sleep = sleep
        self._http = httpx.AsyncClient(
            base_url=base_url or os.environ["PLATFORM_INTERNAL_URL"],
            headers={"Authorization": f"Bearer {token}"},
            timeout=30,
            transport=transport,
            trust_env=False,  # an HTTP proxy from the environment must never see the token
        )

    async def __aenter__(self) -> "PlatformClient":
        return self

    async def __aexit__(self, *exc: object) -> None:
        await self._http.aclose()

    async def reserve(self, request: ReserveRequest, key: str) -> ReserveResponse:
        response = await self._post("/budget/reserve", request.model_dump(mode="json"), key)
        return _parse(ReserveResponse, response)

    async def settle(self, request: SettleRequest, key: str) -> int:
        """Returns the cost in micro-USD, which Java calculates."""
        response = await self._post("/budget/settle", request.model_dump(mode="json"), key)
        return _parse(_SettleResponse, response).costMicroUsd

    async def report_event(self, event: dict[str, Any], key: str) -> None:
        """`event` is an `AgentEvent` of the contract. Java checks it."""
        await self._post("/events", event, key)

    async def _post(self, path: str, body: dict[str, Any], key: str) -> httpx.Response:
        # Repeating is safe: the platform answers a repeated key without acting twice.
        for attempt in range(1, _ATTEMPTS + 1):
            try:
                response = await self._http.post(path, json=body, headers={"Idempotency-Key": key})
            except httpx.TransportError as error:
                failure = PlatformError(None, None)
                log.warning("%s failed: %s", path, type(error).__name__)
            else:
                if response.is_success:
                    return response
                failure = PlatformError(response.status_code, _error_code(response))
                if response.status_code < 500:
                    raise failure
                log.warning("%s failed: HTTP %d", path, response.status_code)
            if attempt < _ATTEMPTS:
                await self._sleep(0.5 * attempt)
        raise failure


def _parse(expected: Any, response: httpx.Response) -> Any:
    try:
        return TypeAdapter(expected).validate_json(response.content)
    except ValidationError:
        raise PlatformError(response.status_code, None) from None


def _error_code(response: httpx.Response) -> str | None:
    try:
        code = response.json()["error"]["code"]
    except (ValueError, KeyError, TypeError):
        return None
    return code if isinstance(code, str) else None
