from __future__ import annotations

import uuid
from datetime import datetime

from pydantic import BaseModel

from ..models import Account, Profile

LANG_PATTERN = r"^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$"  # BCP 47 subset


class ProfileOut(BaseModel):
    id: uuid.UUID
    display_name: str
    kind: str
    native_lang: str
    ui_lang: str
    translation_lang: str  # effective value (falls back to native_lang)
    pronunciation_lang: str
    created_at: datetime


class AccountOut(BaseModel):
    id: uuid.UUID
    email: str
    role: str
    profiles: list[ProfileOut]


def profile_out(p: Profile) -> ProfileOut:
    return ProfileOut(id=p.id, display_name=p.display_name, kind=p.kind, native_lang=p.native_lang,
                      ui_lang=p.ui_lang, translation_lang=p.translation_lang or p.native_lang,
                      pronunciation_lang=p.pronunciation_lang or p.native_lang, created_at=p.created_at)


def account_out(a: Account) -> AccountOut:
    return AccountOut(id=a.id, email=a.email, role=a.role,
                      profiles=[profile_out(p) for p in sorted(a.profiles, key=lambda p: p.created_at)])
