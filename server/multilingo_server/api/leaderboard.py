"""Weekly leaderboard: opt-in, real learners only, no bots (docs/GAME_DESIGN.md). Hidden for child profiles.

GET /v1/leaderboard/{profile_id}            →  this week's ranking around the learner
PUT /v1/leaderboard/{profile_id} {joined}   →  join or leave; only joined profiles are ever listed

Nothing new is stored: the ranking is derived from the XP events the apps already sync, and joining is a consent row.
"""
from __future__ import annotations

import hashlib
import uuid
from datetime import date, datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel
from sqlalchemy import select
from sqlalchemy.orm import Session

from ..deps import current_account, db_session
from ..models import Account, Consent, Profile, ProgressRecord
from .profiles import _owned

router = APIRouter(prefix="/v1/leaderboard", tags=["leaderboard"])

CONSENT = "leaderboard"
TOP = 10      # rows always sent
AROUND = 3    # rows sent on each side of the learner
MAX_EVENT = 500  # more than any single award in the app (Xp.lesson at level 40, boosted 3×, is under 450)


class RowOut(BaseModel):
    id: str  # stable within one week, and says nothing about the profile
    rank: int
    name: str
    xp: int
    me: bool


class BoardOut(BaseModel):
    joined: bool
    week_start: date
    week_end: date
    players: int = 0
    to_next: int | None = None  # XP needed to pass the learner above; null in first place
    rows: list[RowOut] = []


class JoinIn(BaseModel):
    joined: bool


def _today() -> date:
    return datetime.now(timezone.utc).date()


def _xp(data: dict) -> int:
    """XP comes from the phone, so one strange event must not break or win the board."""
    v = data.get("xp")
    return min(MAX_EVENT, max(0, v)) if isinstance(v, int) and not isinstance(v, bool) else 0


def _board(db: Session, profile: Profile) -> BoardOut:
    start = _today() - timedelta(days=_today().weekday())
    end = start + timedelta(days=6)
    consent = db.get(Consent, (profile.id, CONSENT))
    if consent is None or not consent.granted:
        return BoardOut(joined=False, week_start=start, week_end=end)
    joined = db.execute(
        select(Profile.id, Profile.display_name, Consent.updated_at)
        .join(Consent, Consent.profile_id == Profile.id).join(Account, Account.id == Profile.account_id)
        .where(Consent.kind == CONSENT, Consent.granted.is_(True), Profile.kind == "adult", Account.deleted_at.is_(None))).all()
    # shortcut: adds up the week's events on each request, fine for a few thousand players; then keep weekly totals in a table.
    total = {pid: 0 for pid, _, _ in joined}
    day = ProgressRecord.data["day"].as_string()
    events = db.execute(
        select(ProgressRecord.profile_id, ProgressRecord.data)
        .join(Consent, (Consent.profile_id == ProgressRecord.profile_id) & (Consent.kind == CONSENT) & Consent.granted.is_(True))
        .where(ProgressRecord.kind == "xp", ProgressRecord.deleted.is_(False), day >= start.isoformat(), day <= end.isoformat()))
    for pid, data in events:
        if pid in total:
            total[pid] += _xp(data)
    # Equal XP: whoever joined first stays ahead, so nobody changes places without earning anything.
    players = sorted((p for p in joined if total[p[0]] > 0 or p[0] == profile.id), key=lambda p: (-total[p[0]], p[2], str(p[0])))
    at = next((i for i, p in enumerate(players) if p[0] == profile.id), None)
    if at is None:  # a profile that turned into a child profile after joining
        return BoardOut(joined=False, week_start=start, week_end=end)
    rows = [RowOut(id=hashlib.sha256(f"{pid}{start}".encode()).hexdigest()[:16], rank=i + 1, name=name, xp=total[pid], me=i == at)
            for i, (pid, name, _) in enumerate(players) if i < TOP or abs(i - at) <= AROUND]
    to_next = total[players[at - 1][0]] - total[profile.id] + 1 if at > 0 else None
    return BoardOut(joined=True, week_start=start, week_end=end, players=len(players), to_next=to_next, rows=rows)


@router.get("/{profile_id}", response_model=BoardOut)
def get_board(profile_id: uuid.UUID, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    return _board(db, _owned(db, account, profile_id))


@router.put("/{profile_id}", response_model=BoardOut)
def join(profile_id: uuid.UUID, body: JoinIn, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    profile = _owned(db, account, profile_id)
    if body.joined and profile.kind != "adult":
        raise HTTPException(403, "The leaderboard is not available for child profiles")
    row = db.get(Consent, (profile_id, CONSENT))
    if row is None:
        db.add(Consent(profile_id=profile_id, kind=CONSENT, granted=body.joined))
    elif row.granted != body.joined:
        row.granted = body.joined
    db.commit()
    return _board(db, profile)
