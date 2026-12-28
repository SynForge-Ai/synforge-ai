"""Checks contracts/internal.yaml (C10): fully typed, and its examples validate."""

import json
from pathlib import Path

import pytest
import yaml
from jsonschema import Draft202012Validator
from referencing import Registry, Resource
from referencing.jsonschema import DRAFT202012

CONTRACTS = Path(__file__).resolve().parents[2] / "contracts"
BASE = "https://contracts.test/"
SPEC = yaml.safe_load((CONTRACTS / "internal.yaml").read_text(encoding="utf-8"))


def _load(path: Path) -> dict:
    schema = json.loads(path.read_text(encoding="utf-8"))
    schema.pop("$id", None)  # resolve by file location, as internal.yaml refers to it
    return schema


REGISTRY = Registry().with_resources(
    [(BASE + "internal.yaml", Resource(SPEC, DRAFT202012))]
    + [
        (f"{BASE}llm/{path.name}", Resource(_load(path), DRAFT202012))
        for path in (CONTRACTS / "llm").glob("*.schema.json")
    ]
)
ID = "0190a000-0000-7000-8000-000000000001"
FAKE = {"provider": "fake", "model": "fake"}
LLM = {"default": FAKE, "planner": None, "coder": None, "reviewer": None}


def is_valid(name: str, value: object) -> bool:
    ref = {"$ref": f"{BASE}internal.yaml#/components/schemas/{name}"}
    return Draft202012Validator(ref, registry=REGISTRY).is_valid(value)


def fixture(name: str) -> dict:
    path = CONTRACTS / "fixtures" / "runs" / f"{name}.sample.json"
    return json.loads(path.read_text(encoding="utf-8"))


def walk(node: object, path: str = ""):
    yield path, node
    items = node.items() if isinstance(node, dict) else enumerate(node) if isinstance(node, list) else ()
    for key, child in items:
        yield from walk(child, f"{path}/{key}")


def test_routes_are_exactly_those_in_the_reference() -> None:
    assert set(SPEC["paths"]) == {
        "/draft-contract", "/briefing", "/runs/{runId}/start", "/runs/{runId}/resume",
        "/internal/budget/reserve", "/internal/budget/settle", "/internal/tools", "/internal/events",
        "/internal/checkpoints", "/internal/checkpoints/latest", "/internal/llm/failover",
    }


def test_no_bare_objects() -> None:
    bare = [
        path for path, node in walk(SPEC["components"]["schemas"])
        if isinstance(node, dict) and node.get("type") == "object"
        and ("properties" not in node or node.get("additionalProperties") is not False)
    ]
    assert bare == []


def test_all_references_resolve() -> None:
    resolver = REGISTRY.resolver(BASE + "internal.yaml")
    refs = [node["$ref"] for _, node in walk(SPEC) if isinstance(node, dict) and "$ref" in node]
    assert refs
    for ref in refs:
        resolver.lookup(ref)


def test_examples_validate() -> None:
    media = [node for _, node in walk(SPEC["paths"]) if isinstance(node, dict) and "example" in node]
    assert len(media) == 17
    for item in media:
        name = item["schema"]["$ref"].rsplit("/", 1)[-1]
        assert is_valid(name, item["example"]), name


def test_existing_fixtures_fit() -> None:
    contract = fixture("contract-draft")["contract"]
    project = {
        "baseCommitSha": "a1b2c3d4", "briefing": None, "commands": {"build": None, "test": None},
        "rules": [], "limitations": [], "files": [],
    }
    assert is_valid("DraftContractResponse", {
        "result": "drafted", "contract": contract,
        "participants": [{"employeeId": ID, "duty": "lead"}],
    })
    assert is_valid("StartRunRequest", {
        "taskId": ID, "contract": {"version": 1, "content": contract}, "project": project,
        "participants": [{"employeeId": ID, "duty": "lead", "role": fixture("role-definition")}],
        "llm": LLM,
    })
    assert is_valid("ToolCall", {"tool": "report_done", "args": fixture("final-report")})
    assert is_valid("AgentEvent", {
        "type": "handoff.created", "employeeId": ID, "stage": "test", "payload": fixture("handoff"),
    })


@pytest.mark.parametrize("call", [
    {"tool": "merge", "args": {}},
    {"tool": "git_push", "args": {}},
    {"tool": "read_file", "args": {"path": "a", "extra": 1}},
    {"tool": "run_command", "args": {"command": "x", "timeoutSeconds": 601}},
    {"tool": "git_diff", "args": {"path": "a"}},
])
def test_unsafe_or_unknown_tool_calls_are_rejected(call: dict) -> None:
    assert not is_valid("ToolCall", call)


def test_python_cannot_report_checks_or_passports() -> None:
    for event in ("check.completed", "passport.issued", "task.state_changed"):
        assert not is_valid("AgentEvent", {"type": event, "employeeId": ID, "stage": "test", "payload": {}})


def test_python_to_java_calls_need_an_idempotency_key() -> None:
    for path, item in SPEC["paths"].items():
        if path.startswith("/internal/") and "post" in item:
            assert {"$ref": "#/components/parameters/IdempotencyKey"} in item["post"]["parameters"], path


def test_only_real_providers_carry_an_api_key() -> None:
    assert is_valid("LlmConfig", FAKE)
    assert is_valid("LlmConfig", {"provider": "openai", "model": "m", "apiKey": "k"})
    assert not is_valid("LlmConfig", {"provider": "openai", "model": "m"})
    assert not is_valid("LlmConfig", {**FAKE, "apiKey": "k"})
    assert not is_valid("LlmConfig", {"provider": "other", "model": "m", "apiKey": "k"})


def test_every_call_that_uses_a_model_needs_llm_settings() -> None:
    for name in ("DraftContractRequest", "BriefingRequest", "StartRunRequest"):
        assert "llm" in SPEC["components"]["schemas"][name]["required"], name
    assert is_valid("ResumeRunRequest", {"reason": "recovery", "llm": LLM})
    assert not is_valid("ResumeRunRequest", {"reason": "recovery"})


@pytest.mark.parametrize("extra", [
    {"apiKey": "k"}, {"verified": True}, {"checks": {"test": "passed"}}, {"modifiedFiles": []}, {"fence": 1},
])
def test_a_checkpoint_cannot_hold_keys_or_facts_that_java_sets(extra: dict) -> None:
    media = SPEC["paths"]["/internal/checkpoints"]["post"]["requestBody"]["content"]["application/json"]
    assert is_valid("SaveCheckpointRequest", media["example"])
    assert not is_valid("SaveCheckpointRequest", {**media["example"], **extra})


def test_failover_switches_or_pauses() -> None:
    assert is_valid("FailoverResponse", {"result": "switched", "config": FAKE})
    assert is_valid("FailoverResponse", {"result": "paused", "reason": "BYOK_KEY_INVALID"})
    assert not is_valid("FailoverResponse", {"result": "paused", "reason": "BYOK_KEY_INVALID", "config": FAKE})
    request = {"purpose": "coder", "fromProvider": "openai", "fromModel": "m", "httpStatus": None}
    assert is_valid("FailoverRequest", {**request, "errorCategory": "timeout"})
    assert not is_valid("FailoverRequest", {**request, "errorCategory": "content_filtered"})
