"""Content quality limits on the released packs, and the checker's own rules."""
import json
from pathlib import Path

import pytest

import repetition as rp

PACKS = sorted((Path(__file__).parents[3] / "content-packs" / "release").glob("*-en-s01.json"))


def test_one_word_apart_and_matching():
    assert rp.one_word_apart(rp.tokens("Je voudrais un café."), rp.tokens("Je voudrais un thé."))
    assert not rp.one_word_apart(rp.tokens("Je voudrais un café."), rp.tokens("Je voudrais un café."))
    assert rp.t_in(rp.core("la viande"), rp.words("Je ne mange pas de viande."))
    assert rp.t_in(rp.core("bleu"), rp.words("Il a les yeux bleus."))
    assert not rp.t_in(rp.core("le thé"), rp.words("Un café, s'il vous plaît."))


@pytest.mark.parametrize("pack", PACKS, ids=lambda p: p.stem)
def test_released_packs_stay_within_limits(pack):
    r = rp.analyse(json.loads(pack.read_text(encoding="utf-8")))
    assert not r["exact"], r["exact"]
    worst = max(r["units"], key=lambda u: u["max"])
    assert worst["max"] <= rp.UNIT_LIMIT, (worst["unit"], worst["max"])


def test_drafts_replace_rebuild_revisits_and_flag_new_words():
    pack = json.loads(PACKS[[p.stem for p in PACKS].index("fr-en-s01")].read_text(encoding="utf-8"))
    new, unknown = rp.apply_drafts(pack, [
        {"id": "x.var", "text": "Moi, c'est Karim.", "tr": "I'm Karim.", "lesson": "fr.l01.u2.k3", "replaces": "fr.s.et-toi"},
        {"id": "x.hard", "text": "Je mange une pomme, Léa.", "tr": "-", "lesson": "fr.l01.u1.k1"}])
    unit = next(u for u in new["levels"][0]["units"] if u["id"] == "fr.l01.u2")
    k3 = next(l for l in unit["lessons"] if l["id"] == "fr.l01.u2.k3")
    checkpoint = unit["lessons"][-1]
    assert "x.var" in k3["sentences"] and "fr.s.et-toi" not in k3["sentences"]
    assert "x.var" in checkpoint["sentences"]  # revisiting lessons are rebuilt from what the unit taught
    assert unknown == {"x.hard": ["je", "mange", "une", "pomme"]}  # nothing of it is taught in the first lesson; "Léa" is a name
    assert "x.var" not in pack["sentences"]  # the released pack itself is untouched
