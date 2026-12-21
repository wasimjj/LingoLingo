"""Chooses the LLM provider from configuration (LLM_PROVIDER=auto|anthropic|openai|ollama|none)."""
from __future__ import annotations

from dataclasses import dataclass

from ...config import Settings
from .anthropic_llm import AnthropicLlm
from .base import LlmProvider, ProviderStatus
from .ollama_llm import OllamaLlm
from .openai_llm import OpenAiLlm


@dataclass
class LlmSelection:
    provider: LlmProvider | None
    reason: str  # why this provider (or none) was chosen; safe to show


def anthropic_ready(s: Settings) -> str | None:
    """Returns None when Anthropic can be used, else the missing piece."""
    if s.anthropic_api_key is None or not s.anthropic_api_key.get_secret_value():
        return "ANTHROPIC_API_KEY is not set"
    if not s.llm_model_default:
        return "LLM_MODEL_DEFAULT is not set"
    return None


def select_llm(s: Settings) -> LlmSelection:
    choice = s.llm_provider.lower()
    if choice == "none":
        return LlmSelection(None, "AI disabled by LLM_PROVIDER=none")
    missing = anthropic_ready(s)
    if choice in ("anthropic", "auto") and missing is None:
        return LlmSelection(AnthropicLlm(s.anthropic_api_key.get_secret_value(), s.llm_model_default,
                                         s.llm_model_strong, s.llm_effort, s.llm_timeout_seconds),
                            "Anthropic (configured)")
    if choice == "anthropic":
        return LlmSelection(None, f"LLM_PROVIDER=anthropic but {missing}")
    key = s.openai_api_key.get_secret_value() if s.openai_api_key else ""
    if choice in ("openai", "auto") and key and s.openai_models:
        host = s.openai_base_url.split("//")[-1].split("/")[0]
        return LlmSelection(OpenAiLlm(s.openai_base_url, key, s.openai_models, s.llm_timeout_seconds,
                                      label="groq" if "groq" in host else "openai"),
                            f"Hosted models at {host}")
    if choice == "openai":
        return LlmSelection(None, "LLM_PROVIDER=openai but " + ("OPENAI_API_KEY is not set" if not key else "OPENAI_MODELS is empty"))
    if choice in ("ollama", "auto"):
        # For Ollama, LLM_MODEL_DEFAULT/STRONG are not Claude IDs; OLLAMA_MODEL names the local model.
        return LlmSelection(OllamaLlm(s.ollama_url, s.ollama_model, None, s.llm_timeout_seconds),
                            "Ollama (local)" + ("" if choice == "ollama" else f"; Anthropic skipped: {missing}"))
    return LlmSelection(None, f"Unknown LLM_PROVIDER '{s.llm_provider}'")


async def describe(sel: LlmSelection) -> ProviderStatus:
    if sel.provider is None:
        return ProviderStatus("none", False, reason=sel.reason)
    st = await sel.provider.status()
    if st.available:
        st.reason = sel.reason
    return st
