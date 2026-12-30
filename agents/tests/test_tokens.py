import base64
import hashlib
import hmac
import json
from typing import Annotated
from uuid import UUID

import pytest
from fastapi import Depends, FastAPI
from fastapi.testclient import TestClient

from app import errors
from app.tokens import Claims, InvalidToken, require_briefing, require_draft, require_run, verify
from tests.test_internal_contract import is_valid

SHARED = "b" * 32
RUN = "0190a000-0000-7000-8000-000000000001"
# Issued by Java. The same token is checked by AgentTokensTest in the server.
JAVA_TOKEN = (
    "eyJraW5kIjoicnVuIiwiaWQiOiIwMWEyYzY0YS00NTY4LTdjYTQtOGEyZi02ZjE3NDRjNzRmZjIiLCJydW4iOiIwMT"
    "kwYTAwMC0wMDAwLTcwMDAtODAwMC0wMDAwMDAwMDAwMDEiLCJleHAiOjQ5NTIyMjQ4MDB9.D2dBz4xq6aHaZ8E_QDm"
    "PdzawbIhBl9-NathiRVtY8-LkdDU5uPJLmq4T-WO4c3MW32wKc-oftGcFgvlk7Gsk3PZjQ71XElLkg2Ca60GbILXCN"
    "jAhNg0CjB0Xhrie_gnwhiKT7dUGdZkTTKovHakKi8efrTRTK5cMhqk8DU8Bk-dt2VM3loXW.J-9699OzkqpxkpZqcr"
    "zKfWXwxUmtXMi6IyJNPCxke_4"
)


def make(secret: str = SHARED, **changes) -> str:
    """A token as Java makes it, except that nobody could open its sealed part."""
    claims = {"kind": "run", "id": RUN, "run": RUN, "exp": 4_000_000_000, **changes}
    parts = [base64.urlsafe_b64encode(p).rstrip(b"=") for p in (json.dumps(claims).encode(), b"sealed")]
    signed = b".".join(parts)
    mac = hmac.new(secret.encode(), signed, hashlib.sha256).digest()
    return (signed + b"." + base64.urlsafe_b64encode(mac).rstrip(b"=")).decode()


def test_accepts_a_token_from_java() -> None:
    claims = verify(JAVA_TOKEN, SHARED)
    assert (claims.kind, claims.run_id) == ("run", UUID(RUN))


@pytest.mark.parametrize("token", [
    "", ".", "..", "a.b", "a.b.c", "é.é.é", JAVA_TOKEN + "x", "A" + JAVA_TOKEN[1:],
    make("c" * 32), make(exp=1), make(id="x"), make(run="x"), make(exp="soon"),
])
def test_refuses_bad_tokens(token: str) -> None:
    with pytest.raises(InvalidToken):
        verify(token, SHARED)


def test_refuses_everything_without_a_secret() -> None:
    with pytest.raises(InvalidToken):
        verify(make(""), "")


@pytest.fixture
def client(monkeypatch: pytest.MonkeyPatch):
    monkeypatch.setenv("AGENT_SHARED_SECRET", SHARED)
    app = FastAPI()
    errors.install(app)

    @app.post("/runs/{runId}/start")
    def start(claims: Annotated[Claims, Depends(require_run)]) -> str:
        return "ok"

    @app.post("/draft-contract")
    def draft(claims: Annotated[Claims, Depends(require_draft)], apiKey: int) -> str:
        return "ok"

    @app.post("/briefing")
    def briefing(claims: Annotated[Claims, Depends(require_briefing)]) -> str:
        return "ok"

    with TestClient(app) as test_client:
        yield test_client


def post(client: TestClient, path: str, token: str | None):
    return client.post(path, headers={} if token is None else {"Authorization": f"Bearer {token}"})


def test_each_route_takes_only_its_own_kind_of_token(client: TestClient) -> None:
    tokens = {"run": make(), "draft": make(kind="draft", run=None), "briefing": make(kind="briefing", run=None)}
    routes = {f"/runs/{RUN}/start": "run", "/draft-contract?apiKey=1": "draft", "/briefing": "briefing"}
    for path, expected in routes.items():
        for kind, token in tokens.items():
            response = post(client, path, token)
            assert response.status_code == (200 if kind == expected else 401), (path, kind)


def test_refusals_have_the_shape_of_the_contract(client: TestClient) -> None:
    other_run = "/runs/0190a000-0000-7000-8000-000000000009/start"
    for response in (post(client, "/briefing", None), post(client, other_run, make())):
        assert response.status_code == 401
        assert is_valid("Error", response.json())
        assert response.json()["error"]["code"] == "UNAUTHENTICATED"


def test_a_validation_error_does_not_repeat_the_input(client: TestClient) -> None:
    response = post(client, "/draft-contract?apiKey=sk-secret", make(kind="draft", run=None))
    assert response.status_code == 400
    assert is_valid("Error", response.json())
    assert "sk-secret" not in response.text
