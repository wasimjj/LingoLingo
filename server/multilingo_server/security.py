"""Password hashing (argon2id), JWT access tokens and rotating refresh tokens."""
from __future__ import annotations

import hashlib
import secrets
import uuid
from datetime import datetime, timedelta, timezone

import jwt
from argon2 import PasswordHasher
from argon2.exceptions import InvalidHashError, VerificationError

_hasher = PasswordHasher()
ALGORITHM = "HS256"


def hash_password(password: str) -> str:
    return _hasher.hash(password)


def verify_password(password_hash: str, password: str) -> bool:
    try:
        return _hasher.verify(password_hash, password)
    except (VerificationError, InvalidHashError):
        return False


def create_access_token(account_id: uuid.UUID, role: str, secret: str, minutes: int) -> str:
    now = datetime.now(timezone.utc)
    payload = {"sub": str(account_id), "role": role, "iat": now, "exp": now + timedelta(minutes=minutes), "typ": "access"}
    return jwt.encode(payload, secret, algorithm=ALGORITHM)


def decode_access_token(token: str, secret: str) -> dict:
    payload = jwt.decode(token, secret, algorithms=[ALGORITHM], options={"require": ["exp", "sub"]})
    if payload.get("typ") != "access":
        raise jwt.InvalidTokenError("not an access token")
    return payload


GOOGLE_ISSUERS = ["accounts.google.com", "https://accounts.google.com"]
_google_keys = jwt.PyJWKClient("https://www.googleapis.com/oauth2/v3/certs", timeout=10)


def decode_google_token(token: str, client_id: str) -> dict:
    """The person Google signed in. Raises jwt.PyJWTError for a token that is forged, expired or made for another app."""
    key = _google_keys.get_signing_key_from_jwt(token).key
    return jwt.decode(token, key, algorithms=["RS256"], audience=client_id, issuer=GOOGLE_ISSUERS,
                      options={"require": ["exp", "sub", "aud", "iss"]})


def new_refresh_token() -> tuple[str, str]:
    """Returns (token for the client, sha256 hash to store)."""
    token = secrets.token_urlsafe(48)
    return token, hash_refresh_token(token)


def hash_refresh_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()
