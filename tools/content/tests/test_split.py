"""The first download holds the first level's recordings, the asset pack the rest of the release, and nothing sayable is lost."""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "voice"))
from split import split  # noqa: E402

PACK = {
    "levels": [{"ordinal": 2, "units": [{"vocab": ["v.b"], "sentences": []}]}, {"ordinal": 1, "units": [{"vocab": ["v.a"], "sentences": ["s.a"]}]}],
    "vocab": {"v.a": {"text": "chat", "examples": ["s.b"]}, "v.b": {"text": "chien"}},
    "sentences": {"s.a": {"text": "Le chat dort."}, "s.b": {"text": "Un chien."}},
    "scenarios": {},
}
VOICES = {"demo": "Salut !", "narrators": {"tina": ["chat", "chien", "loup", "dort"]},
          "clips": {"tina": {"chat": "1", "dort": "2", "Le chat dort.": "3", "chien": "4", "Un chien.": "5", "loup": "6", "Salut !": "7"}}}


def test_first_level_stays_the_rest_is_downloaded_and_unreleased_is_left_out():
    app, rest, small = split(VOICES, [PACK])
    assert app == {"1", "2", "3"}
    assert rest == {"4", "5", "7"}
    assert "loup" not in small["clips"]["tina"] and small["narrators"] == {"tina": ["chat", "chien", "dort"]}


def test_every_recorded_line_of_the_real_course_is_kept():
    voices = json.loads((ROOT / "app/src/main/assets/voices/fr.json").read_text(encoding="utf-8"))
    packs = [json.loads(f.read_text(encoding="utf-8")) for f in sorted((ROOT / "content-packs/build").glob("fr-en-s*.json"))]
    app, rest, small = split(voices, packs)
    assert small["demo"] == voices["demo"] and not app & rest
    lost = {t for c, m in voices["clips"].items() for t in m if t not in small["clips"][c]}
    assert not lost, sorted(lost)[:20]  # with every level released, nothing may be missing
