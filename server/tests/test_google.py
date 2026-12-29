"""Google sign-in. Tokens are signed with a throwaway key that stands in for Google's."""
import time
from types import SimpleNamespace

import jwt
import pytest
from conftest import auth, register
from cryptography.hazmat.primitives.asymmetric import rsa

from multilingo_server import security

KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
APP = "speako.apps.googleusercontent.com"


@pytest.fixture(autouse=True)
def google(client, monkeypatch):
    client.app.state.services.settings.google_client_id = APP
    keys = SimpleNamespace(get_signing_key_from_jwt=lambda _: SimpleNamespace(key=KEY.public_key()))
    monkeypatch.setattr(security, "_google_keys", keys)


def token(key=KEY, **extra):
    claims = {"iss": "https://accounts.google.com", "aud": APP, "sub": "g-1", "email": "Ana@gmail.com",
              "email_verified": True, "name": "Ana", "exp": int(time.time()) + 600, **extra}
    return jwt.encode(claims, key, algorithm="RS256")


def sign_in(client, **extra):
    return client.post("/v1/auth/google", json={"id_token": token(**extra), "native_lang": "ur"})


def test_first_time_creates_then_signs_in_even_after_an_email_change(client):
    first = sign_in(client)
    assert first.status_code == 200, first.text
    account = first.json()["account"]
    assert account["email"] == "ana@gmail.com" and account["profiles"][0]["native_lang"] == "ur"
    assert client.get("/v1/me", headers=auth(first.json())).status_code == 200
    again = sign_in(client, email="new@gmail.com")
    assert again.json()["account"]["id"] == account["id"]


@pytest.mark.parametrize("bad", [
    {"aud": "another-app"}, {"iss": "https://evil.example"}, {"exp": 1}, {"email_verified": False}, {"email": ""},
    {"key": rsa.generate_private_key(public_exponent=65537, key_size=2048)},
])
def test_bad_tokens_are_refused(client, bad):
    assert sign_in(client, **bad).status_code == 401


def test_linking_ends_the_old_password_and_sessions(client):
    old = register(client, email="ana@gmail.com")
    linked = sign_in(client)
    assert linked.json()["account"]["id"] == old["account"]["id"]
    assert client.post("/v1/auth/login", json={"email": "ana@gmail.com", "password": "correct horse 1"}).status_code == 401
    assert client.post("/v1/auth/refresh", json={"refresh_token": old["refresh_token"]}).status_code == 401


def test_an_address_google_does_not_run_is_not_linked(client):
    register(client, email="ana@example.com")
    assert sign_in(client, email="ana@example.com").status_code == 409


def test_off_without_a_client_id(client):
    client.app.state.services.settings.google_client_id = ""
    assert sign_in(client).status_code == 404
