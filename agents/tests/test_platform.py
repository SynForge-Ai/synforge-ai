import asyncio
import json
import logging

import httpx
import pytest

from app.platform import (
    ApprovalRequired, Halted, PlatformClient, PlatformError, Reserved, ReserveRequest, SettleRequest,
)
from tests.test_internal_contract import SPEC, is_valid

ID = "0190a000-0000-7000-8000-000000000001"
TOKEN = "secret-run-token"
RESERVE = ReserveRequest(
    employeeId=ID, purpose="coder", model="fake", estimatedInputTokens=10, maxOutputTokens=5, appliedGuidanceIds=[ID]
)
SETTLE = SettleRequest(
    reservationId=ID, model="fake", inputTokens=9, outputTokens=4, providerRequestId=None, promptVersion="v1"
)
RESERVED = {"result": "reserved", "reservationId": ID, "reservedMicroUsd": 5, "guidance": []}
ERROR = {"error": {"code": "DUPLICATE", "message": "x", "details": [], "requestId": "1"}}


class Platform:
    """Plays Java. Each answer is a status with a body, or an exception."""

    def __init__(self, *answers):
        self.answers = list(answers)
        self.requests: list[httpx.Request] = []

    def _handle(self, request: httpx.Request) -> httpx.Response:
        self.requests.append(request)
        answer = self.answers.pop(0)
        if isinstance(answer, Exception):
            raise answer
        status, body = answer
        return httpx.Response(status) if body is None else httpx.Response(status, json=body)

    def call(self, action):
        async def no_wait(seconds: float) -> None:
            pass

        async def run():
            transport = httpx.MockTransport(self._handle)
            async with PlatformClient(
                TOKEN, base_url="http://java/internal", transport=transport, sleep=no_wait
            ) as client:
                return await action(client)

        return asyncio.run(run())


def test_reserves_as_the_contract_says() -> None:
    platform = Platform((200, RESERVED))
    result = platform.call(lambda c: c.reserve(RESERVE, "key-1"))

    assert result == Reserved(result="reserved", reservationId=ID, reservedMicroUsd=5, guidance=[])
    request = platform.requests[0]
    assert str(request.url) == "http://java/internal/budget/reserve"
    assert request.headers["Authorization"] == f"Bearer {TOKEN}"
    assert request.headers["Idempotency-Key"] == "key-1"
    assert is_valid("ReserveRequest", json.loads(request.content))


@pytest.mark.parametrize("body, expected", [
    ({"result": "approval_required", "approvalId": ID}, ApprovalRequired),
    ({"result": "halted", "action": "pause"}, Halted),
    ({"result": "halted", "action": "cancel"}, Halted),
    ({**RESERVED, "guidance": [{"messageId": ID, "body": "Keep it small"}]}, Reserved),
])
def test_understands_every_decision(body: dict, expected: type) -> None:
    assert is_valid("ReserveResponse", body)
    result = Platform((200, body)).call(lambda c: c.reserve(RESERVE, "k"))
    assert type(result) is expected
    assert result.model_dump(mode="json") == body


def test_settles_and_reports_events() -> None:
    platform = Platform((200, {"costMicroUsd": 7}), (204, None))
    event = SPEC["paths"]["/internal/events"]["post"]["requestBody"]["content"]["application/json"]["example"]

    async def both(client: PlatformClient) -> int:
        cost = await client.settle(SETTLE, "k1")
        await client.report_event(event, "k2")
        return cost

    assert platform.call(both) == 7
    assert [r.url.path for r in platform.requests] == ["/internal/budget/settle", "/internal/events"]
    assert is_valid("SettleRequest", json.loads(platform.requests[0].content))


def test_repeats_a_failed_call_with_the_same_key() -> None:
    platform = Platform(httpx.ConnectError("x"), (500, None), (200, RESERVED))
    platform.call(lambda c: c.reserve(RESERVE, "k"))

    assert [r.headers["Idempotency-Key"] for r in platform.requests] == ["k"] * 3
    assert len({r.content for r in platform.requests}) == 1


def test_gives_up_after_three_attempts() -> None:
    platform = Platform(*[(503, None)] * 4)
    with pytest.raises(PlatformError):
        platform.call(lambda c: c.reserve(RESERVE, "k"))
    assert len(platform.requests) == 3


def test_does_not_repeat_a_refusal() -> None:
    platform = Platform((409, ERROR), (200, RESERVED))
    with pytest.raises(PlatformError) as raised:
        platform.call(lambda c: c.reserve(RESERVE, "k"))
    assert (raised.value.status, raised.value.code) == (409, "DUPLICATE")
    assert len(platform.requests) == 1


@pytest.mark.parametrize("body", [{}, {"result": "ok"}, {**RESERVED, "extra": 1}, {"result": "halted", "action": "x"}])
def test_never_takes_an_unknown_answer_for_permission(body: dict) -> None:
    with pytest.raises(PlatformError):
        Platform((200, body)).call(lambda c: c.reserve(RESERVE, "k"))


def test_the_token_stays_out_of_errors_and_logs(caplog: pytest.LogCaptureFixture) -> None:
    caplog.set_level(logging.DEBUG)
    with pytest.raises(PlatformError) as raised:
        Platform(*[httpx.ConnectError(TOKEN)] * 3).call(lambda c: c.reserve(RESERVE, "k"))
    assert TOKEN not in str(raised.value) + caplog.text

