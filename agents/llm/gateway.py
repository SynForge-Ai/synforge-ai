"""Calls a model with a timeout, limited retries, validation and one repair (Reference sections 9.4 and 9.9).

Not here yet: budget and redaction (P2-03), real providers and capability checks (P2-04). Until then only the
fake provider works, so nothing leaves this service.
"""

import asyncio
import json
import logging
import os
import random
import re
from collections.abc import Awaitable, Callable, Mapping, Sequence
from dataclasses import dataclass, field
from typing import Any

from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, SystemMessage
from pydantic import BaseModel, ValidationError

from llm.config import FakeConfig, ProviderConfig
from llm.errors import InvalidModelOutput, LlmError, normalise
from llm.fake import FakeChatModel

log = logging.getLogger(__name__)

MAX_WAIT_SECONDS = 30.0
_TRUNCATED = {"length", "max_tokens", "model_context_window_exceeded"}
_FILTERED = {"content_filter", "refusal", "safety", "prohibited_content", "blocklist", "recitation", "spii"}
_FENCED = re.compile(r"\A```(?:json)?\s*\n(.*)\n```\Z", re.DOTALL | re.IGNORECASE)


@dataclass(frozen=True)
class ToolCall:
    id: str | None
    name: str
    args: BaseModel


@dataclass(frozen=True)
class LlmResponse:
    """`parsed` is set when a response schema was given and the model did not call tools.

    The token counts include retries of an unusable answer. They are None if the provider did not report them.
    """

    text: str
    parsed: BaseModel | None
    tool_calls: list[ToolCall]
    provider: str
    model: str
    input_tokens: int | None
    output_tokens: int | None
    provider_request_id: str | None


@dataclass
class _Usage:
    input: int | None = 0
    output: int | None = 0

    def add(self, message: AIMessage) -> None:
        usage = message.usage_metadata
        self.input = None if usage is None or self.input is None else self.input + usage["input_tokens"]
        self.output = None if usage is None or self.output is None else self.output + usage["output_tokens"]


class _Unusable(Exception):
    """The message goes back to the model, so it says what is wrong without quoting the answer."""


def create_chat_model(config: FakeConfig | ProviderConfig) -> BaseChatModel:
    if isinstance(config, FakeConfig):
        return FakeChatModel()
    raise NotImplementedError(f"Provider {config.provider} is not supported yet (P2-04)")


@dataclass
class LlmGateway:
    timeout_seconds: float = 120
    max_retries: int = 2
    model_factory: Callable[[FakeConfig | ProviderConfig], BaseChatModel] = create_chat_model
    sleep: Callable[[float], Awaitable[None]] = field(default=asyncio.sleep, repr=False)

    def __post_init__(self) -> None:
        if not self.timeout_seconds > 0 or self.max_retries < 0:
            raise ValueError("The timeout must be above 0 and the number of retries not negative")

    @classmethod
    def from_env(cls) -> "LlmGateway":
        return cls(
            timeout_seconds=float(os.environ.get("LLM_TIMEOUT_SECONDS") or 120),
            max_retries=int(os.environ.get("LLM_MAX_RETRIES") or 2),
        )

    async def complete(
        self,
        messages: Sequence[BaseMessage],
        config: FakeConfig | ProviderConfig,
        *,
        tools: Mapping[str, type[BaseModel]] | None = None,
        response_schema: type[BaseModel] | None = None,
    ) -> LlmResponse:
        """Return a validated answer.

        `tools` maps each allowed tool name to the schema of its arguments. The caller runs the tools.

        Raises LlmError if the provider fails, and InvalidModelOutput if the answer is unusable twice.
        """
        tools = tools or {}
        for schema in tools.values():
            if schema.model_config.get("extra") != "forbid":
                raise ValueError(f"{schema.__name__} must forbid unknown arguments")

        model = self.model_factory(config)
        if tools:
            model = model.bind_tools([_tool_definition(name, schema) for name, schema in tools.items()])
        prompt = _with_schema(messages, response_schema)
        usage = _Usage()

        answer = await self._call(model, prompt)
        usage.add(answer)
        try:
            parsed, calls = _validate(answer, tools, response_schema)
        except _Unusable as first:
            log.info("Asking the model to repair an unusable answer")
            answer = await self._call(model, [*prompt, *_repair(answer, str(first))])
            usage.add(answer)
            try:
                parsed, calls = _validate(answer, tools, response_schema)
            except _Unusable as second:
                raise InvalidModelOutput(str(second)) from None

        return LlmResponse(
            text=answer.text,
            parsed=parsed,
            tool_calls=calls,
            provider=config.provider,
            model=config.model,
            input_tokens=usage.input,
            output_tokens=usage.output,
            provider_request_id=answer.response_metadata.get("id") or None,
        )

    async def _call(self, model: Any, messages: list[BaseMessage]) -> AIMessage:
        attempt = 0
        while True:
            try:
                async with asyncio.timeout(self.timeout_seconds):
                    return await model.ainvoke(messages)
            except Exception as error:
                failure = normalise(error)
                if failure is None:
                    raise
            # Raised outside the except block, so the provider's message is not attached to it.
            wait = _wait_seconds(attempt, failure.retry_after)
            if not failure.retryable or attempt >= self.max_retries or wait is None:
                raise failure
            attempt += 1
            log.warning("Model call failed: %s. Retry %d of %d", failure, attempt, self.max_retries)
            await self.sleep(wait)


