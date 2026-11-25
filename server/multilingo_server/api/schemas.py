from __future__ import annotations

import uuid
from datetime import datetime

from pydantic import BaseModel

from ..models import Account, Profile

LANG_PATTERN = r"^[a-z]{2,3}(-[A-Z]{2})?$"


class ProfileOut(BaseModel):
    id: uuid.UUID
    display_name: str
    kind: str
    native_lang: str
    ui_lang: str
    created_at: datetime


class AccountOut(BaseModel):
    id: uuid.UUID
    email: str
    role: str
    profiles: list[ProfileOut]


def profile_out(p: Profile) -> ProfileOut:
    return ProfileOut(id=p.id, display_name=p.display_name, kind=p.kind, native_lang=p.native_lang,
                      ui_lang=p.ui_lang, created_at=p.created_at)


def account_out(a: Account) -> AccountOut:
    return AccountOut(id=a.id, email=a.email, role=a.role,
                      profiles=[profile_out(p) for p in sorted(a.profiles, key=lambda p: p.created_at)])
