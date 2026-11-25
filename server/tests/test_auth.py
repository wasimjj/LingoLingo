from datetime import datetime, timedelta, timezone

from conftest import auth, register

from multilingo_server.security import create_access_token


def test_register_login_me(client):
    t = register(client, native_lang="ur")
    assert t["account"]["email"] == "ana@example.com"
    assert t["account"]["profiles"][0]["native_lang"] == "ur"
    me = client.get("/v1/me", headers=auth(t))
    assert me.status_code == 200 and me.json()["email"] == "ana@example.com"

    login = client.post("/v1/auth/login", json={"email": "ANA@example.com", "password": "correct horse 1"})
    assert login.status_code == 200


def test_duplicate_email_and_weak_password_rejected(client):
    register(client)
    assert client.post("/v1/auth/register", json={"email": "ana@example.com", "password": "correct horse 1",
                                                 "display_name": "X"}).status_code == 409
    assert client.post("/v1/auth/register", json={"email": "b@example.com", "password": "short",
                                                 "display_name": "X"}).status_code == 422


def test_wrong_password_and_unknown_email_look_the_same(client):
    register(client)
    a = client.post("/v1/auth/login", json={"email": "ana@example.com", "password": "wrong password!"})
    b = client.post("/v1/auth/login", json={"email": "nobody@example.com", "password": "wrong password!"})
    assert a.status_code == b.status_code == 401
    assert a.json() == b.json()


def test_protected_routes_need_valid_token(client, settings):
    assert client.get("/v1/me").status_code == 401
    assert client.get("/v1/me", headers={"Authorization": "Bearer garbage"}).status_code == 401
    t = register(client)
    expired = create_access_token(__import__("uuid").UUID(t["account"]["id"]), "user",
                                  settings.jwt_secret.get_secret_value(), minutes=-1)
    assert client.get("/v1/me", headers={"Authorization": f"Bearer {expired}"}).status_code == 401


def test_refresh_rotates_and_reuse_revokes_family(client):
    t = register(client)
    r1 = client.post("/v1/auth/refresh", json={"refresh_token": t["refresh_token"]})
    assert r1.status_code == 200
    new = r1.json()
    assert new["refresh_token"] != t["refresh_token"]
    # Reusing the old (rotated) token is treated as theft: it fails and kills the newer token too.
    assert client.post("/v1/auth/refresh", json={"refresh_token": t["refresh_token"]}).status_code == 401
    assert client.post("/v1/auth/refresh", json={"refresh_token": new["refresh_token"]}).status_code == 401


def test_logout_revokes_refresh_token(client):
    t = register(client)
    assert client.post("/v1/auth/logout", json={"refresh_token": t["refresh_token"]}).status_code == 204
    assert client.post("/v1/auth/refresh", json={"refresh_token": t["refresh_token"]}).status_code == 401


def test_delete_account_erases_everything(client):
    t = register(client)
    pid = t["account"]["profiles"][0]["id"]
    client.put(f"/v1/profiles/{pid}/progress", headers=auth(t), json={"base_version": 0, "schema": "v1", "data": {"a": 1}})
    assert client.delete("/v1/me", headers=auth(t)).status_code == 204
    assert client.get("/v1/me", headers=auth(t)).status_code == 401
    assert client.post("/v1/auth/login", json={"email": "ana@example.com", "password": "correct horse 1"}).status_code == 401
    register(client)  # the email can be used again


def test_auth_rate_limit(settings):
    from fastapi.testclient import TestClient

    from multilingo_server.main import create_app

    settings.auth_rate_limit_per_minute = 3
    from multilingo_server.db import Base

    app = create_app(settings)
    with TestClient(app) as c:
        Base.metadata.create_all(app.state.services.db.engine)
        codes = [c.post("/v1/auth/login", json={"email": "x@example.com", "password": "p"}).status_code for _ in range(5)]
    assert codes[:3] != [429] * 3 and codes[-1] == 429
