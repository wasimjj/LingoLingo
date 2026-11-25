import json
import os
from collections.abc import AsyncIterator

import pytest
from fastapi.testclient import TestClient

from multilingo_server.config import Settings
from multilingo_server.db import Base
from multilingo_server.main import create_app
from multilingo_server.providers.llm.base import (
    ChatRequest, ChatResult, LlmProvider, ProviderStatus, StreamEvent,
)
from multilingo_server.providers.llm.registry import LlmSelection


class StubLlm(LlmProvider):
    """Test double only. Production code never constructs it."""

    name = "stub"

    def __init__(self):
        self.requests: list[ChatRequest] = []

    async def status(self):
        return ProviderStatus(self.name, True, {"default": "stub-model"})

    async def complete(self, req):
        async for ev in self.stream(req):
            if ev.final:
                return ev.final

    async def stream(self, req) -> AsyncIterator[StreamEvent]:
        self.requests.append(req)
        for part in ("Bonjour ! ", "Ça va ?"):
            yield StreamEvent(delta=part)
        yield StreamEvent(final=ChatResult("Bonjour ! Ça va ?", "stub", "stub-model", 120, 0, 9, 5, "end_turn"))


@pytest.fixture
def settings(tmp_path):
    url = os.environ.get("TEST_DATABASE_URL") or f"sqlite:///{tmp_path / 'test.db'}"
    packs = tmp_path / "packs"
    packs.mkdir()
    return Settings(_env_file=None, database_url=url, redis_url=None, jwt_secret="t" * 40, llm_provider="none",
                    auth_rate_limit_per_minute=1000, rate_limit_per_minute=1000, content_packs_dir=packs,
                    ai_daily_token_budget=1000)


@pytest.fixture
def client(settings):
    app = create_app(settings)
    with TestClient(app) as c:
        engine = app.state.services.db.engine
        Base.metadata.drop_all(engine)
        Base.metadata.create_all(engine)
        yield c
        Base.metadata.drop_all(engine)


@pytest.fixture
def stub_llm(client):
    stub = StubLlm()
    client.app.state.services.llm = LlmSelection(stub, "stub (tests)")
    return stub


def register(client, email="ana@example.com", password="correct horse 1", **extra):
    body = {"email": email, "password": password, "display_name": "Ana", **extra}
    r = client.post("/v1/auth/register", json=body)
    assert r.status_code == 201, r.text
    return r.json()


def auth(tokens) -> dict:
    return {"Authorization": f"Bearer {tokens['access_token']}"}


LANGS = [{"code": c, "name": n, "native_name": n, "script": "Latn", "direction": d, "tts": c, "pronunciation": "ipa"}
         for c, n, d in [("en", "English", "ltr"), ("fr", "French", "ltr"), ("ur", "Urdu", "rtl"),
                         ("ja", "Japanese", "ltr"), ("es", "Spanish", "ltr")]]


@pytest.fixture
def catalog(settings):
    index = {"format": 3, "languages": LANGS,
             "courses": [
                 {"id": "fr", "target": "fr", "version": 2, "levels": [1],
                  "explain": [{"lang": "en", "shipping": True, "complete": True, "coverage": 1.0},
                              {"lang": "ur", "shipping": False, "complete": False, "coverage": 0.1}]},
                 {"id": "en", "target": "en", "version": 1, "levels": [1],
                  "explain": [{"lang": "fr", "shipping": True, "complete": True, "coverage": 1.0}]}],
             "packs": [
                 {"id": "fr-en-s01", "course": "fr", "explain": "en", "complete": True, "file": "x.json", "sha256": "a"},
                 {"id": "fr-ur-s01", "course": "fr", "explain": "ur", "complete": False, "file": "y.json", "sha256": "b"},
                 {"id": "en-fr-s01", "course": "en", "explain": "fr", "complete": True, "file": "z.json", "sha256": "c"}]}
    (settings.content_packs_dir / "index.json").write_text(json.dumps(index), encoding="utf-8")
    return index
