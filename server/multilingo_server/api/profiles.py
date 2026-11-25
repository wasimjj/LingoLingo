"""Profiles (family members under one account), consents and progress sync."""
from __future__ import annotations

import json
import uuid
from datetime import datetime, timezone
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Response, status
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.orm import Session

from ..deps import Services, current_account, db_session, require_language, services
from ..models import Account, Consent, Enrollment, Profile, ProgressSnapshot
from .schemas import LANG_PATTERN, ProfileOut, profile_out

router = APIRouter(prefix="/v1/profiles", tags=["profiles"])

MAX_PROFILES = 6
MAX_SNAPSHOT_BYTES = 1_000_000
CONSENT_KINDS = ("voice_scoring", "voice_retention", "analytics", "ai_chat")


LANG_FIELDS = ("native_lang", "ui_lang", "translation_lang", "pronunciation_lang")


class ProfileIn(BaseModel):
    display_name: str = Field(min_length=1, max_length=60)
    kind: Literal["adult", "child"] = "adult"
    native_lang: str = Field(default="en", pattern=LANG_PATTERN)
    ui_lang: str = Field(default="en", pattern=LANG_PATTERN)
    translation_lang: str | None = Field(default=None, pattern=LANG_PATTERN)
    pronunciation_lang: str | None = Field(default=None, pattern=LANG_PATTERN)


class ProfilePatch(BaseModel):
    display_name: str | None = Field(default=None, min_length=1, max_length=60)
    native_lang: str | None = Field(default=None, pattern=LANG_PATTERN)
    ui_lang: str | None = Field(default=None, pattern=LANG_PATTERN)
    translation_lang: str | None = Field(default=None, pattern=LANG_PATTERN)
    pronunciation_lang: str | None = Field(default=None, pattern=LANG_PATTERN)


class EnrollmentIn(BaseModel):
    explain_lang: str = Field(pattern=LANG_PATTERN)
    start_level: int = Field(default=1, ge=1, le=100)
    placement_cefr: str | None = Field(default=None, max_length=8)
    active: bool = True


class EnrollmentOut(BaseModel):
    course_id: str
    target_lang: str | None
    explain_lang: str
    start_level: int
    placement_cefr: str | None
    active: bool


def _check_langs(svc: Services, values: dict) -> None:
    for f in LANG_FIELDS:
        if values.get(f):
            require_language(svc, values[f], f)


class ConsentIn(BaseModel):
    consents: dict[Literal["voice_scoring", "voice_retention", "analytics", "ai_chat"], bool]


class SnapshotIn(BaseModel):
    base_version: int = Field(ge=0)
    schema_id: str = Field(alias="schema", min_length=1, max_length=32)
    data: dict


class SnapshotOut(BaseModel):
    version: int
    schema_id: str = Field(serialization_alias="schema")
    data: dict
    updated_at: datetime | None


def _owned(db: Session, account: Account, profile_id: uuid.UUID) -> Profile:
    p = db.get(Profile, profile_id)
    if p is None or p.account_id != account.id:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Profile not found")
    return p


@router.get("", response_model=list[ProfileOut])
def list_profiles(account: Account = Depends(current_account), db: Session = Depends(db_session)):
    rows = db.scalars(select(Profile).where(Profile.account_id == account.id).order_by(Profile.created_at))
    return [profile_out(p) for p in rows]


@router.post("", response_model=ProfileOut, status_code=201)
def create_profile(body: ProfileIn, account: Account = Depends(current_account), db: Session = Depends(db_session),
                   svc: Services = Depends(services)):
    _check_langs(svc, body.model_dump())
    count = len(db.scalars(select(Profile.id).where(Profile.account_id == account.id)).all())
    if count >= MAX_PROFILES:
        raise HTTPException(status.HTTP_409_CONFLICT, f"An account can have at most {MAX_PROFILES} profiles")
    p = Profile(account_id=account.id, **body.model_dump())
    db.add(p)
    db.flush()
    if p.kind == "child":  # children start with every optional processing switched off
        for kind in CONSENT_KINDS:
            db.add(Consent(profile_id=p.id, kind=kind, granted=False))
    db.commit()
    return profile_out(p)


@router.patch("/{profile_id}", response_model=ProfileOut)
def patch_profile(profile_id: uuid.UUID, body: ProfilePatch, account: Account = Depends(current_account),
                  db: Session = Depends(db_session), svc: Services = Depends(services)):
    p = _owned(db, account, profile_id)
    changes = body.model_dump(exclude_none=True)
    _check_langs(svc, changes)
    for k, v in changes.items():
        setattr(p, k, v)
    db.commit()
    return profile_out(p)


