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
    llm_provider: str = "auto"  # auto | anthropic | ollama | none
    llm_model_default: str | None = None
    llm_model_strong: str | None = None
    llm_effort: str = "low"
    anthropic_api_key: SecretStr | None = None
    ollama_url: str = "http://127.0.0.1:11434"
    ollama_model: str = "llama3.2"
    llm_timeout_seconds: float = 60.0
    # Only set true for a model you trust for grammar (e.g. a strong hosted model). Otherwise the model's own
    # corrections are shown as unverified suggestions; content-based corrections are always verified.
    llm_trusted_corrections: bool = False

    ai_daily_token_budget: int = 200_000
    rate_limit_per_minute: int = 120
    auth_rate_limit_per_minute: int = 10

    content_packs_dir: Path = REPO_ROOT / "content-packs" / "build"

    @field_validator("cors_origins", mode="before")
    @classmethod
    def _split_csv(cls, v):
        if isinstance(v, str):
            return [s.strip() for s in v.split(",") if s.strip()]
        return v

    @field_validator("llm_model_default", "llm_model_strong", "redis_url", "anthropic_api_key", mode="before")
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
