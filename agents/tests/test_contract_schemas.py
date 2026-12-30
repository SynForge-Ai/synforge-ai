"""Checks the event, LLM and Passport schemas (C2, C3, C4) and their samples."""

import copy
import json
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator

CONTRACTS = Path(__file__).resolve().parents[2] / "contracts"
RUNS = CONTRACTS / "fixtures" / "runs"
SCHEMAS = {
    path.name.removesuffix(".schema.json"): json.loads(path.read_text(encoding="utf-8"))
    for folder in ("events", "llm")
    for path in (CONTRACTS / folder).glob("*.schema.json")
}


def load(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def is_valid(name: str, value: object) -> bool:
    return Draft202012Validator(SCHEMAS[name]).is_valid(value)


def walk(node: object, path: str = ""):
    yield path, node
    items = node.items() if isinstance(node, dict) else enumerate(node) if isinstance(node, list) else ()
    for key, child in items:
        yield from walk(child, f"{path}/{key}")


EVENTS = {event["type"]: event for event in load(RUNS / "activity-events.sample.json")}


@pytest.mark.parametrize("name", sorted(SCHEMAS))
def test_schema_is_valid_typed_and_matches_its_sample(name: str) -> None:
    schema = SCHEMAS[name]
    Draft202012Validator.check_schema(schema)
    bare = [
        path for path, node in walk(schema)
        if isinstance(node, dict) and node.get("type") == "object"
        and ("properties" not in node
             or (node.get("additionalProperties") is not False and node.get("unevaluatedProperties") is not False))
    ]
    assert bare == []
    assert is_valid(name, load(RUNS / f"{name}.sample.json"))


def test_there_is_a_sample_for_every_event_type() -> None:
    assert list(EVENTS) == SCHEMAS["activity"]["properties"]["type"]["enum"]


@pytest.mark.parametrize("kind", sorted(EVENTS))
def test_event_payload_is_enforced(kind: str) -> None:
    event = EVENTS[kind]
    assert is_valid("activity", event)
    assert not is_valid("activity", {**event, "payload": {}})
    assert not is_valid("activity", {**event, "payload": {**event["payload"], "extra": 1}})
    assert not is_valid("activity", {**event, "extra": 1})


def test_run_events_need_a_run_id() -> None:
    event = {key: value for key, value in EVENTS["file.changed"].items() if key != "runId"}
    assert not is_valid("activity", event)


def test_a_check_that_did_not_run_needs_a_reason() -> None:
    event = copy.deepcopy(EVENTS["check.completed"])
    event["payload"] = {"kind": "secret_scan", "status": "not_run"}
    assert not is_valid("activity", event)
    event["payload"]["notRunReason"] = "Scanner unavailable"
    assert is_valid("activity", event)

    passport = load(RUNS / "passport.sample.json")
    passport["checks"][1]["notRunReason"] = None
    assert not is_valid("passport", passport)


@pytest.mark.parametrize("field", ["request", "checks", "attention", "costMicro", "decision"])
def test_passport_cannot_leave_out_its_contents(field: str) -> None:
    passport = load(RUNS / "passport.sample.json")
    del passport[field]
    assert not is_valid("passport", passport)


def test_passport_labels_need_their_support() -> None:
    passport = load(RUNS / "passport.sample.json")
    for item in ({"statement": "x", "label": "proven"}, {"statement": "x", "label": "not_verified"}):
        assert not is_valid("passport", {**passport, "items": [item]})


def test_passport_accepts_a_human_decision() -> None:
    passport = load(RUNS / "passport.sample.json")
    passport["decision"] = {
        "approvalId": "approval-002", "decision": "approved", "decidedBy": "user-001",
        "decidedAt": "2026-12-27T11:00:00Z", "comment": None,
    }
    assert is_valid("passport", passport)


def test_final_report_test_name_is_optional() -> None:
    report = load(RUNS / "final-report.sample.json")
    del report["criteriaClaims"][0]["testName"]
    assert is_valid("final-report", report)


def test_public_api_samples_fit() -> None:
    api = CONTRACTS / "fixtures" / "api"
    assert all(is_valid("activity", item) for item in load(api / "run-events.json")["items"])
    assert all(is_valid("handoff", item["payload"]) for item in load(api / "collaboration.json")["handoffs"])


@pytest.mark.parametrize(
    ("glob", "valid"),
    [
        ("**/*.sql", True), ("src/db/**", True), ("a..b/c", True), (".env", True),
        ("/etc/**", False), ("../other/**", False), ("src/../db/**", False), ("src/..", False),
        ("src\\db\\**", False), ("", False),
    ],
)
def test_excluded_paths_stay_inside_the_repository(glob: str, valid: bool) -> None:
    draft = copy.deepcopy(load(RUNS / "contract-draft.sample.json"))
    draft["contract"]["excludedPaths"] = [glob]
    assert is_valid("contract-draft", draft) is valid


def test_draft_must_state_excluded_paths_even_if_empty() -> None:
    draft = copy.deepcopy(load(RUNS / "contract-draft.sample.json"))
    draft["contract"]["excludedPaths"] = []
    assert is_valid("contract-draft", draft)
    del draft["contract"]["excludedPaths"]
    assert not is_valid("contract-draft", draft)
