import copy
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import compile as cc  # noqa: E402
import newsroom  # noqa: E402

REPO = Path(__file__).resolve().parents[3]


def _course():
    rep, loaded = cc.Report(), []
    cc.compile_all(REPO / "content", None, rep, loaded=loaded)
    assert rep.errors == []
    return next(c for c in loaded if c.id == "fr")


def _errors(course, ep):
    course.rep = cc.Report()
    course.episodes = {ep["id"]: ep}
    newsroom.validate_episode(course, ep["id"], ep)
    return course.rep.errors, course.rep.warnings


def test_level_9_episode_is_packed_with_its_level():
    course = _course()
    packs = dict(course.build_packs("en"))
    pack = packs["fr-en-s02"]
    ep = pack["episodes"]["fr.nw.l09"]
    assert next(lv for lv in pack["levels"] if lv["ordinal"] == 9)["episode"] == "fr.nw.l09"
    assert ep["title"] and all(ln["tr"] for ln in ep["lines"]) and {"high", "mid", "low"} <= set(ep["outro"])
    assert {"fr.v.le-bouton", "fr.v.appuyer-sur"} <= set(pack["vocab"])  # new words travel with the pack


def test_rules_reject_what_the_proposal_forbids():
    course = _course()
    good = copy.deepcopy(course.episodes["fr.nw.l09"])
    assert _errors(course, good)[0] == []

    later = copy.deepcopy(good)
    later["vocab"] = later["vocab"] + ["fr.v.le-roman"]  # a Level 20 word in a Level 9 story
    assert any("not taught by level 9" in e for e in _errors(course, later)[0])

    many = copy.deepcopy(good)
    many["new"] = many["new"] + [v for v in course.vocab if v not in course.taught_by(9, newsroom.AFTER_UNIT) and v not in good["new"]][:9]
    assert any("at most 10 new words" in e for e in _errors(course, many)[0])

    guest = copy.deepcopy(good)  # a guest on location: allowed, and may speak
    guest["cast"] = guest["cast"] + [{"id": "driver", "voice": "m", "guest": True}]
    guest["lines"][1] = {**guest["lines"][1], "by": "driver"}
    assert _errors(course, guest)[0] == []

    three = copy.deepcopy(good)  # a third presenter is not a guest
    three["cast"] = three["cast"] + [{"id": "driver", "voice": "m"}]
    assert any("exactly two presenters" in e for e in _errors(course, three)[0])

    closing = copy.deepcopy(guest)  # only presenters close the show
    closing["outro"]["high"] = {**closing["outro"]["high"], "by": "driver"}
    assert any("outro.high" in e for e in _errors(course, closing)[0])

    off_story = copy.deepcopy(good)
    off_story["challenge"][0]["word"] = "fr.v.bonjour"  # a question about a word the story does not use
    assert any("'word' must be one of" in e for e in _errors(course, off_story)[0])

    blank = copy.deepcopy(good)
    blank["challenge"][2]["answer"] = "escalier"  # not in its line
    assert any("not a whole word of its line" in e for e in _errors(course, blank)[0])

    untaught = copy.deepcopy(good)
    untaught["lines"][0]["say"] = "Bonsoir et bienvenue !"
    assert any("bienvenue" in x for x in _errors(course, untaught)[0])

    later_unit = copy.deepcopy(good)  # Level 9, Unit 4: taught after the episode opens
    later_unit["lines"][0]["say"] = "Bonsoir ! Voilà la valise."
    assert any("valise" in e for e in _errors(course, later_unit)[0])

    form = copy.deepcopy(good)  # "envoyé" is a form of envoyer (Level 13): a known "de" or "l'" must not let it through
    form["lines"][0]["say"] = "Bonsoir ! C'est envoyé."
    assert any("envoyé" in e for e in _errors(course, form)[0])

    tile = copy.deepcopy(good)
    next(q for q in tile["challenge"] if q["type"] == "build")["tiles"].append("monte")
    assert any("monte" in e for e in _errors(course, tile)[0])


def test_tokens_split_elisions_and_skip_numbers():
    assert newsroom.tokens("Il n'appuie pas, chambre 312, Wi-Fi.") == {"il", "n'", "appuie", "pas", "chambre", "wi-fi"}


def test_release_packs_leave_out_unreviewed_episodes():
    rep, loaded = cc.Report(), []
    cc.compile_all(REPO / "content", None, rep, loaded=loaded, release=True)
    course = next(c for c in loaded if c.id == "fr")
    pack = dict(course.build_packs("en"))["fr-en-s02"]
    assert pack["episodes"] == {} and all(lv["episode"] is None for lv in pack["levels"])


def test_build_tiles_must_make_the_answer():
    course = _course()
    ep = copy.deepcopy(course.episodes["fr.nw.l09"])
    q = next(q for q in ep["challenge"] if q["type"] == "build")
    q["tiles"] = ["J'", "appuie", "sur", "le", "bouton"]
    assert any("cannot build" in e for e in _errors(course, ep)[0])
