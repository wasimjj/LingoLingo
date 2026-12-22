"""Several providers in a row: when one is out of free allowance (or its key fails), the next one answers."""
from __future__ import annotations

from collections.abc import AsyncIterator

from .base import ChatRequest, ChatResult, LlmError, LlmProvider, ProviderStatus, StreamEvent


class ChainLlm(LlmProvider):
    def __init__(self, providers: list[LlmProvider]):
        self._providers = providers
        self.name = "+".join(p.name for p in providers)

    async def status(self) -> ProviderStatus:
        states = [await p.status() for p in self._providers]
        models = {s.name: s.models.get("default", "") for s in states}
        down = [f"{s.name}: {s.reason}" for s in states if not s.available]
        return ProviderStatus(self.name, any(s.available for s in states), models, "; ".join(down) or None)

    async def complete(self, req: ChatRequest) -> ChatResult:
        final = None
        async for ev in self.stream(req):
            if ev.final:
                final = ev.final
        assert final is not None
        return final

    async def stream(self, req: ChatRequest) -> AsyncIterator[StreamEvent]:
        last_error: LlmError | None = None
        for p in self._providers:
            sent = False
            try:
                async for ev in p.stream(req):
                    sent = sent or ev.delta is not None
                    yield ev
                return
            except LlmError as e:
                # A bad key or a spent allowance on one service is no reason to stop; text already shown is.
                if sent or e.status == 422:
                    raise
                last_error = e
        assert last_error is not None
        raise last_error

    async def aclose(self) -> None:
        for p in self._providers:
            await p.aclose()
