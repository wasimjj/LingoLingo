"""Provider-neutral LLM interface. Feature code depends only on this module."""
from __future__ import annotations

from abc import ABC, abstractmethod
from collections.abc import AsyncIterator
from dataclasses import dataclass, field
from enum import Enum
from typing import Literal


class Tier(str, Enum):
    DEFAULT = "default"  # everyday tutoring turns, summaries
    STRONG = "strong"    # complex reasoning, content drafting, advanced tutoring


@dataclass(frozen=True)
class ChatMessage:
    role: Literal["user", "assistant"]
    content: str


@dataclass(frozen=True)
class ChatRequest:
    system: str
    messages: list[ChatMessage]
    max_tokens: int = 1024
    tier: Tier = Tier.DEFAULT


@dataclass
class ChatResult:
    text: str
    provider: str
    model: str
    input_tokens: int = 0
    cached_input_tokens: int = 0
    output_tokens: int = 0
    latency_ms: int = 0
    stop_reason: str | None = None


@dataclass
class StreamEvent:
    """Either a text delta or, last, the final result."""
    delta: str | None = None
    final: ChatResult | None = None


@dataclass
class ProviderStatus:
    name: str
    available: bool
    models: dict[str, str] = field(default_factory=dict)  # tier -> model id
    reason: str | None = None


class LlmError(Exception):
    """A provider failure that is safe to show to the user (no secrets in the message)."""

    def __init__(self, message: str, *, retryable: bool = False, status: int = 502):
        super().__init__(message)
        self.retryable = retryable
        self.status = status


class LlmProvider(ABC):
    name: str

    @abstractmethod
    async def status(self) -> ProviderStatus: ...

    @abstractmethod
    async def complete(self, req: ChatRequest) -> ChatResult: ...

    @abstractmethod
    def stream(self, req: ChatRequest) -> AsyncIterator[StreamEvent]: ...

    async def aclose(self) -> None:  # pragma: no cover - default no-op
        return None
