import asyncio
import json
import logging

import httpx
import pytest
from langchain_core.messages import AIMessage, HumanMessage, SystemMessage
from pydantic import BaseModel, ConfigDict, ValidationError

from llm.config import FakeConfig, LlmSettings, ProviderConfig
from llm.errors import InvalidModelOutput, LlmError
from llm.fake import FakeChatModel
from llm.gateway import LlmGateway, LlmResponse, create_chat_model

CONFIG = FakeConfig(provider="fake", model="fake")
KEY = "sk-very-secret"


class Answer(BaseModel):
    model_config = ConfigDict(extra="forbid")
    summary: str
    steps: int


class ReadFile(BaseModel):
    """Reads one file."""

    model_config = ConfigDict(extra="forbid")
    path: str


class ApiError(Exception):
    """Shaped like the errors of the provider SDKs."""

    def __init__(self, status: int, message: str = "", headers: dict | None = None):
        super().__init__(f"{message} {KEY}")
        self.status_code = status
        self.response = httpx.Response(status, headers=headers)


class Harness:
    def __init__(self, *replies, **settings):
        self.model = FakeChatModel(replies=list(replies))
        self.waits: list[float] = []
        self.gateway = LlmGateway(model_factory=lambda config: self.model, sleep=self._sleep, **settings)

    async def _sleep(self, seconds: float) -> None:
        self.waits.append(seconds)

    def complete(self, *messages, **options) -> LlmResponse:
        messages = messages or (HumanMessage("Hello"),)
        return asyncio.run(self.gateway.complete(messages, CONFIG, **options))


def tool_call(name: str = "read_file", args: dict | None = None, **message) -> AIMessage:
    call = {"name": name, "args": {"path": "a.py"} if args is None else args, "id": "1"}
    return AIMessage(content="", tool_calls=[call], **message)


VALID = '{"summary": "ok", "steps": 2}'
TOOLS = {"read_file": ReadFile}


def test_returns_plain_text() -> None:
    response = Harness("Hi").complete()

    assert (response.text, response.parsed, response.tool_calls) == ("Hi", None, [])
    assert (response.provider, response.model) == ("fake", "fake")


@pytest.mark.parametrize("text", [VALID, f"```json\n{VALID}\n```", f"  {VALID}\n"])
def test_parses_a_structured_answer(text: str) -> None:
    assert Harness(text).complete(response_schema=Answer).parsed == Answer(summary="ok", steps=2)


def test_the_schema_is_a_system_message_after_those_of_the_caller() -> None:
    harness = Harness(VALID)
    harness.complete(SystemMessage("Rules"), HumanMessage("Go"), response_schema=Answer)

    sent = harness.model.calls[0]
    assert [m.type for m in sent] == ["system", "system", "human"]
    assert sent[0].content == "Rules" and '"steps"' in sent[1].content


@pytest.mark.parametrize("bad", [
    "not json", '{"summary": "ok"}', '{"summary": "ok", "steps": 2, "extra": 1}', "", f"Sure! {VALID}",
])
def test_one_repair_can_fix_an_invalid_answer(bad: str) -> None:
    harness = Harness(bad, VALID)

    assert harness.complete(response_schema=Answer).parsed == Answer(summary="ok", steps=2)
    assert len(harness.model.calls) == 2
    assert "could not be used" in harness.model.calls[1][-1].content


def test_fails_after_exactly_one_repair() -> None:
    harness = Harness("bad", "still bad", VALID)

    with pytest.raises(InvalidModelOutput):
        harness.complete(response_schema=Answer)
    assert len(harness.model.calls) == 2


def test_returns_validated_tool_calls() -> None:
    harness = Harness(tool_call())
    response = harness.complete(tools=TOOLS, response_schema=Answer)

    assert [(c.id, c.name, c.args) for c in response.tool_calls] == [("1", "read_file", ReadFile(path="a.py"))]
    assert response.parsed is None
    definition = harness.model.bound_tools[0]["function"]
    assert (definition["name"], definition["description"]) == ("read_file", "Reads one file.")


@pytest.mark.parametrize("bad", [
    tool_call("merge"),
    tool_call(args={"path": "a", "extra": 1}),
    tool_call(args={}),
    tool_call(response_metadata={"finish_reason": "length"}),
    tool_call(response_metadata={"stop_reason": "max_tokens"}),
    AIMessage(content="", invalid_tool_calls=[{"name": "read_file", "args": '{"pa', "id": "1", "error": "x"}]),
])
def test_unusable_tool_calls_never_reach_the_caller(bad: AIMessage) -> None:
    with pytest.raises(InvalidModelOutput):
        Harness(bad, bad).complete(tools=TOOLS)
    repaired = Harness(bad, tool_call())
    assert repaired.complete(tools=TOOLS).tool_calls[0].args == ReadFile(path="a.py")
    # Providers refuse a history with a tool call that has no result.
    assert not any(getattr(m, "tool_calls", None) for m in repaired.model.calls[1])


def test_one_bad_tool_call_rejects_the_whole_answer() -> None:
    calls = [{"name": n, "args": {"path": "a"}, "id": n} for n in ("read_file", "merge")]
    both = AIMessage(content="", tool_calls=calls)
    with pytest.raises(InvalidModelOutput):
        Harness(both, both).complete(tools=TOOLS)


