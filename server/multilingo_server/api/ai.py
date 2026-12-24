"""AI gateway: tutor chat and AI-voiced scenario characters.

The app never talks to an AI provider directly and never holds a key. Every AI answer is labelled with
its provider/model; corrections say whether they were verified against reviewed course content.
"""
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
from ..matching import scenario_progress
from ..models import Account, AiUsage
from ..providers.llm.base import ChatMessage, ChatRequest, ChatResult, LlmError, Tier
from ..providers.llm.registry import describe
from ..tutor import (MarkerFilter, TutorContext, build_character_prompt, build_tutor_prompt, content_corrections,
                     new_ai_corrections, parse_reply)

router = APIRouter(prefix="/v1/ai", tags=["ai"])
LANG = r"^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$"
CEFR = Literal["A1", "A2", "B1", "B2", "C1"]


class TurnIn(BaseModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=2000)


class TutorChatIn(BaseModel):
    course_id: str | None = Field(default=None, max_length=32)   # preferred: the learning course
    target_lang: str = Field(default="fr", pattern=LANG)           # used when no course is given
    native_lang: str = Field(default="en", pattern=LANG)
    explain_lang: str | None = Field(default=None, pattern=LANG)   # defaults to native_lang
    ui_lang: str = Field(default="en", pattern=LANG)
    cefr: CEFR = "A1"
    mode: Literal["learning", "immersion", "interview"] = "learning"
    lesson_id: str | None = Field(default=None, max_length=64)
    mistake_ids: list[str] = Field(default_factory=list, max_length=20)
    messages: list[TurnIn] = Field(min_length=1, max_length=40)
    stream: bool = False
    spoken: bool = False  # voice call: short replies for reading aloud
    persona: str | None = Field(default=None, max_length=40)  # the cast member's name


class ScenarioTurnIn(BaseModel):
    course_id: str = Field(max_length=32)
    explain_lang: str = Field(pattern=LANG)
    scenario_id: str = Field(max_length=64)
    cefr: CEFR = "A1"
    messages: list[TurnIn] = Field(min_length=1, max_length=30)


@router.get("/status")
async def ai_status(svc: Services = Depends(services)):
    st = await describe(svc.llm)
    return {"provider": st.name, "available": st.available, "models": st.models, "reason": st.reason,
            "corrections_verified": svc.settings.llm_trusted_corrections}


def _check_budget(db: Session, svc: Services, account: Account) -> None:
    allowed, reset_in = svc.limiter.hit(f"ai:{account.id}", 20)
    if not allowed:
        raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Slow down a little", headers={"Retry-After": str(reset_in)})
    since = datetime.now(timezone.utc) - timedelta(days=1)
    used = db.scalar(select(func.coalesce(func.sum(AiUsage.input_tokens + AiUsage.output_tokens), 0))
                     .where(AiUsage.account_id == account.id, AiUsage.at >= since)) or 0
    if used >= svc.settings.ai_daily_token_budget:
        raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Daily AI practice limit reached. It resets within 24 hours.")


def _record(db: Session, account: Account, r: ChatResult | None, provider: str, ok: bool, purpose: str) -> None:
    db.add(AiUsage(account_id=account.id, provider=provider, model=r.model if r else "", purpose=purpose,
                   input_tokens=r.input_tokens if r else 0, cached_input_tokens=r.cached_input_tokens if r else 0,
                   output_tokens=r.output_tokens if r else 0, latency_ms=r.latency_ms if r else 0, ok=ok))
    db.commit()


def _provider(svc: Services):
    if svc.llm.provider is None:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, f"AI tutor is offline: {svc.llm.reason}")
    return svc.llm.provider


def _tutor_context(body: TutorChatIn, svc: Services):
    cat = svc.catalog
    target = cat.courses[body.course_id]["target"] if body.course_id and body.course_id in cat.courses else body.target_lang
    explain = body.explain_lang or body.native_lang
    for code, field in ((target, "target_lang"), (body.native_lang, "native_lang"), (explain, "explain_lang"), (body.ui_lang, "ui_lang")):
        require_language(svc, code, field)
    if target in (body.native_lang, explain):
        raise HTTPException(422, "The learning language must differ from the native and explanation languages")
    content = svc.pack_store.get(body.course_id, explain) if body.course_id else None
    ctx = TutorContext(target=cat.language_name(target), explain=cat.language_name(explain),
                       native=cat.language_name(body.native_lang), interface=cat.language_name(body.ui_lang),
                       cefr=body.cefr, mode=body.mode, spoken=body.spoken, persona=body.persona)
    if content:
        if body.lesson_id and (found := content.lesson(body.lesson_id)):
            lv, unit, lesson = found
            ctx.lesson_title = lesson.get("title") or unit.get("title")
            ctx.lesson_items = [t for i in lesson["vocab"] + lesson["sentences"] if (t := content.item_text(i))]
            ctx.grammar_titles = [g.get("title") for gid in unit.get("grammar", []) if (g := content.grammar.get(gid)) and g.get("title")]
        ctx.mistakes = [t for i in body.mistake_ids if (t := content.item_text(i))]
    return ctx, content


