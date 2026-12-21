import asyncio
import hashlib
import json

import httpx
from conftest import auth, register

from multilingo_server.config import Settings
from multilingo_server.providers.llm.base import ChatMessage, ChatRequest, LlmError
from multilingo_server.providers.llm.ollama_llm import OllamaLlm
from multilingo_server.providers.llm.registry import select_llm


def test_health_reports_components(client):
    body = client.get("/health").json()
    assert body["database"] is True and body["rate_limits"] == "memory"
    assert body["ai"] == {"provider": "none", "available": False, "reason": "AI disabled by LLM_PROVIDER=none"}
    assert body["content"] == {"languages": 0, "courses": 0}  # no compiled index in this test


def test_tutor_offline_is_explicit_not_faked(client):
    t = register(client)
    r = client.post("/v1/ai/tutor/chat", headers=auth(t), json={"messages": [{"role": "user", "content": "Bonjour"}]})
    assert r.status_code == 503 and "offline" in r.json()["detail"]


def test_tutor_chat_records_usage_and_builds_level_prompt(client, stub_llm, catalog):
    t = register(client)
    body = {"cefr": "A1", "native_lang": "ur", "messages": [{"role": "user", "content": "Bonjour"}]}
    r = client.post("/v1/ai/tutor/chat", headers=auth(t), json=body)
    assert r.status_code == 200, r.text
    assert r.json()["reply"] == "Bonjour ! Ça va ?"
    system = stub_llm.requests[0].system
    assert "French" in system and "Urdu" in system and "at most 8 words" in system


def test_tutor_chat_streams_sse(client, stub_llm):
    t = register(client)
    body = {"stream": True, "messages": [{"role": "user", "content": "Salut"}]}
    with client.stream("POST", "/v1/ai/tutor/chat", headers=auth(t), json=body) as r:
        text = "".join(r.iter_text())
    assert "event: delta" in text and "event: done" in text


def test_tutor_daily_budget(client, stub_llm):
    t = register(client)
    body = {"messages": [{"role": "user", "content": "Bonjour"}]}
    codes = [client.post("/v1/ai/tutor/chat", headers=auth(t), json=body).status_code for _ in range(10)]
    # each stub call costs 125 tokens; the test budget is 1000
    assert codes.count(200) == 8 and codes[-1] == 429


def test_tutor_requires_auth_and_valid_input(client, stub_llm):
    assert client.post("/v1/ai/tutor/chat", json={"messages": [{"role": "user", "content": "x"}]}).status_code == 401
    t = register(client)
    r = client.post("/v1/ai/tutor/chat", headers=auth(t), json={"messages": [{"role": "assistant", "content": "x"}]})
    assert r.status_code == 422


def test_provider_selection_never_needs_code_changes():
    base = dict(_env_file=None, jwt_secret="t" * 40)
    assert select_llm(Settings(**base, llm_provider="none")).provider is None
    auto = select_llm(Settings(**base, llm_provider="auto"))
    assert auto.provider.name == "ollama" and "ANTHROPIC_API_KEY is not set" in auto.reason
    no_model = select_llm(Settings(**base, llm_provider="anthropic", anthropic_api_key="sk-test"))
    assert no_model.provider is None and "LLM_MODEL_DEFAULT" in no_model.reason
    ok = select_llm(Settings(**base, llm_provider="auto", anthropic_api_key="sk-test", llm_model_default="model-a"))
    assert ok.provider.name == "anthropic" and ok.provider.model_for(ok.provider._models.__iter__().__next__()) == "model-a"


def test_ollama_adapter_streams_and_reports_errors():
    lines = [{"message": {"content": "Bon"}, "done": False},
             {"message": {"content": "jour"}, "done": True, "model": "llama3.2", "prompt_eval_count": 7, "eval_count": 2}]

    def handler(request: httpx.Request):
        if request.url.path == "/api/tags":
            return httpx.Response(200, json={"models": [{"name": "llama3.2:latest"}]})
        assert json.loads(request.content)["messages"][0]["role"] == "system"
        return httpx.Response(200, text="\n".join(json.dumps(l) for l in lines))

    llm = OllamaLlm("http://ollama", "llama3.2", transport=httpx.MockTransport(handler))
    req = ChatRequest(system="sys", messages=[ChatMessage("user", "hi")])
    result = asyncio.run(llm.complete(req))
    assert result.text == "Bonjour" and result.input_tokens == 7 and result.output_tokens == 2
    assert asyncio.run(llm.status()).available

    down = OllamaLlm("http://ollama", "llama3.2",
                     transport=httpx.MockTransport(lambda r: (_ for _ in ()).throw(httpx.ConnectError("x"))))
    try:
        asyncio.run(down.complete(req))
        raise AssertionError("expected LlmError")
    except LlmError as e:
        assert e.retryable and e.status == 503
    assert not asyncio.run(down.status()).available