@router.delete("/{profile_id}", status_code=204)
def delete_profile(profile_id: uuid.UUID, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    p = _owned(db, account, profile_id)
    remaining = db.scalars(select(Profile.id).where(Profile.account_id == account.id)).all()
    if len(remaining) <= 1:
        raise HTTPException(status.HTTP_409_CONFLICT, "Delete the account instead of its last profile")
    db.delete(p)
    db.commit()
    return Response(status_code=204)


@router.get("/{profile_id}/consents", response_model=dict[str, bool])
def get_consents(profile_id: uuid.UUID, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    _owned(db, account, profile_id)
    rows = {c.kind: c.granted for c in db.scalars(select(Consent).where(Consent.profile_id == profile_id))}
    return {k: rows.get(k, False) for k in CONSENT_KINDS}


@router.put("/{profile_id}/consents", response_model=dict[str, bool])
def put_consents(profile_id: uuid.UUID, body: ConsentIn, account: Account = Depends(current_account),
                 db: Session = Depends(db_session)):
    _owned(db, account, profile_id)
    for kind, granted in body.consents.items():
        row = db.get(Consent, (profile_id, kind))
        if row is None:
            db.add(Consent(profile_id=profile_id, kind=kind, granted=granted))
        else:
            row.granted = granted
    db.commit()
    return get_consents(profile_id, account, db)


@router.get("/{profile_id}/progress", response_model=SnapshotOut, response_model_by_alias=True)
def get_progress(profile_id: uuid.UUID, account: Account = Depends(current_account), db: Session = Depends(db_session)):
    _owned(db, account, profile_id)
    snap = db.get(ProgressSnapshot, profile_id)
    if snap is None:
        return SnapshotOut(version=0, schema_id="none", data={}, updated_at=None)
    return SnapshotOut(version=snap.version, schema_id=snap.schema, data=snap.data, updated_at=snap.updated_at)


@router.put("/{profile_id}/progress", response_model=SnapshotOut, response_model_by_alias=True)
def put_progress(profile_id: uuid.UUID, body: SnapshotIn, account: Account = Depends(current_account),
                 db: Session = Depends(db_session)):
    """Optimistic concurrency: the write succeeds only if base_version matches the stored version.

    On 409 the response carries the server copy; the client merges and retries with the new version.
    """
    _owned(db, account, profile_id)
    if len(json.dumps(body.data, separators=(",", ":"))) > MAX_SNAPSHOT_BYTES:
        raise HTTPException(413, "Progress document is too large")
    snap = db.get(ProgressSnapshot, profile_id)
    current = snap.version if snap else 0
    if body.base_version != current:
        out = SnapshotOut(version=current, schema_id=snap.schema if snap else "none",
                          data=snap.data if snap else {}, updated_at=snap.updated_at if snap else None)
        return JSONResponse(status_code=409, content=out.model_dump(mode="json", by_alias=True))
    now = datetime.now(timezone.utc)
    if snap is None:
        snap = ProgressSnapshot(profile_id=profile_id, version=1, schema=body.schema_id, data=body.data, updated_at=now)
        db.add(snap)
    else:
        snap.version += 1
        snap.schema, snap.data, snap.updated_at = body.schema_id, body.data, now
    db.commit()
    return SnapshotOut(version=snap.version, schema_id=snap.schema, data=snap.data, updated_at=snap.updated_at)


# --- enrollments: which courses (learning languages) a profile studies, and in which explanation language

def _enrollment_out(svc: Services, e: Enrollment) -> EnrollmentOut:
    course = svc.catalog.courses.get(e.course_id)
    return EnrollmentOut(course_id=e.course_id, target_lang=course["target"] if course else None,
                         explain_lang=e.explain_lang, start_level=e.start_level,
                         placement_cefr=e.placement_cefr, active=e.active)


@router.get("/{profile_id}/enrollments", response_model=list[EnrollmentOut])
def list_enrollments(profile_id: uuid.UUID, account: Account = Depends(current_account),
                     db: Session = Depends(db_session), svc: Services = Depends(services)):
    _owned(db, account, profile_id)
    rows = db.scalars(select(Enrollment).where(Enrollment.profile_id == profile_id).order_by(Enrollment.created_at))
    return [_enrollment_out(svc, e) for e in rows]


@router.put("/{profile_id}/enrollments/{course_id}", response_model=EnrollmentOut)
def put_enrollment(profile_id: uuid.UUID, course_id: str, body: EnrollmentIn, account: Account = Depends(current_account),
                   db: Session = Depends(db_session), svc: Services = Depends(services)):
    """Enrolls (or updates) a profile in a course. The explanation language must have a complete pack."""
    _owned(db, account, profile_id)
    catalog = svc.catalog
    if course_id not in catalog.courses:
        raise HTTPException(status.HTTP_404_NOT_FOUND, f"Unknown course '{course_id}'")
    require_language(svc, body.explain_lang, "explain_lang")
    available = catalog.explain_langs(course_id)
    if body.explain_lang not in available:
        raise HTTPException(422, f"Course '{course_id}' is not available in '{body.explain_lang}' yet "
                                 f"(available: {', '.join(available) or 'none'})")
    row = db.get(Enrollment, (profile_id, course_id))
    if row is None:
        row = Enrollment(profile_id=profile_id, course_id=course_id, **body.model_dump())
        db.add(row)
    else:
        for k, v in body.model_dump().items():
            setattr(row, k, v)
    db.commit()
    return _enrollment_out(svc, row)


@router.delete("/{profile_id}/enrollments/{course_id}", status_code=204)
def delete_enrollment(profile_id: uuid.UUID, course_id: str, account: Account = Depends(current_account),
                      db: Session = Depends(db_session)):
    _owned(db, account, profile_id)
    row = db.get(Enrollment, (profile_id, course_id))
    if row is not None:
        db.delete(row)
        db.commit()
    return Response(status_code=204)