@router.post("/tutor/chat")
async def tutor_chat(body: TutorChatIn, account: Account = Depends(current_account),
                     db: Session = Depends(db_session), svc: Services = Depends(services)):
    provider = _provider(svc)
    if body.messages[-1].role != "user":
        raise HTTPException(422, "The last message must be from the learner")
    ctx, content = _tutor_context(body, svc)
    _check_budget(db, svc, account)
    trusted = svc.settings.llm_trusted_corrections
    verified = content_corrections(body.messages[-1].content, content)
    req = ChatRequest(system=build_tutor_prompt(ctx), messages=[ChatMessage(m.role, m.content) for m in body.messages],
                      max_tokens=700, tier=Tier.DEFAULT)

    def payload(result: ChatResult) -> dict:
        parsed = parse_reply(result.text, trusted)
        ai_only = new_ai_corrections(parsed.corrections, verified, body.messages[-1].content)
        return {"reply": parsed.text, "corrections": verified + ai_only, "new_words": parsed.new_words,
                "source": "ai", "provider": result.provider, "model": result.model,
                "usage": {"input": result.input_tokens, "cached": result.cached_input_tokens, "output": result.output_tokens},
                "latency_ms": result.latency_ms}

    if not body.stream:
        try:
            result = await provider.complete(req)
        except LlmError as e:
            _record(db, account, None, provider.name, False, "tutor_chat")
            raise HTTPException(e.status, str(e)) from None
        _record(db, account, result, provider.name, True, "tutor_chat")
        return payload(result)

    async def sse():
        flt = MarkerFilter()
        with svc.db.sessions() as s:
            try:
                async for ev in provider.stream(req):
                    if ev.delta and (out := flt.feed(ev.delta)):
                        yield f"event: delta\ndata: {json.dumps({'text': out})}\n\n"
                    elif ev.final:
                        if tail := flt.flush():
                            yield f"event: delta\ndata: {json.dumps({'text': tail})}\n\n"
                        _record(s, account, ev.final, provider.name, True, "tutor_chat")
                        yield f"event: done\ndata: {json.dumps(payload(ev.final))}\n\n"
            except LlmError as e:
                _record(s, account, None, provider.name, False, "tutor_chat")
                yield f"event: error\ndata: {json.dumps({'message': str(e), 'retryable': e.retryable})}\n\n"

    return StreamingResponse(sse(), media_type="text/event-stream", headers={"Cache-Control": "no-cache"})


@router.post("/scenario/turn")
async def scenario_turn(body: ScenarioTurnIn, account: Account = Depends(current_account),
                        db: Session = Depends(db_session), svc: Services = Depends(services)):
    """AI-voiced character for a scenario. Objectives are judged only by the scenario's reviewed answers."""
    provider = _provider(svc)
    if body.messages[-1].role != "user":
        raise HTTPException(422, "The last message must be from the learner")
    require_language(svc, body.explain_lang, "explain_lang")
    content = svc.pack_store.get(body.course_id, body.explain_lang)
    sc = content.scenarios.get(body.scenario_id) if content else None
    if sc is None:
        raise HTTPException(404, "Unknown scenario for this course and explanation language")
    _check_budget(db, svc, account)
    cat = svc.catalog
    target = content.course.get("target", body.course_id)
    system = build_character_prompt(sc, cat.language_name(target), cat.language_name(body.explain_lang), body.cefr)
    req = ChatRequest(system=system, messages=[ChatMessage(m.role, m.content) for m in body.messages], max_tokens=200)
    try:
        result = await provider.complete(req)
    except LlmError as e:
        _record(db, account, None, provider.name, False, "scenario")
        raise HTTPException(e.status, str(e)) from None
    _record(db, account, result, provider.name, True, "scenario")
    parsed = parse_reply(result.text, trusted=False)
    learner = [m.content for m in body.messages if m.role == "user"]
    met, matches = scenario_progress(sc, learner)
    last = scenario_progress(sc, learner[-1:])[1]
    return {
        "reply": parsed.text, "hint": parsed.hint, "source": "ai", "provider": result.provider, "model": result.model,
        "objectives_met": sorted(met), "objectives_total": len(sc.get("objectives", [])),
        "feedback": [{"quality": m.quality, "suggestion": m.suggestion} for m in last],
        "latency_ms": result.latency_ms,
    }
