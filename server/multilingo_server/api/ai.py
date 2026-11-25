"""AI gateway. The app never talks to an AI provider directly and never holds a key."""
from __future__ import annotations

import json
from datetime import datetime, timedelta, timezone
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, status
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from ..deps import Services, current_account, db_session, require_language, services
from ..models import Account, AiUsage
from ..providers.llm.base import ChatMessage, ChatRequest, ChatResult, LlmError
from ..providers.llm.registry import describe
from ..tutor import tutor_system_prompt

router = APIRouter(prefix="/v1/ai", tags=["ai"])


class TurnIn(BaseModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=2000)


class TutorChatIn(BaseModel):
    target_lang: str = Field(default="fr", pattern=r"^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$")
    native_lang: str = Field(default="en", pattern=r"^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$")
    cefr: Literal["A1", "A2", "B1", "B2", "C1"] = "A1"
    mode: Literal["learning", "immersion"] = "learning"
    messages: list[TurnIn] = Field(min_length=1, max_length=40)
    stream: bool = False


@router.get("/status")
async def ai_status(svc: Services = Depends(services)):
    st = await describe(svc.llm)
    return {"provider": st.name, "available": st.available, "models": st.models, "reason": st.reason}


def _check_budget(db: Session, svc: Services, account: Account) -> None:
    allowed, reset_in = svc.limiter.hit(f"ai:{account.id}", 20)
    if not allowed:
        raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Slow down a little", headers={"Retry-After": str(reset_in)})
    since = datetime.now(timezone.utc) - timedelta(days=1)
    used = db.scalar(select(func.coalesce(func.sum(AiUsage.input_tokens + AiUsage.output_tokens), 0))
                     .where(AiUsage.account_id == account.id, AiUsage.at >= since)) or 0
    if used >= svc.settings.ai_daily_token_budget:
        raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Daily AI practice limit reached. It resets within 24 hours.")


def _record(db: Session, account: Account, r: ChatResult | None, provider: str, ok: bool) -> None:
    db.add(AiUsage(account_id=account.id, provider=provider, model=r.model if r else "", purpose="tutor_chat",
                   input_tokens=r.input_tokens if r else 0, cached_input_tokens=r.cached_input_tokens if r else 0,
                   output_tokens=r.output_tokens if r else 0, latency_ms=r.latency_ms if r else 0, ok=ok))
    db.commit()


@router.post("/tutor/chat")
async def tutor_chat(body: TutorChatIn, account: Account = Depends(current_account),
                     db: Session = Depends(db_session), svc: Services = Depends(services)):
    provider = svc.llm.provider
    if provider is None:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, f"AI tutor is offline: {svc.llm.reason}")
    require_language(svc, body.target_lang, "target_lang")
    require_language(svc, body.native_lang, "native_lang")
    if body.target_lang == body.native_lang:
        raise HTTPException(422, "target_lang and native_lang must differ")
    if body.messages[-1].role != "user":
        raise HTTPException(422, "The last message must be from the learner")
    _check_budget(db, svc, account)
    req = ChatRequest(
        system=tutor_system_prompt(svc.catalog.language_name(body.target_lang),
                                   svc.catalog.language_name(body.native_lang), body.cefr, body.mode),
        messages=[ChatMessage(m.role, m.content) for m in body.messages], max_tokens=600)

    if not body.stream:
        try:
            result = await provider.complete(req)
        except LlmError as e:
            _record(db, account, None, provider.name, ok=False)
            raise HTTPException(e.status, str(e)) from None
        _record(db, account, result, provider.name, ok=True)
        return {"reply": result.text, "provider": result.provider, "model": result.model,
                "usage": {"input": result.input_tokens, "cached": result.cached_input_tokens, "output": result.output_tokens},
                "latency_ms": result.latency_ms}

    async def sse():
        # The request-scoped session may be closed once streaming starts, so use a dedicated one.
        with svc.db.sessions() as s:
            try:
                async for ev in provider.stream(req):
                    if ev.delta:
                        yield f"event: delta\ndata: {json.dumps({'text': ev.delta})}\n\n"
                    elif ev.final:
                        _record(s, account, ev.final, provider.name, ok=True)
                        yield f"event: done\ndata: {json.dumps({'model': ev.final.model, 'latency_ms': ev.final.latency_ms})}\n\n"
            except LlmError as e:
                _record(s, account, None, provider.name, ok=False)
                yield f"event: error\ndata: {json.dumps({'message': str(e), 'retryable': e.retryable})}\n\n"

    return StreamingResponse(sse(), media_type="text/event-stream", headers={"Cache-Control": "no-cache"})
