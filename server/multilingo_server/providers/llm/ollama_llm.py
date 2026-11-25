"""Local models through Ollama's HTTP API (free; runs on this PC's CPU/GPU)."""
from __future__ import annotations

import json
import time
from collections.abc import AsyncIterator

import httpx

from .base import ChatRequest, ChatResult, LlmError, LlmProvider, ProviderStatus, StreamEvent, Tier


class OllamaLlm(LlmProvider):
    name = "ollama"

    def __init__(self, base_url: str, model: str, model_strong: str | None = None, timeout: float = 60.0,
                 transport: httpx.AsyncBaseTransport | None = None):
        self._http = httpx.AsyncClient(base_url=base_url.rstrip("/"), timeout=timeout, transport=transport)
        self._models = {Tier.DEFAULT: model, Tier.STRONG: model_strong or model}

    async def status(self) -> ProviderStatus:
        models = {t.value: m for t, m in self._models.items()}
        try:
            r = await self._http.get("/api/tags", timeout=3)
            r.raise_for_status()
            installed = {m["name"] for m in r.json().get("models", [])}
        except (httpx.HTTPError, ValueError):
            return ProviderStatus(self.name, False, models, "Ollama is not reachable")
        missing = [m for m in set(self._models.values()) if m not in installed and f"{m}:latest" not in installed]
        if missing:
            return ProviderStatus(self.name, False, models, f"model not pulled: {', '.join(missing)} (run: ollama pull {missing[0]})")
        return ProviderStatus(self.name, True, models)

    def _body(self, req: ChatRequest, stream: bool) -> dict:
        messages = [{"role": "system", "content": req.system}] + [{"role": m.role, "content": m.content} for m in req.messages]
        return {"model": self._models[req.tier], "messages": messages, "stream": stream,
                "options": {"num_predict": req.max_tokens}}

    async def complete(self, req: ChatRequest) -> ChatResult:
        final = None
        async for ev in self.stream(req):
            if ev.final:
                final = ev.final
        assert final is not None
        return final

    async def stream(self, req: ChatRequest) -> AsyncIterator[StreamEvent]:
        started = time.perf_counter()
        parts: list[str] = []
        last: dict = {}
        try:
            async with self._http.stream("POST", "/api/chat", json=self._body(req, True)) as r:
                if r.status_code == 404:
                    raise LlmError(f"Local model '{self._models[req.tier]}' is not installed.", status=503)
                r.raise_for_status()
                async for line in r.aiter_lines():
                    if not line:
                        continue
                    chunk = json.loads(line)
                    if err := chunk.get("error"):
                        raise LlmError(f"Local model error: {err}", status=502)
                    delta = chunk.get("message", {}).get("content", "")
                    if delta:
                        parts.append(delta)
                        yield StreamEvent(delta=delta)
                    if chunk.get("done"):
                        last = chunk
        except httpx.ConnectError:
            raise LlmError("Local AI (Ollama) is not running.", retryable=True, status=503) from None
        except httpx.HTTPError:
            raise LlmError("Local AI request failed.", retryable=True, status=502) from None
        yield StreamEvent(final=ChatResult(
            text="".join(parts), provider=self.name, model=last.get("model", self._models[req.tier]),
            input_tokens=int(last.get("prompt_eval_count", 0)), output_tokens=int(last.get("eval_count", 0)),
            latency_ms=int((time.perf_counter() - started) * 1000), stop_reason=last.get("done_reason"),
        ))

    async def aclose(self) -> None:
        await self._http.aclose()
