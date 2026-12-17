"""Weekly leaderboard: opt-in, derived from synced XP, and not breakable by one strange client."""
from datetime import date, timedelta

import pytest
from conftest import auth, register

from multilingo_server.api import leaderboard

MONDAY = date(2026, 12, 14)


@pytest.fixture(autouse=True)
def thursday(monkeypatch):
    monkeypatch.setattr(leaderboard, "_today", lambda: MONDAY + timedelta(days=3))


def player(client, name, *xp, day=MONDAY, joined=True):
    t = register(client, email=f"{name.lower()}@example.com", display_name=name)
    earn(client, t, *xp, day=day)
    if joined:
        put(client, t, True)
    return t


def pid(t):
    return t["account"]["profiles"][0]["id"]


def earn(client, t, *xp, day=MONDAY, key="e"):
    changes = [{"kind": "xp", "key": f"{key}{i}", "ts": 1, "data": {"xp": x, "day": day.isoformat()}} for i, x in enumerate(xp)]
    assert client.post(f"/v1/profiles/{pid(t)}/sync", headers=auth(t), json={"changes": changes}).status_code == 200


def put(client, t, joined):
    return client.put(f"/v1/leaderboard/{pid(t)}", headers=auth(t), json={"joined": joined})


def board(client, t):
    r = client.get(f"/v1/leaderboard/{pid(t)}", headers=auth(t))
    assert r.status_code == 200, r.text
    return r.json()


def names(b):
    return [(r["rank"], r["name"], r["xp"]) for r in b["rows"]]


def test_only_learners_who_joined_are_listed_and_see_the_list(client):
    ana = player(client, "Ana", 40)
    ben = player(client, "Ben", 90, joined=False)
    assert names(board(client, ana)) == [(1, "Ana", 40)]
    assert board(client, ben)["joined"] is False and board(client, ben)["rows"] == []
    put(client, ben, True)
    assert names(board(client, ana)) == [(1, "Ben", 90), (2, "Ana", 40)]
    put(client, ben, False)
    assert names(board(client, ana)) == [(1, "Ana", 40)]


def test_earning_xp_changes_the_rank_and_ids_stay_the_same(client):
    ana, ben = player(client, "Ana", 40), player(client, "Ben", 60)
    before = board(client, ana)
    assert before["to_next"] == 21 and [r["me"] for r in before["rows"]] == [False, True]
    earn(client, ana, 30, key="more")
    after = board(client, ana)
    assert names(after) == [(1, "Ana", 70), (2, "Ben", 60)] and after["to_next"] is None
    assert {r["name"]: r["id"] for r in before["rows"]} == {r["name"]: r["id"] for r in after["rows"]}
    assert pid(ana) not in str(after) and pid(ben) not in str(after)


def test_only_this_week_counts(client):
    ana = player(client, "Ana", 500, day=MONDAY - timedelta(days=1))
    earn(client, ana, 10, day=MONDAY + timedelta(days=6), key="sunday")
    earn(client, ana, 10, day=MONDAY + timedelta(days=7), key="next")
    assert names(board(client, ana)) == [(1, "Ana", 10)]


def test_a_strange_event_neither_breaks_nor_wins_the_board(client):
    ana = player(client, "Ana", 300, 300)
    player(client, "Eve", 10**12, "lots", None, -50, True, 1.5)
    assert names(board(client, ana)) == [(1, "Ana", 600), (2, "Eve", leaderboard.MAX_EVENT)]


def test_equal_xp_keeps_the_order_of_joining(client):
    player(client, "Zoe", 50)
    ana = player(client, "Ana", 50)
    assert names(board(client, ana)) == [(1, "Zoe", 50), (2, "Ana", 50)] and board(client, ana)["to_next"] == 1


def test_a_long_board_sends_the_top_and_the_learners_neighbours(client):
    everyone = [player(client, f"P{i:02d}", 100 - i) for i in range(20)]
    b = board(client, everyone[15])
    assert [r["rank"] for r in b["rows"]] == [*range(1, 11), *range(13, 20)] and b["players"] == 20


def test_child_profiles_and_other_accounts_are_refused(client):
    ana = player(client, "Ana", 10)
    child = client.post("/v1/profiles", headers=auth(ana), json={"display_name": "Kid", "kind": "child"}).json()["id"]
    assert client.put(f"/v1/leaderboard/{child}", headers=auth(ana), json={"joined": True}).status_code == 403
    ben = player(client, "Ben", 10)
    assert client.get(f"/v1/leaderboard/{pid(ana)}", headers=auth(ben)).status_code == 404
    assert client.get(f"/v1/leaderboard/{pid(ana)}").status_code == 401
