"""The model settings that Java sends with a call (`LlmConfig` in contracts/internal.yaml)."""

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, SecretStr

Purpose = Literal["planner", "coder", "reviewer", "summariser"]


class _Strict(BaseModel):
    # Without hide_input, a validation error would print the API key.
    model_config = ConfigDict(extra="forbid", frozen=True, hide_input_in_errors=True)


class FakeConfig(_Strict):
    provider: Literal["fake"]
    model: str = Field(min_length=1)


class ProviderConfig(_Strict):
    provider: Literal["anthropic", "openai", "gemini"]
    model: str = Field(min_length=1)
    apiKey: SecretStr = Field(min_length=1)


LlmConfig = Annotated[FakeConfig | ProviderConfig, Field(discriminator="provider")]


class LlmSettings(_Strict):
    default: LlmConfig
    planner: LlmConfig | None
    coder: LlmConfig | None
    reviewer: LlmConfig | None

    def for_purpose(self, purpose: Purpose) -> LlmConfig:
        chosen = None if purpose == "summariser" else getattr(self, purpose)
        return chosen or self.default
