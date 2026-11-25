"""Claude via the official Anthropic Python SDK. Model IDs come from configuration only."""
from __future__ import annotations

import time
from collections.abc import AsyncIterator

import anthropic

from .base import ChatRequest, ChatResult, LlmError, LlmProvider, ProviderStatus, StreamEvent, Tier


class AnthropicLlm(LlmProvider):
    name = "anthropic"

    def __init__(self, api_key: str, model_default: str, model_strong: str | None, effort: str, timeout: float):
        self._client = anthropic.AsyncAnthropic(api_key=api_key, timeout=timeout, max_retries=2)
        self._models = {Tier.DEFAULT: model_default, Tier.STRONG: model_strong or model_default}
        self._effort = effort

    def model_for(self, tier: Tier) -> str:
        return self._models[tier]

    async def status(self) -> ProviderStatus:
        # No network call: checking would spend nothing but would leak timing; configuration is the signal.
        return ProviderStatus(self.name, True, {t.value: m for t, m in self._models.items()})

    def _params(self, req: ChatRequest) -> dict:
        return {
            "model": self.model_for(req.tier),
            "max_tokens": req.max_tokens,
            # Frozen system prompt first, conversation after: automatic prompt caching keys on this prefix.
            "system": req.system,
            "messages": [{"role": m.role, "content": m.content} for m in req.messages],
            "cache_control": {"type": "ephemeral"},
            "output_config": {"effort": self._effort},
        }

    @staticmethod
    def _result(msg, started: float) -> ChatResult:
        if msg.stop_reason == "refusal":
            raise LlmError("The tutor declined to answer that request.", status=422)
        text = "".join(b.text for b in msg.content if b.type == "text")
        u = msg.usage
        return ChatResult(
            text=text, provider="anthropic", model=msg.model,
            input_tokens=(u.input_tokens or 0) + (u.cache_creation_input_tokens or 0),
            cached_input_tokens=u.cache_read_input_tokens or 0,
            output_tokens=u.output_tokens or 0,
            latency_ms=int((time.perf_counter() - started) * 1000),
            stop_reason=msg.stop_reason,
        )

    async def complete(self, req: ChatRequest) -> ChatResult:
        final = None
        async for ev in self.stream(req):
            if ev.final:
                final = ev.final
        assert final is not None
        return final

    async def stream(self, req: ChatRequest) -> AsyncIterator[StreamEvent]:
        started = time.perf_counter()
        try:
            async with self._client.messages.stream(**self._params(req)) as stream:
                async for text in stream.text_stream:
                    yield StreamEvent(delta=text)
                msg = await stream.get_final_message()
        except anthropic.AuthenticationError:
            raise LlmError("AI provider rejected the server's credentials.", status=503) from None
        except anthropic.PermissionDeniedError:
            raise LlmError("AI provider denied access for this model.", status=503) from None
        except anthropic.NotFoundError:
            raise LlmError("Configured AI model was not found. Check LLM_MODEL_DEFAULT/LLM_MODEL_STRONG.", status=503) from None
        except anthropic.RateLimitError:
            raise LlmError("AI provider is rate limiting. Try again shortly.", retryable=True, status=429) from None
        except anthropic.BadRequestError as e:
            raise LlmError(f"AI request was rejected: {e.message}", status=502) from None
        except anthropic.APIStatusError as e:
            raise LlmError("AI provider error.", retryable=e.status_code >= 500, status=502) from None
        except anthropic.APIConnectionError:
            raise LlmError("Could not reach the AI provider.", retryable=True, status=503) from None
        yield StreamEvent(final=self._result(msg, started))

    async def aclose(self) -> None:
        await self._client.close()
