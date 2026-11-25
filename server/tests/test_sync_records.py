"""WP6: granular sync is reliable — no lost work, no resurrected deletions, idempotent."""
from conftest import auth, register


def _sync(client, t, since=0, changes=()):
    pid = t["account"]["profiles"][0]["id"]
    r = client.post(f"/v1/profiles/{pid}/sync", headers=auth(t), json={"since": since, "changes": list(changes)})
    assert r.status_code == 200, r.text
    return r.json()


def ch(kind, key, ts, data=None, deleted=False):
    return {"kind": kind, "key": key, "ts": ts, "data": data or {}, "deleted": deleted}


def test_two_devices_converge_and_deleted_mistakes_stay_deleted(client):
    t = register(client)
    # Phone records a mistake and a lesson.
    a = _sync(client, t, 0, [ch("mistake", "fr.v.bonjour", 100, {"count": 1}), ch("lesson", "fr.l01.u1.k1", 100, {"best": 90})])
    assert a["applied"] == 2 and a["seq"] == 2
    # Tablet pulls, then the learner clears the mistake on the tablet (tombstone).
    b = _sync(client, t, 0)
    assert {c["key"] for c in b["changes"]} == {"fr.v.bonjour", "fr.l01.u1.k1"}
    _sync(client, t, b["seq"], [ch("mistake", "fr.v.bonjour", 200, deleted=True)])
    # The phone, still offline-stale, re-sends its old version of the mistake: it loses (older timestamp).
    c = _sync(client, t, a["seq"], [ch("mistake", "fr.v.bonjour", 150, {"count": 2})])
    assert c["ignored"] == 1
    m = next(x for x in c["changes"] if x["key"] == "fr.v.bonjour")
    assert m["deleted"] is True and m["data"] == {}


def test_newer_change_wins_and_older_is_ignored(client):
    t = register(client)
    _sync(client, t, 0, [ch("srs", "fr.v.merci", 500, {"interval": 3})])
    r = _sync(client, t, 0, [ch("srs", "fr.v.merci", 400, {"interval": 1}), ch("srs", "fr.v.merci", 600, {"interval": 7})])
    assert r["applied"] == 1 and r["ignored"] == 1
    assert r["changes"][-1]["data"] == {"interval": 7}


def test_xp_events_are_append_only_and_sync_is_idempotent(client):
    t = register(client)
    ev = [ch("xp", "evt-1", 10, {"xp": 10, "day": "2026-11-25"}), ch("xp", "evt-2", 20, {"xp": 15, "day": "2026-11-25"})]
    first = _sync(client, t, 0, ev)
    again = _sync(client, t, first["seq"], ev + [ch("xp", "evt-1", 99, {"xp": 999, "day": "2026-11-25"})])
    assert again["applied"] == 0 and again["ignored"] == 3 and again["changes"] == []
    total = sum(c["data"]["xp"] for c in _sync(client, t, 0)["changes"] if c["kind"] == "xp")
    assert total == 25


def test_incremental_pull_and_paging(client):
    t = register(client)
    s1 = _sync(client, t, 0, [ch("lesson", f"l{i}", i + 1) for i in range(5)])
    s2 = _sync(client, t, s1["seq"], [ch("lesson", "l9", 50)])
    assert [c["key"] for c in s2["changes"]] == ["l9"]
    assert _sync(client, t, s2["seq"])["changes"] == []


def test_validation_and_isolation(client):
    a = register(client)
    b = register(client, email="ben@example.com")
    pid_a = a["account"]["profiles"][0]["id"]
    assert client.post(f"/v1/profiles/{pid_a}/sync", headers=auth(b), json={"changes": []}).status_code == 404
    bad_kind = {"since": 0, "changes": [ch("hack", "x", 1)]}
    assert client.post(f"/v1/profiles/{pid_a}/sync", headers=auth(a), json=bad_kind).status_code == 422
    big = {"since": 0, "changes": [ch("pref", "x", 1, {"blob": "x" * 5000})]}
    assert client.post(f"/v1/profiles/{pid_a}/sync", headers=auth(a), json=big).status_code == 413


def test_account_deletion_removes_records(client):
    t = register(client)
    _sync(client, t, 0, [ch("lesson", "x", 1)])
    assert client.delete("/v1/me", headers=auth(t)).status_code == 204
    t2 = register(client)
    assert _sync(client, t2, 0)["changes"] == []
