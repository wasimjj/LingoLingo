"""Runtime configuration. Every value comes from the environment or the repo-level .env file."""
from __future__ import annotations

from functools import lru_cache
from pathlib import Path
from typing import Annotated

from pydantic import SecretStr, field_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict

REPO_ROOT = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=REPO_ROOT / ".env", extra="ignore")

    env: str = "development"
    database_url: str = "sqlite:///./server/var/dev.db"
    redis_url: str | None = None
    jwt_secret: SecretStr
    access_token_minutes: int = 15
    refresh_token_days: int = 30
    cors_origins: Annotated[list[str], NoDecode] = []

    # AI. Model IDs are configuration only; nothing in code names a model.
    llm_provider: str = "auto"  # auto | anthropic | openai | ollama | none
    llm_model_default: str | None = None
    llm_model_strong: str | None = None
    llm_effort: str = "low"
    anthropic_api_key: SecretStr | None = None
    ollama_url: str = "http://127.0.0.1:11434"
    ollama_model: str = "llama3.2"
    llm_timeout_seconds: float = 60.0
    # Any OpenAI-compatible API (Groq by default). OPENAI_MODELS is a comma list: the first is used, the next
    # ones take over when a model's free allowance runs out.
    openai_base_url: str = "https://api.groq.com/openai/v1"
    openai_api_key: SecretStr | None = None
    openai_models: Annotated[list[str], NoDecode] = ["openai/gpt-oss-120b", "qwen/qwen3.8-27b",
                                                     "openai/gpt-oss-20b"]
    # More services, tried in this order after the first one runs dry. Each is used only when its key is set.
    gemini_api_key: SecretStr | None = None
    gemini_models: Annotated[list[str], NoDecode] = ["gemini-flash-latest", "gemini-flash-lite-latest"]
    cerebras_api_key: SecretStr | None = None
    cerebras_models: Annotated[list[str], NoDecode] = ["gpt-oss-120b", "llama3.1-8b"]
    openrouter_api_key: SecretStr | None = None
    openrouter_models: Annotated[list[str], NoDecode] = ["z-ai/glm-5.3:free", "google/gemma-4-31b-it:free",
                                                         "google/gemma-4-26b-a4b-it:free"]
    # Qwen (Alibaba Cloud Model Studio, international): free trial allowance for new accounts, paid afterwards.
    qwen_api_key: SecretStr | None = None
    qwen_models: Annotated[list[str], NoDecode] = ["qwen-plus", "qwen-turbo"]
    # ChatGPT has no free API tier: it needs both a key and CHATGPT_MODELS, so it never spends by accident.
    chatgpt_api_key: SecretStr | None = None
    chatgpt_models: Annotated[list[str], NoDecode] = []
    # Only set true for a model you trust for grammar (e.g. a strong hosted model). Otherwise the model's own
    # corrections are shown as unverified suggestions; content-based corrections are always verified.
    llm_trusted_corrections: bool = False

    ai_daily_token_budget: int = 200_000
    rate_limit_per_minute: int = 120
    auth_rate_limit_per_minute: int = 10

    content_packs_dir: Path = REPO_ROOT / "content-packs" / "build"

    @field_validator("cors_origins", "openai_models", "gemini_models", "cerebras_models", "openrouter_models",
                     "qwen_models", "chatgpt_models", mode="before")
    @classmethod
    def _split_csv(cls, v):
        if isinstance(v, str):
            return [s.strip() for s in v.split(",") if s.strip()]
        return v

    @field_validator("llm_model_default", "llm_model_strong", "redis_url", "anthropic_api_key", "openai_api_key",
                     "gemini_api_key", "cerebras_api_key", "openrouter_api_key", "qwen_api_key", "chatgpt_api_key",
                     mode="before")
    @classmethod
    def _empty_is_none(cls, v):
        return None if v == "" else v

    @field_validator("content_packs_dir", mode="after")
    @classmethod
    def _resolve(cls, v: Path) -> Path:
        return v if v.is_absolute() else (REPO_ROOT / v)

    @field_validator("jwt_secret", mode="after")
    @classmethod
    def _strong_secret(cls, v: SecretStr) -> SecretStr:
        if len(v.get_secret_value()) < 32:
            raise ValueError("JWT_SECRET must be at least 32 characters")
        return v


@lru_cache
def get_settings() -> Settings:
    return Settings()
