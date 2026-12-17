"""Granular progress sync (M2). Replaces whole-document snapshots for new clients.

POST /v1/profiles/{id}/sync  {since, changes[]}  →  {seq, changes[], more}

- Each change targets one record (kind, key). Later client timestamp wins; ties keep the stored row.
- Progress kinds (lesson, level_test, scenario, achievement) never go backwards: they are merged field by
  field (max of best/stars/counts, OR of passed/checkpoint, earliest achievement date).
- Deletions are tombstones (deleted=true) so a cleared mistake can't come back from another device.
- Append-only kinds (xp) are never overwritten: the first write wins and duplicates are ignored.
- The response returns every record changed after `since` (paged), so a client converges by repeating
  sync until `more` is false. Applying the same response twice is harmless.
"""
from __future__ import annotations

import json
import time
import uuid
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.orm import Session

from ..deps import current_account, db_session
from ..models import Account, Profile, ProgressRecord, SyncCounter

router = APIRouter(prefix="/v1/profiles", tags=["sync"])

Kind = Literal["lesson", "level_test", "xp", "srs", "mistake", "achievement", "scenario", "pref", "enrollment", "time", "spark", "boost", "boost_ext"]
APPEND_ONLY = {"xp", "time", "spark", "boost", "boost_ext"}


def out_of_bounds(kind: str, data: dict) -> bool:
    """Values no honest app writes (Track C limits). Daily caps are enforced on the phone, which works offline."""
    num = lambda f: data.get(f) if isinstance(data.get(f), (int, float)) else 0  # noqa: E731
    if kind == "spark":
        return not -100 <= num("n") <= 100
    if kind == "boost":
        return not (1 <= num("mult") <= 3 and 0 < num("min") <= 120)
    if kind == "boost_ext":  # minutes bought for a running boost: 10 or 20 at a time (app: Sparks.EXTEND)
        return num("min") not in (10, 20)
    if kind == "time":
        return not 0 <= num("ms") <= 4 * 60 * 60 * 1000
    return False

# Progress that must never go backwards: merged field by field instead of last-writer-wins.
# Same rules as the app (data/records/Merge.kt).
MAX_FIELDS = {"lesson": ("n", "best"), "level_test": ("best",), "scenario": ("best", "stars", "runs"),
              "enrollment": ("start",)}  # a placement never moves back, so it cannot lock levels again
OR_FIELDS = {"lesson": ("checkpoint", "migrated"), "level_test": ("passed",)}
LATEST_FIELDS = {"lesson": ("last",)}  # ISO dates: later wins


def merge_data(kind: str, old: dict, new: dict) -> dict:
    """Monotonic merge for progress kinds; other kinds are replaced by the newer write."""
    if kind == "achievement":
        return old if old.get("at", "~") <= new.get("at", "~") else new  # keep the earliest unlock
    if kind not in MAX_FIELDS:
        return new
    out = {**old, **new}
    for f in MAX_FIELDS[kind]:
        if f in old or f in new:
            out[f] = max(int(old.get(f) or 0), int(new.get(f) or 0))
    for f in OR_FIELDS.get(kind, ()):
        if f in old or f in new:
            out[f] = bool(old.get(f)) or bool(new.get(f))
    for f in LATEST_FIELDS.get(kind, ()):
        if f in old or f in new:
            out[f] = max(str(old.get(f) or ""), str(new.get(f) or ""))
    return out


MERGED = set(MAX_FIELDS) | {"achievement"}
MAX_DATA_BYTES = 4_000
PAGE = 1_000


class ChangeIn(BaseModel):
    kind: Kind
    key: str = Field(min_length=1, max_length=160)
    data: dict = Field(default_factory=dict)
    deleted: bool = False
    ts: int = Field(ge=0)  # client wall clock, ms since epoch


class SyncIn(BaseModel):
    since: int = Field(default=0, ge=0)
    changes: list[ChangeIn] = Field(default_factory=list, max_length=500)


class ChangeOut(BaseModel):
    kind: str
    key: str
    data: dict
    deleted: bool
    ts: int
    seq: int


class SyncOut(BaseModel):
    seq: int
    changes: list[ChangeOut]
    more: bool
    applied: int
    ignored: int
    server_time: int = 0  # ms since 1970: lets the app keep boosts on time even if the phone's clock is wrong


@router.post("/{profile_id}/sync", response_model=SyncOut)
def sync(profile_id: uuid.UUID, body: SyncIn, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    profile = db.get(Profile, profile_id)
    if profile is None or profile.account_id != account.id:
        raise HTTPException(404, "Profile not found")
    for c in body.changes:
        if len(json.dumps(c.data, separators=(",", ":"))) > MAX_DATA_BYTES:
            raise HTTPException(413, f"Record {c.kind}/{c.key} is too large")
        if not c.deleted and out_of_bounds(c.kind, c.data):
            raise HTTPException(422, f"Record {c.kind}/{c.key} is out of bounds")

    # Serialize writers per profile so seq values are unique and increasing.
    counter = db.execute(select(SyncCounter).where(SyncCounter.profile_id == profile_id).with_for_update()).scalar_one_or_none()
    if counter is None:
        counter = SyncCounter(profile_id=profile_id, value=0)
        db.add(counter)
        db.flush()
    applied = ignored = 0
    for c in body.changes:
        row = db.get(ProgressRecord, (profile_id, c.kind, c.key))
        if row is not None and c.kind in MERGED and not row.deleted and not c.deleted:
            old, new = (row.data or {}, c.data) if c.ts >= row.client_ts else (c.data, row.data or {})
            merged = merge_data(c.kind, old, new)
            if merged == row.data:
                ignored += 1
                continue
            counter.value += 1
            row.data, row.client_ts, row.seq = merged, max(row.client_ts, c.ts), counter.value
            applied += 1
            continue
        if row is not None and (c.kind in APPEND_ONLY or c.ts <= row.client_ts):
            ignored += 1
            continue
        counter.value += 1
        if row is None:
            db.add(ProgressRecord(profile_id=profile_id, kind=c.kind, key=c.key, data=c.data, deleted=c.deleted,
                                  client_ts=c.ts, seq=counter.value))
        else:
            row.data, row.deleted, row.client_ts, row.seq = ({} if c.deleted else c.data), c.deleted, c.ts, counter.value
        applied += 1
    db.flush()
    rows = db.scalars(select(ProgressRecord).where(ProgressRecord.profile_id == profile_id, ProgressRecord.seq > body.since)
                      .order_by(ProgressRecord.seq).limit(PAGE + 1)).all()
    more = len(rows) > PAGE
    rows = rows[:PAGE]
    out = SyncOut(seq=rows[-1].seq if more else counter.value, more=more, applied=applied, ignored=ignored, server_time=int(time.time() * 1000),
                  changes=[ChangeOut(kind=r.kind, key=r.key, data=r.data, deleted=r.deleted, ts=r.client_ts, seq=r.seq) for r in rows])
    db.commit()
    return out
