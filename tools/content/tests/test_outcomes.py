"""Owner review: one outcome at a time, bound to the wording the owner saw."""
import pytest

import compile as cc
import outcomes as oc

YAML = """# comment stays
fr.l01:
  title: One
  goals:
    - {id: g1, review: draft_ai, text: "Say: \\"hi\\"", suggest: "Say hi", why: "Simpler"}
    - {id: g2, review: draft_ai, text: "Name — it"}
fr.l01.u1:
  goals:
    - {id: g1, review: draft_ai, text: "Unit goal"}
"""


@pytest.fixture
def root(tmp_path):
    d = tmp_path / "fr" / "i18n" / "en"
    d.mkdir(parents=True)
    (d / "a.yaml").write_text(YAML, encoding="utf-8", newline="\n")
    return tmp_path


def text(root):
    return (root / "fr/i18n/en/a.yaml").read_bytes().decode("utf-8")


def ref(item, gid, wording):
    return f"en:{item}#{gid}@{cc.text_hash(wording)}"


def test_approving_one_outcome_changes_only_its_line(root):
    oc.apply(root, "approve", [ref("fr.l01.u1", "g1", "Unit goal")])
    old, new = YAML.split("\n"), text(root).split("\n")
    assert [i for i in range(len(old)) if old[i] != new[i]] == [8]
    assert "review: reviewed" in new[8] and len(old) == len(new)


def test_current_or_suggested_wording_is_approved_as_seen(root):
    oc.apply(root, "approve", [ref("fr.l01", "g1", "Say hi")])
    assert 'text: "Say hi"}' in text(root) and "suggest" not in text(root)


def test_keeping_the_current_wording_drops_the_suggestion(root):
    oc.apply(root, "approve", [ref("fr.l01", "g1", 'Say: "hi"')])
    assert "Say hi" not in text(root) and 'Say: \\"hi\\"' in text(root)


@pytest.mark.parametrize("bad", ["en:fr.l01#g2@000000000000", "en:fr.l01#g9@000000000000", "en:fr.l01", "fr.l01#g2"])
def test_a_bad_reference_changes_nothing_at_all(root, bad):
    with pytest.raises(ValueError):
        oc.apply(root, "approve", [ref("fr.l01", "g1", "Say hi"), bad])
    assert text(root) == YAML


def test_publish_needs_review_first_and_withdraw_returns_to_draft(root):
    r = ref("fr.l01", "g2", "Name — it")
    with pytest.raises(ValueError, match="must be reviewed"):
        oc.apply(root, "publish", [r])
    oc.apply(root, "approve", [r])
    oc.apply(root, "publish", [r])
    assert "review: published" in text(root)
    oc.apply(root, "withdraw", [r])
    assert "review: draft_human" in text(root) and "approved" not in text(root)


def test_editing_an_approved_wording_or_approving_by_hand_is_an_error():
    rep = cc.Report()
    ok = {"id": "g1", "text": "A", "review": "reviewed", "approved": cc.text_hash("A")}
    assert len(cc.normalise_goals([ok], "x", rep)) == 1 and not rep.errors
    assert cc.normalise_goals([{**ok, "text": "B"}, {"text": "C", "review": "published"}], "x", rep) == []
    assert len(rep.errors) == 2 and "not the approved one" in rep.errors[0]


def test_outcome_ids_are_unique():
    rep = cc.Report()
    cc.normalise_goals([{"id": "g1", "text": "A"}, {"id": "g1", "text": "B"}], "x", rep)
    assert "must be unique" in rep.errors[0]


def test_suggestions_never_reach_a_pack_and_the_page_lists_every_outcome():
    loaded = []
    rep = cc.Report()
    cc.compile_all(cc.REPO / "content", None, rep, loaded=loaded)
    assert rep.errors == []
    fr = next(c for c in loaded if c.id == "fr")
    html = oc.page(loaded)
    packs = [p for _, p in fr.build_packs("en")]
    for iid in [i["id"] for lv in fr.levels for i in [lv] + lv["units"]]:
        goals = cc.normalise_goals(fr.overlays["en"][iid].get("goals"), iid, cc.Report())
        assert goals, f"{iid} has no outcomes"
        assert all(f"en:{iid}#{g['id']}" in html for g in goals if g["review"] not in cc.APPROVED)
    for p in packs:
        for lv in p["levels"]:
            assert all(set(o) == {"text", "review"} for i in [lv] + lv["units"] for o in i["outcomes"])
