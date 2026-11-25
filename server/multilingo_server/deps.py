"""Shared FastAPI dependencies: services container, DB session, auth and rate limits."""
from __future__ import annotations

import uuid
from collections.abc import Iterator
from dataclasses import dataclass

import jwt
from fastapi import Depends, HTTPException, Request, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from .catalog import Catalog, CatalogStore
from .packs import PackStore
from .config import Settings
from .db import Database
from .models import Account
from .providers.llm.registry import LlmSelection
from .ratelimit import RateLimiter
from .security import decode_access_token


@dataclass
class Services:
    settings: Settings
    db: Database
    limiter: RateLimiter
    llm: LlmSelection
    catalog_store: CatalogStore
    pack_store: PackStore

    @property
    def catalog(self) -> Catalog:
        return self.catalog_store.get()


def services(request: Request) -> Services:
    return request.app.state.services


def require_language(svc: Services, code: str, field: str) -> str:
    """Accepts only languages in the registry (when the content index is present)."""
    langs = svc.catalog.languages
    if langs and code not in langs:
        raise HTTPException(422, f"{field}: unknown language '{code}'")
    return code


def db_session(svc: Services = Depends(services)) -> Iterator[Session]:
    yield from svc.db.session()


_bearer = HTTPBearer(auto_error=False)


def current_account(
    creds: HTTPAuthorizationCredentials | None = Depends(_bearer),
    svc: Services = Depends(services),
    db: Session = Depends(db_session),
) -> Account:
    if creds is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Not signed in", headers={"WWW-Authenticate": "Bearer"})
    try:
        payload = decode_access_token(creds.credentials, svc.settings.jwt_secret.get_secret_value())
        account_id = uuid.UUID(payload["sub"])
    except (jwt.InvalidTokenError, ValueError, KeyError):
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Session expired", headers={"WWW-Authenticate": "Bearer"}) from None
    account = db.get(Account, account_id)
    if account is None or account.deleted_at is not None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Account not found")
    return account


def rate_limit(scope: str, per_minute_attr: str = "rate_limit_per_minute"):
    """Dependency factory: limits by client IP for anonymous scopes."""

    def _dep(request: Request, svc: Services = Depends(services)) -> None:
        limit = getattr(svc.settings, per_minute_attr)
        ip = request.client.host if request.client else "unknown"
        allowed, reset_in = svc.limiter.hit(f"{scope}:{ip}", limit)
        if not allowed:
            raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Too many requests", headers={"Retry-After": str(reset_in)})

    return _dep