def test_tool_schemas_must_forbid_unknown_arguments() -> None:
    class Loose(BaseModel):
        path: str

    with pytest.raises(ValueError, match="Loose"):
        Harness().complete(tools={"read_file": Loose})


@pytest.mark.parametrize("error, category", [
    (ApiError(429), "rate_limited"),
    (ApiError(500), "provider_unavailable"),
    (ApiError(529), "provider_unavailable"),
    (httpx.ReadTimeout("x"), "timeout"),
    (httpx.ConnectError("x"), "provider_unavailable"),
])
def test_retries_temporary_errors_then_gives_up(error: Exception, category: str) -> None:
    recovering = Harness(error, error, "Hi")
    assert recovering.complete().text == "Hi"
    assert 0.5 <= recovering.waits[0] <= 1 and 1 <= recovering.waits[1] <= 2

    failing = Harness(error, error, error, "Hi")
    with pytest.raises(LlmError) as raised:
        failing.complete()
    assert raised.value.category == category
    assert len(failing.model.calls) == 3


@pytest.mark.parametrize("error, category", [
    (ApiError(401), "auth_invalid"),
    (ApiError(403), "auth_invalid"),
    (ApiError(400), "invalid_request"),
    (ApiError(400, "maximum context length is 8192 tokens"), "context_exceeded"),
])
def test_does_not_retry_permanent_errors(error: Exception, category: str) -> None:
    harness = Harness(error, "Hi")
    with pytest.raises(LlmError) as raised:
        harness.complete()
    assert raised.value.category == category
    assert len(harness.model.calls) == 1


def test_a_content_filter_is_not_repaired() -> None:
    harness = Harness(AIMessage(content="", response_metadata={"finish_reason": "content_filter"}), "Hi")
    with pytest.raises(LlmError) as raised:
        harness.complete()
    assert raised.value.category == "content_filtered"
    assert len(harness.model.calls) == 1


def test_follows_retry_after_unless_it_is_too_long() -> None:
    short = Harness(ApiError(429, headers={"retry-after": "7"}), "Hi")
    short.complete()
    assert short.waits == [7]

    long = Harness(ApiError(429, headers={"retry-after": "3600"}), "Hi")
    with pytest.raises(LlmError):
        long.complete()
    assert long.waits == []


def test_stops_a_slow_model() -> None:
    class Slow(FakeChatModel):
        async def _agenerate(self, *args, **kwargs):
            await asyncio.sleep(30)

    gateway = LlmGateway(timeout_seconds=0.05, max_retries=0, model_factory=lambda config: Slow())
    with pytest.raises(LlmError) as raised:
        asyncio.run(gateway.complete([HumanMessage("Hi")], CONFIG))
    assert raised.value.category == "timeout"


def test_a_bug_is_neither_hidden_nor_retried() -> None:
    harness = Harness(KeyError("bug"), "Hi")
    with pytest.raises(KeyError):
        harness.complete()
    assert len(harness.model.calls) == 1


def test_adds_up_the_tokens_of_a_repair() -> None:
    def reply(text: str) -> AIMessage:
        return AIMessage(text, usage_metadata={"input_tokens": 10, "output_tokens": 3, "total_tokens": 13})

    response = Harness(reply("bad"), reply(VALID)).complete(response_schema=Answer)
    assert (response.input_tokens, response.output_tokens) == (20, 6)
    unknown = Harness(reply("bad"), VALID).complete(response_schema=Answer)
    assert (unknown.input_tokens, unknown.output_tokens) == (None, None)


def test_the_api_key_stays_out_of_errors_and_logs(caplog: pytest.LogCaptureFixture) -> None:
    caplog.set_level(logging.DEBUG)
    with pytest.raises(LlmError) as raised:
        Harness(ApiError(500), ApiError(500), ApiError(500)).complete()

    error: BaseException | None = raised.value
    while error is not None:
        assert KEY not in str(error)
        error = error.__cause__ or error.__context__
    assert KEY not in caplog.text

    config = ProviderConfig(provider="openai", model="m", apiKey=KEY)
    assert KEY not in repr(config) + config.model_dump_json()
    with pytest.raises(ValidationError) as invalid:
        LlmSettings.model_validate({"default": {"provider": "openai", "apiKey": KEY}})
    assert KEY not in str(invalid.value)


def test_settings_choose_a_model_per_purpose() -> None:
    settings = LlmSettings.model_validate_json(json.dumps({
        "default": {"provider": "fake", "model": "a"}, "planner": None,
        "coder": {"provider": "fake", "model": "b"}, "reviewer": None,
    }))
    assert [settings.for_purpose(p).model for p in ("planner", "coder", "reviewer", "summariser")] == list("abaa")


def test_only_the_fake_provider_exists_yet() -> None:
    assert isinstance(create_chat_model(CONFIG), FakeChatModel)
    with pytest.raises(NotImplementedError):
        create_chat_model(ProviderConfig(provider="openai", model="m", apiKey=KEY))


def test_reads_its_limits_from_the_environment(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("LLM_TIMEOUT_SECONDS", "5")
    monkeypatch.setenv("LLM_MAX_RETRIES", "0")
    gateway = LlmGateway.from_env()
    assert (gateway.timeout_seconds, gateway.max_retries) == (5, 0)