def test_content_packs_listing_download_and_etag(client, settings):
    payload = b'{"course":"fr"}'
    sha = hashlib.sha256(payload).hexdigest()
    (settings.content_packs_dir / "fr-stage01.json").write_bytes(payload)
    (settings.content_packs_dir / "index.json").write_text(json.dumps(
        {"format": 2, "packs": [{"id": "fr-stage01", "file": "fr-stage01.json", "sha256": sha, "size": len(payload)}]}))
    assert client.get("/v1/content/packs").json()["packs"][0]["id"] == "fr-stage01"
    r = client.get("/v1/content/packs/fr-stage01")
    assert r.status_code == 200 and r.content == payload and r.headers["etag"] == f'"{sha}"'
    assert client.get("/v1/content/packs/fr-stage01", headers={"If-None-Match": f'"{sha}"'}).status_code == 304
    assert client.get("/v1/content/packs/..%2F..%2Fsecret").status_code == 404
    assert client.get("/v1/content/packs/missing").status_code == 404


def _sse(*chunks):
    return "\n\n".join("data: " + json.dumps(c) for c in chunks) + "\n\ndata: [DONE]\n\n"


def test_openai_adapter_falls_back_when_a_model_is_rate_limited():
    from multilingo_server.providers.llm.openai_llm import OpenAiLlm
    asked = []

    def handler(request: httpx.Request):
        assert request.headers["authorization"] == "Bearer gsk-test"
        if request.url.path.endswith("/models"):
            return httpx.Response(200, json={"data": [{"id": "big"}, {"id": "small"}]})
        body = json.loads(request.content)
        asked.append(body["model"])
        assert body["messages"][0] == {"role": "system", "content": "sys"}
        if body["model"] == "big":
            return httpx.Response(429, json={"error": {"message": "rate limit"}})
        return httpx.Response(200, text=_sse(
            {"choices": [{"delta": {"content": "<think>the learner"}}]},
            {"choices": [{"delta": {"content": " greets</think>Bon"}}]},
            {"choices": [{"delta": {"content": "jour !"}, "finish_reason": "stop"}],
             "x_groq": {"usage": {"prompt_tokens": 9, "completion_tokens": 3}}}))

    llm = OpenAiLlm("http://groq/v1", "gsk-test", ["big", "small"], transport=httpx.MockTransport(handler))
    result = asyncio.run(llm.complete(ChatRequest(system="sys", messages=[ChatMessage("user", "hi")])))
    assert asked == ["big", "small"]
    assert result.text == "Bonjour !" and result.model == "small" and result.input_tokens == 9
    assert asyncio.run(llm.status()).available

    def all_limited(request):
        return httpx.Response(429) if request.url.path.endswith("/completions") else httpx.Response(401)
    spent = OpenAiLlm("http://groq/v1", "gsk-test", ["big", "small"], transport=httpx.MockTransport(all_limited))
    try:
        asyncio.run(spent.complete(ChatRequest(system="sys", messages=[ChatMessage("user", "hi")])))
        raise AssertionError("expected LlmError")
    except LlmError as e:
        assert e.status == 429
    st = asyncio.run(spent.status())
    assert not st.available and "API key" in st.reason


def test_openai_provider_is_chosen_by_key():
    base = dict(_env_file=None, jwt_secret="t" * 40)
    sel = select_llm(Settings(**base, llm_provider="auto", openai_api_key="gsk-x", openai_models="a, b"))
    assert sel.provider.name == "groq" and sel.provider._models == ["a", "b"]
    assert select_llm(Settings(**base, llm_provider="openai")).provider is None


def test_hosted_services_chain_in_order_and_skip_a_dead_one():
    from multilingo_server.providers.llm.chain import ChainLlm
    base = dict(_env_file=None, jwt_secret="t" * 40, llm_provider="auto")
    sel = select_llm(Settings(**base, openai_api_key="gsk-x", gemini_api_key="g-x", chatgpt_api_key="sk-x"))
    assert isinstance(sel.provider, ChainLlm) and sel.provider.name == "groq+gemini"  # ChatGPT needs CHATGPT_MODELS
    only = select_llm(Settings(**base, gemini_api_key="g-x"))
    assert only.provider.name == "gemini" and only.provider._models[0] == "gemini-flash-latest"

    def groq(request):  # every Groq model spent, and the key rejected on the next call
        return httpx.Response(429)

    def gemini(request):
        assert request.headers["authorization"] == "Bearer g-x"
        return httpx.Response(200, text=_sse({"choices": [{"delta": {"content": "Salut"}, "finish_reason": "stop"}]}))

    from multilingo_server.providers.llm.openai_llm import OpenAiLlm
    chain = ChainLlm([OpenAiLlm("http://groq/v1", "gsk-x", ["a"], transport=httpx.MockTransport(groq), label="groq"),
                      OpenAiLlm("http://gem/v1", "g-x", ["b"], transport=httpx.MockTransport(gemini), label="gemini")])
    result = asyncio.run(chain.complete(ChatRequest(system="s", messages=[ChatMessage("user", "hi")])))
    assert result.text == "Salut" and result.provider == "gemini"
