from conftest import auth, register


def test_family_profiles_and_child_defaults(client):
    t = register(client)
    h = auth(t)
    child = client.post("/v1/profiles", headers=h, json={"display_name": "Zara", "kind": "child", "native_lang": "ur"})
    assert child.status_code == 201
    cid = child.json()["id"]
    assert [p["display_name"] for p in client.get("/v1/profiles", headers=h).json()] == ["Ana", "Zara"]
    # Child profiles start with every optional consent off.
    assert client.get(f"/v1/profiles/{cid}/consents", headers=h).json() == {
        "voice_scoring": False, "voice_retention": False, "analytics": False, "ai_chat": False}
    r = client.put(f"/v1/profiles/{cid}/consents", headers=h, json={"consents": {"ai_chat": True}})
    assert r.json()["ai_chat"] is True and r.json()["voice_retention"] is False


def test_profiles_are_private_to_their_account(client):
    a = register(client)
    b = register(client, email="ben@example.com")
    pid = a["account"]["profiles"][0]["id"]
    assert client.get(f"/v1/profiles/{pid}/progress", headers=auth(b)).status_code == 404
    assert client.patch(f"/v1/profiles/{pid}", headers=auth(b), json={"display_name": "x"}).status_code == 404


def test_last_profile_cannot_be_deleted(client):
    t = register(client)
    pid = t["account"]["profiles"][0]["id"]
    assert client.delete(f"/v1/profiles/{pid}", headers=auth(t)).status_code == 409


def test_progress_optimistic_concurrency(client):
    t = register(client)
    h = auth(t)
    pid = t["account"]["profiles"][0]["id"]
    url = f"/v1/profiles/{pid}/progress"
    assert client.get(url, headers=h).json()["version"] == 0

    r1 = client.put(url, headers=h, json={"base_version": 0, "schema": "profile_v1", "data": {"totalXp": 10}})
    assert r1.status_code == 200 and r1.json()["version"] == 1

    # A second device that still thinks version 0 gets a conflict with the server copy.
    stale = client.put(url, headers=h, json={"base_version": 0, "schema": "profile_v1", "data": {"totalXp": 3}})
    assert stale.status_code == 409
    assert stale.json()["data"] == {"totalXp": 10} and stale.json()["version"] == 1

    r2 = client.put(url, headers=h, json={"base_version": 1, "schema": "profile_v1", "data": {"totalXp": 13}})
    assert r2.json()["version"] == 2
    got = client.get(url, headers=h).json()
    assert got["data"] == {"totalXp": 13} and got["schema"] == "profile_v1"


def test_progress_size_limit(client):
    t = register(client)
    pid = t["account"]["profiles"][0]["id"]
    big = {"blob": "x" * 1_100_000}
    r = client.put(f"/v1/profiles/{pid}/progress", headers=auth(t), json={"base_version": 0, "schema": "v", "data": big})
    assert r.status_code == 413
