from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, Response, status
from pydantic import BaseModel, EmailStr, Field
from sqlalchemy import select, update
from sqlalchemy.orm import Session

from ..deps import Services, current_account, db_session, rate_limit, require_language, services
from ..models import Account, Profile, RefreshToken
from ..security import create_access_token, hash_password, hash_refresh_token, new_refresh_token, verify_password
from .schemas import AccountOut, LANG_PATTERN, account_out

router = APIRouter(prefix="/v1", tags=["auth"])


class RegisterIn(BaseModel):
    email: EmailStr
    password: str = Field(min_length=10, max_length=200)
    display_name: str = Field(min_length=1, max_length=60)
    native_lang: str = Field(default="en", pattern=LANG_PATTERN)


class LoginIn(BaseModel):
    email: EmailStr
    password: str = Field(max_length=200)


class RefreshIn(BaseModel):
    refresh_token: str = Field(min_length=20, max_length=200)


class TokensOut(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"
    expires_in: int
    account: AccountOut


def _issue(db: Session, svc: Services, account: Account, family: uuid.UUID | None = None) -> TokensOut:
    token, digest = new_refresh_token()
    db.add(RefreshToken(account_id=account.id, token_hash=digest, family_id=family or uuid.uuid4(),
                        expires_at=datetime.now(timezone.utc) + timedelta(days=svc.settings.refresh_token_days)))
    db.commit()
    s = svc.settings
    access = create_access_token(account.id, account.role, s.jwt_secret.get_secret_value(), s.access_token_minutes)
    return TokensOut(access_token=access, refresh_token=token, expires_in=s.access_token_minutes * 60,
                     account=account_out(account))


@router.post("/auth/register", response_model=TokensOut, status_code=201,
             dependencies=[Depends(rate_limit("auth", "auth_rate_limit_per_minute"))])
def register(body: RegisterIn, db: Session = Depends(db_session), svc: Services = Depends(services)):
    email = body.email.lower()
    require_language(svc, body.native_lang, "native_lang")
    if db.scalar(select(Account).where(Account.email == email)):
        raise HTTPException(status.HTTP_409_CONFLICT, "An account with this email already exists")
    account = Account(email=email, password_hash=hash_password(body.password))
    account.profiles.append(Profile(display_name=body.display_name.strip(), native_lang=body.native_lang))
    db.add(account)
    db.flush()
    return _issue(db, svc, account)


@router.post("/auth/login", response_model=TokensOut,
             dependencies=[Depends(rate_limit("auth", "auth_rate_limit_per_minute"))])
def login(body: LoginIn, db: Session = Depends(db_session), svc: Services = Depends(services)):
    account = db.scalar(select(Account).where(Account.email == body.email.lower()))
    # Same error for unknown email and wrong password.
    if account is None or account.deleted_at is not None or not verify_password(account.password_hash, body.password):
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Email or password is incorrect")
    return _issue(db, svc, account)


@router.post("/auth/refresh", response_model=TokensOut,
             dependencies=[Depends(rate_limit("auth-refresh"))])
def refresh(body: RefreshIn, db: Session = Depends(db_session), svc: Services = Depends(services)):
    row = db.scalar(select(RefreshToken).where(RefreshToken.token_hash == hash_refresh_token(body.refresh_token)))
    now = datetime.now(timezone.utc)
    if row is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Session expired")
    if row.revoked_at is not None:
        # Reuse of a rotated token: assume theft and end every session in this chain.
        db.execute(update(RefreshToken).where(RefreshToken.family_id == row.family_id, RefreshToken.revoked_at.is_(None))
                   .values(revoked_at=now))
        db.commit()
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Session expired")
    if _aware(row.expires_at) <= now:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Session expired")
    account = db.get(Account, row.account_id)
    if account is None or account.deleted_at is not None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Session expired")
    row.revoked_at = now
    return _issue(db, svc, account, family=row.family_id)


@router.post("/auth/logout", status_code=204)
def logout(body: RefreshIn, db: Session = Depends(db_session)):
    row = db.scalar(select(RefreshToken).where(RefreshToken.token_hash == hash_refresh_token(body.refresh_token)))
    if row is not None and row.revoked_at is None:
        row.revoked_at = datetime.now(timezone.utc)
        db.commit()
    return Response(status_code=204)


@router.get("/me", response_model=AccountOut)
def me(account: Account = Depends(current_account)):
    return account_out(account)


@router.delete("/me", status_code=204)
def delete_me(account: Account = Depends(current_account), db: Session = Depends(db_session)):
    """GDPR erasure: removes the account and, by cascade, profiles, progress, consents and tokens."""
    db.delete(db.merge(account))
    db.commit()
    return Response(status_code=204)


def _aware(dt: datetime) -> datetime:
    return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)  # SQLite returns naive datetimes
