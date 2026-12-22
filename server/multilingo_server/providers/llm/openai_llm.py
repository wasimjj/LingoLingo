"""Hosted models behind an OpenAI-compatible chat API (Groq, OpenRouter, Gemini's compat endpoint).

Several model ids may be given: the first is used, and the next one takes over when a model is rate limited or
gone. On free tiers every model has its own daily quota, so a chain stretches the free allowance.
"""
from __future__ import annotations

import json
import re
import time
from collections.abc import AsyncIterator

import httpx

from .base import ChatRequest, ChatResult, LlmError, LlmProvider, ProviderStatus, StreamEvent, Tier

_THINK = re.compile(r"<think>.*?(</think>|$)\s*", re.S)


def _reasons(model: str) -> bool:
    return "gpt-oss" in model


class OpenAiLlm(LlmProvider):
    name = "openai"

    def __init__(self, base_url: str, api_key: str, models: list[str], timeout: float = 60.0,
                 transport: httpx.AsyncBaseTransport | None = None, label: str = "openai"):
        if not models:
            raise ValueError("at least one model id is needed")
        self.name = label
        self._models = models
        self._http = httpx.AsyncClient(base_url=base_url.rstrip("/"), timeout=timeout, transport=transport,
                                       headers={"Authorization": f"Bearer {api_key}"})

    async def status(self) -> ProviderStatus:
        models = {Tier.DEFAULT.value: self._models[0], "fallback": ", ".join(self._models[1:])}
        try:
            r = await self._http.get("/models", timeout=5)  # lists models; spends no tokens
        except httpx.HTTPError:
            return ProviderStatus(self.name, False, models, "AI provider is not reachable")
        if r.status_code in (401, 403):
            return ProviderStatus(self.name, False, models, "AI provider rejected the API key")
        if r.status_code != 200:
            return ProviderStatus(self.name, False, models, f"AI provider answered {r.status_code}")
        offered = {m.get("id", "").removeprefix("models/") for m in r.json().get("data", [])}  # Gemini prefixes ids
        missing = [m for m in self._models if m not in offered]
        if len(missing) == len(self._models):
            return ProviderStatus(self.name, False, models, f"none of the models are offered: {', '.join(missing)}")
        return ProviderStatus(self.name, True, models, f"not offered: {', '.join(missing)}" if missing else None)

    def _body(self, model: str, req: ChatRequest) -> dict:
        body = {"model": model, "stream": True, "temperature": 0.7,
                "messages": [{"role": "system", "content": req.system}]
                            + [{"role": m.role, "content": m.content} for m in req.messages],
                "max_tokens": req.max_tokens}
        if _reasons(model):
            # Thinking tokens count against max_tokens; keep thinking short so replies stay fast.
            body |= {"reasoning_effort": "low", "max_tokens": req.max_tokens + 1024}
        return body

    async def complete(self, req: ChatRequest) -> ChatResult:
        final = None
        async for ev in self.stream(req):
            if ev.final:
                final = ev.final
        assert final is not None
        return final

    async def stream(self, req: ChatRequest) -> AsyncIterator[StreamEvent]:
        last_error: LlmError | None = None
        for model in self._models:
            sent = False
            try:
                async for ev in self._stream_one(model, req):
                    sent = sent or ev.delta is not None
                    yield ev
                return
            except LlmError as e:
                # Only switch models before any text reached the learner.
                if sent or not e.retryable:
                    raise
                last_error = e
        assert last_error is not None
        raise last_error

    async def _stream_one(self, model: str, req: ChatRequest) -> AsyncIterator[StreamEvent]:
        started = time.perf_counter()
        parts: list[str] = []
        usage: dict = {}
        finish = None
        buf, thinking = "", False
        try:
            async with self._http.stream("POST", "/chat/completions", json=self._body(model, req)) as r:
                if r.status_code != 200:
                    await r.aread()
                    raise _error(r.status_code, model)
                async for line in r.aiter_lines():
                    if not line.startswith("data:"):
                        continue
                    data = line[5:].strip()
                    if data == "[DONE]":
                        break
                    chunk = json.loads(data)
                    if err := chunk.get("error"):
                        raise LlmError(f"AI provider error: {err.get('message', err)}", status=502)
                    usage = chunk.get("usage") or (chunk.get("x_groq") or {}).get("usage") or usage
                    for choice in chunk.get("choices", []):
                        finish = choice.get("finish_reason") or finish
                        delta = (choice.get("delta") or {}).get("content") or ""
                        # Some models write their thinking inline as <think>…</think>: never show it.
                        buf += delta
                        if not thinking and "<think>" in buf:
                            thinking = True
                        if thinking:
                            if "</think>" not in buf:
                                continue
                            buf, thinking = _THINK.sub("", buf, count=1), False
                        if buf and "<" not in buf[-8:]:
                            parts.append(buf)
                            yield StreamEvent(delta=buf)
                            buf = ""
        except httpx.TimeoutException:
            raise LlmError("The AI took too long to answer.", retryable=True, status=504) from None
        except httpx.HTTPError:
            raise LlmError("Could not reach the AI provider.", retryable=True, status=503) from None
        if buf and not thinking:
            parts.append(buf)
            yield StreamEvent(delta=buf)
        yield StreamEvent(final=ChatResult(
            text="".join(parts).strip(), provider=self.name, model=model,
            input_tokens=int(usage.get("prompt_tokens", 0)), output_tokens=int(usage.get("completion_tokens", 0)),
            cached_input_tokens=int((usage.get("prompt_tokens_details") or {}).get("cached_tokens", 0) or 0),
            latency_ms=int((time.perf_counter() - started) * 1000), stop_reason=finish,
        ))

    async def aclose(self) -> None:
        await self._http.aclose()


def _error(code: int, model: str) -> LlmError:
    if code in (401, 403):
        return LlmError("AI provider rejected the server's credentials.", status=503)
    if code == 429:
        return LlmError("The free AI allowance is used up for now. Try again later.", retryable=True, status=429)
    if code == 404:
        return LlmError(f"AI model '{model}' is not offered.", retryable=True, status=503)
    if code == 400:
        return LlmError(f"AI model '{model}' rejected the request.", retryable=True, status=502)
    return LlmError("AI provider error.", retryable=code >= 500, status=502)
