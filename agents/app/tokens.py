"""Checks the bearer tokens that Java issues (contracts/internal.yaml, D-18).

A token is `claims.sealed.mac`. Python can check the claims, but the sealed part (workspace, job and fence) is
encrypted with a key that only Java has. So Python can neither read it nor create a token that Java accepts.
The format is written by `AgentTokens` in the server's `agentclient` package.
"""

import base64
import binascii
import hashlib
import hmac
import json
import os
import time
from dataclasses import dataclass
from typing import Annotated, Literal
from uuid import UUID

from fastapi import Header

Kind = Literal["run", "draft", "briefing"]


class InvalidToken(Exception):
    """Does not say why, because the caller could be anyone."""


@dataclass(frozen=True)
class Claims:
    kind: Kind
    token_id: UUID
    run_id: UUID | None


def verify(token: str, secret: str, now: float | None = None) -> Claims:
    if not secret:
        raise InvalidToken
    try:
        signed, mac = token.rsplit(".", 1)
        claims_part, _ = signed.split(".")
        expected = hmac.new(secret.encode(), signed.encode("ascii"), hashlib.sha256).digest()
        if not hmac.compare_digest(expected, _decode(mac)):
            raise InvalidToken
        claims = json.loads(_decode(claims_part))
        if claims["exp"] <= (time.time() if now is None else now):
            raise InvalidToken
        run = claims.get("run")
        return Claims(claims["kind"], UUID(claims["id"]), UUID(run) if run else None)
    except (ValueError, KeyError, TypeError, binascii.Error):
        raise InvalidToken from None


def _decode(value: str) -> bytes:
    return base64.b64decode(value + "=" * (-len(value) % 4), altchars=b"-_", validate=True)


def _authenticate(authorization: str | None) -> Claims:
    scheme, _, token = (authorization or "").partition(" ")
    if scheme.lower() != "bearer":
        raise InvalidToken
    return verify(token, os.environ.get("AGENT_SHARED_SECRET", ""))


def require_run(runId: UUID, authorization: Annotated[str | None, Header()] = None) -> Claims:
    """Dependency for /runs/{runId}/*: the token must belong to this run."""
    claims = _authenticate(authorization)
    if claims.kind != "run" or claims.run_id != runId:
        raise InvalidToken
    return claims


def require_draft(authorization: Annotated[str | None, Header()] = None) -> Claims:
    return _require_service("draft", authorization)


def require_briefing(authorization: Annotated[str | None, Header()] = None) -> Claims:
    return _require_service("briefing", authorization)


def _require_service(kind: Kind, authorization: str | None) -> Claims:
    claims = _authenticate(authorization)
    if claims.kind != kind:
        raise InvalidToken
    return claims