def _wait_seconds(attempt: int, retry_after: float | None) -> float | None:
    """None if the provider asks for a longer wait than is reasonable inside one call."""
    if retry_after is not None:
        return retry_after if retry_after <= MAX_WAIT_SECONDS else None
    return min(2.0**attempt, MAX_WAIT_SECONDS) * random.uniform(0.5, 1)


def _tool_definition(name: str, schema: type[BaseModel]) -> dict[str, Any]:
    parameters = schema.model_json_schema()
    return {
        "type": "function",
        "function": {"name": name, "description": parameters.pop("description", ""), "parameters": parameters},
    }


def _with_schema(messages: Sequence[BaseMessage], schema: type[BaseModel] | None) -> list[BaseMessage]:
    if schema is None:
        return list(messages)
    rule = SystemMessage(
        "When you give your final answer, reply with one JSON object and nothing else. "
        "It must match this JSON Schema:\n" + json.dumps(schema.model_json_schema())
    )
    # After the caller's system messages: some providers accept those only at the start.
    index = next((i for i, m in enumerate(messages) if not isinstance(m, SystemMessage)), len(messages))
    return [*messages[:index], rule, *messages[index:]]


def _validate(
    answer: AIMessage, tools: Mapping[str, type[BaseModel]], schema: type[BaseModel] | None
) -> tuple[BaseModel | None, list[ToolCall]]:
    metadata = answer.response_metadata
    reason = str(metadata.get("finish_reason") or metadata.get("stop_reason") or "").lower()
    if reason in _FILTERED:
        raise LlmError("content_filtered")
    if reason in _TRUNCATED:
        # Checked first: a cut-off tool call must never run, even if it happens to parse.
        raise _Unusable("The answer was cut off because it was too long. Give a shorter answer.")
    if answer.invalid_tool_calls:
        raise _Unusable("The arguments of a tool call were not valid JSON.")
    if answer.tool_calls:
        return None, [_tool_call(call, tools) for call in answer.tool_calls]
    if schema is None:
        if not answer.text.strip():
            raise _Unusable("The answer was empty.")
        return None, []
    text = answer.text.strip()
    fenced = _FENCED.match(text)
    try:
        return schema.model_validate_json(fenced.group(1) if fenced else text), []
    except ValidationError as error:
        raise _Unusable("The answer does not match the JSON Schema. " + _describe(error)) from None


def _tool_call(call: Mapping[str, Any], tools: Mapping[str, type[BaseModel]]) -> ToolCall:
    schema = tools.get(call["name"])
    if schema is None:
        raise _Unusable("A tool was called that does not exist. Available tools: " + (", ".join(tools) or "none"))
    try:
        # As JSON, so that strict schemas treat it like any other JSON input.
        args = schema.model_validate_json(json.dumps(call["args"]))
    except ValidationError as error:
        raise _Unusable(f"The arguments of {call['name']} are invalid. " + _describe(error)) from None
    return ToolCall(id=call.get("id"), name=call["name"], args=args)


def _describe(error: ValidationError) -> str:
    problems = error.errors(include_url=False, include_input=False, include_context=False)
    return "; ".join(f"{'.'.join(map(str, p['loc'])) or 'answer'}: {p['msg']}" for p in problems[:10])


def _repair(answer: AIMessage, problem: str) -> list[BaseMessage]:
    # As plain text: providers reject a tool call in the history that has no result.
    content = answer.text
    calls = [*answer.tool_calls, *answer.invalid_tool_calls]
    if calls:
        content += "\n" + json.dumps([{"tool": c["name"], "args": c["args"]} for c in calls])
    return [
        AIMessage(content.strip() or "(empty)"),
        HumanMessage(f"Your last answer could not be used, and nothing was run. {problem} Answer again."),
    ]
