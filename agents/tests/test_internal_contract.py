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


def test_routes_are_exactly_those_in_the_workplan() -> None:
    assert set(SPEC["paths"]) == {
        "/draft-contract", "/briefing", "/runs/{runId}/start", "/runs/{runId}/resume",
        "/internal/budget/reserve", "/internal/budget/settle", "/internal/tools", "/internal/events",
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
    assert len(media) == 12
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
        if path.startswith("/internal/"):
            assert {"$ref": "#/components/parameters/IdempotencyKey"} in item["post"]["parameters"], path
