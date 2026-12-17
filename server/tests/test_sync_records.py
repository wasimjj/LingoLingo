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


def test_best_scores_never_go_down_across_devices(client):
    t = register(client)
    # Phone: perfect score at ts 100. Tablet, later (ts 200), a weaker attempt of the same lesson.
    _sync(client, t, 0, [ch("lesson", "fr|fr.l01.u1.k1", 100, {"n": 2, "best": 100, "last": "2026-11-25"})])
    r = _sync(client, t, 0, [ch("lesson", "fr|fr.l01.u1.k1", 200, {"n": 1, "best": 60, "last": "2026-11-26", "checkpoint": True})])
    got = next(c for c in r["changes"] if c["key"] == "fr|fr.l01.u1.k1")["data"]
    assert got == {"n": 2, "best": 100, "last": "2026-11-26", "checkpoint": True}
    _sync(client, t, 0, [ch("level_test", "fr|1", 300, {"passed": True, "best": 85})])
    r = _sync(client, t, 0, [ch("level_test", "fr|1", 400, {"passed": False, "best": 40})])
    assert next(c for c in r["changes"] if c["kind"] == "level_test")["data"] == {"passed": True, "best": 85}
    _sync(client, t, 0, [ch("achievement", "first_lesson", 10, {"at": "2026-11-20"})])
    r = _sync(client, t, 0, [ch("achievement", "first_lesson", 20, {"at": "2026-11-26"})])
    assert next(c for c in r["changes"] if c["kind"] == "achievement")["data"] == {"at": "2026-11-20"}
    # Re-sending the same data is a no-op.
    again = _sync(client, t, r["seq"], [ch("level_test", "fr|1", 500, {"passed": True, "best": 85})])
    assert again["applied"] == 0 and again["changes"] == []


def test_a_placement_never_moves_back(client):
    t = register(client)
    _sync(client, t, 0, [ch("enrollment", "fr", 100, {"explain": "en", "start": 4, "active": True})])
    r = _sync(client, t, 0, [ch("enrollment", "fr", 200, {"explain": "ur", "start": 1, "active": True})])
    want = {"explain": "ur", "start": 4, "active": True}
    assert next(c for c in r["changes"] if c["kind"] == "enrollment")["data"] == want
    r = _sync(client, t, 0, [ch("enrollment", "fr", 50, {"explain": "de", "start": 2, "active": False})])  # an old change arriving late
    assert next(c for c in r["changes"] if c["kind"] == "enrollment")["data"] == want


def test_rewards_are_add_only_bounded_and_the_server_sends_its_time(client):
    t = register(client)
    r = _sync(client, t, 0, [ch("spark", "lesson|fr|k1", 100, {"n": 5, "reason": "lesson", "day": "2026-12-05"}),
                             ch("boost", "goal|2026-12-05", 100, {"mult": 3, "min": 120, "at": 1, "source": "goal"}),
                             ch("time", "t1", 100, {"ms": 60000, "day": "2026-12-05", "source": "lesson"}),
                             ch("boost_ext", "e1", 100, {"boost": "goal|2026-12-05", "min": 20, "day": "2026-12-05"})])
    assert r["applied"] == 4 and r["server_time"] > 1_700_000_000_000
    again = _sync(client, t, r["seq"], [ch("spark", "lesson|fr|k1", 200, {"n": 50, "reason": "lesson", "day": "2026-12-06"})])
    assert again["applied"] == 0  # a once-only reward cannot be paid again
    for bad in (ch("spark", "x", 1, {"n": 5000}), ch("boost", "y", 1, {"mult": 6, "min": 60}), ch("time", "z", 1, {"ms": 10**9}),
                ch("boost_ext", "w", 1, {"boost": "y", "min": 600})):
        resp = client.post(f"/v1/profiles/{t['account']['profiles'][0]['id']}/sync", json={"since": 0, "changes": [bad]}, headers=auth(t))
        assert resp.status_code == 422
