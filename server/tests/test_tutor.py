"""WP5: tutor context, grounded corrections, AI-voiced scenarios."""
import shutil
from pathlib import Path

import pytest
from conftest import StubLlm, auth, register

from multilingo_server.matching import check, match_reply, scenario_progress
from multilingo_server.providers.llm.base import ChatResult, StreamEvent
from multilingo_server.providers.llm.registry import LlmSelection
from multilingo_server.tutor import MarkerFilter, TutorContext, build_tutor_prompt, parse_reply

REPO_PACKS = Path(__file__).resolve().parents[2] / "content-packs" / "build"


class ScriptedLlm(StubLlm):
    """Test double returning a fixed raw model reply."""

    def __init__(self, raw: str):
        super().__init__()
        self.raw = raw

    async def stream(self, req):
        self.requests.append(req)
        for line in self.raw.splitlines(keepends=True):
            yield StreamEvent(delta=line)
        yield StreamEvent(final=ChatResult(self.raw, "stub", "stub-model", 100, 0, 20, 5, "end_turn"))


@pytest.fixture
def real_content(settings):
    if not (REPO_PACKS / "index.json").exists():
        pytest.skip("compile content first")
    for f in REPO_PACKS.glob("*.json"):
        shutil.copy(f, settings.content_packs_dir / f.name)


def use(client, llm):
    client.app.state.services.llm = LlmSelection(llm, "test")
    return llm


def test_matching_parity_with_the_app():
    assert check("ca va bien, merci", ["Ça va bien, merci."]).kind == "accents"
    assert check("Je voudrai un café", ["Je voudrais un café."]).kind == "typo"
    assert not check("bonsoir", ["bonjour"]).correct
    turn = {"id": "t", "replies": [{"id": "n", "accept": ["Je m'appelle *."], "objective": "name"},
                                   {"id": "c", "accept": ["Un café."], "keywords": [["café", "cafe"]]}]}
    assert match_reply(turn, "Je m'appelle Muhammad Ali").reply_id == "n"
    loose = match_reply(turn, "euh je veux un grand café noir")
    assert loose.reply_id == "c" and loose.quality == "loose" and loose.suggestion == "Un café."
    assert match_reply(turn, "xyz") is None


def test_prompt_carries_all_language_roles_and_context():
    ctx = TutorContext(target="French", explain="Urdu", native="Urdu", interface="English", cefr="A2", mode="learning",
                       lesson_title="At the café", lesson_items=[("un café", "coffee")], grammar_titles=["je voudrais"],
                       mistakes=[("je voudrais", "I would like")])
    p = build_tutor_prompt(ctx)
    for s in ("French tutor", "explanations must be in Urdu", "app is in English", "CEFR A2", "LEARNING MODE",
              "un café = coffee", "je voudrais", "often get wrong", "never recite"):
        assert s in p, s
    assert "IMMERSION MODE" in build_tutor_prompt(TutorContext("English", "French", "French", "French", "B1", "immersion"))


def test_call_prompt_asks_for_short_spoken_replies():
    chat = build_tutor_prompt(TutorContext("French", "English", "English", "English", "A2", "immersion"))
    call = build_tutor_prompt(TutorContext("French", "English", "English", "English", "A2", "immersion", spoken=True))
    assert "under 80 words" in chat and "voice call" not in chat
    assert "voice call" in call and "under 80 words" not in call
    named = build_tutor_prompt(TutorContext("French", "English", "English", "English", "A2", "immersion", persona="Tina"))
    assert "Your name in this conversation is Tina" in named and "Your name" not in chat


def test_markers_inside_the_message_are_taken_out():
    r = parse_reply("Voudrais-tu aller au cinéma demain ? NEW: demain = tomorrow | NEW: aller = to go", False)
    assert r.text == "Voudrais-tu aller au cinéma demain ?"
    assert [w["text"] for w in r.new_words] == ["demain", "aller"]


def test_reply_parsing_and_stream_filter():
    raw = "Très bien !\nTu voudrais un café ?\nCORRECTION: je veux => je voudrais || plus poli\nNEW: un croissant = a croissant"
    p = parse_reply(raw, trusted=False)
    assert p.text == "Très bien !\nTu voudrais un café ?"
    assert p.corrections == [{"said": "je veux", "better": "je voudrais", "why": "plus poli", "source": "ai", "verified": False}]
    assert p.new_words[0]["text"] == "un croissant"
    f = MarkerFilter()
    out = "".join(f.feed(ch) for ch in raw) + f.flush()
    assert "CORRECTION" not in out and "NEW:" not in out and "Tu voudrais un café ?" in out


def test_tutor_chat_uses_lesson_context_and_labels_corrections(client, catalog, real_content):
    llm = use(client, ScriptedLlm("Bien ! Et avec ça ?\nCORRECTION: un cafe => un café || accent"))
    t = register(client)
    body = {"course_id": "fr", "native_lang": "ur", "explain_lang": "en", "ui_lang": "en", "cefr": "A1",
            "lesson_id": "fr.l04.u1.k1", "mistake_ids": ["fr.v.je-voudrais"],
            "messages": [{"role": "user", "content": "Un cafe au lait, s'il vous plait."}]}
    r = client.post("/v1/ai/tutor/chat", headers=auth(t), json=body)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["reply"] == "Bien ! Et avec ça ?" and data["source"] == "ai" and data["model"] == "stub-model"
    sources = {(c["source"], c["verified"]) for c in data["corrections"]}
    assert ("content", True) in sources and ("ai", False) in sources
    content_fix = next(c for c in data["corrections"] if c["source"] == "content")
    assert content_fix["better"] == "Un café au lait, s'il vous plaît."
    system = llm.requests[-1].system
    assert "le café = the coffee" in system and "je voudrais" in system and "Urdu" in system


def test_tutor_rejects_same_learning_and_explanation_language(client, catalog, real_content, stub_llm):
    t = register(client)
    body = {"course_id": "fr", "native_lang": "fr", "messages": [{"role": "user", "content": "x"}]}
    assert client.post("/v1/ai/tutor/chat", headers=auth(t), json=body).status_code == 422


def test_tutor_stream_hides_markers(client, catalog, real_content):
    use(client, ScriptedLlm("Salut !\nCORRECTION: a => b || c\n"))
    t = register(client)
    body = {"course_id": "fr", "explain_lang": "en", "stream": True, "messages": [{"role": "user", "content": "salut"}]}
    with client.stream("POST", "/v1/ai/tutor/chat", headers=auth(t), json=body) as r:
        text = "".join(r.iter_text())
    deltas = [line for line in text.splitlines() if line.startswith("data:") and '"text"' in line]
    assert all("CORRECTION" not in d for d in deltas)
    assert '"corrections"' in text and "event: done" in text


def test_scenario_turn_judges_objectives_from_content_only(client, catalog, real_content):
    llm = use(client, ScriptedLlm("Avec plaisir ! Avec du sucre ?\nHINT: Answer yes or no."))
    t = register(client)
    body = {"course_id": "fr", "explain_lang": "en", "scenario_id": "fr.sc.cafe-coffee", "cefr": "A1",
            "messages": [{"role": "user", "content": "Bonjour, un café, s'il vous plaît."}]}
    r = client.post("/v1/ai/scenario/turn", headers=auth(t), json=body)
    assert r.status_code == 200, r.text
    d = r.json()
    assert d["reply"] == "Avec plaisir ! Avec du sucre ?" and d["hint"] == "Answer yes or no."
    assert d["objectives_met"] == ["order"] and d["objectives_total"] == 4 and d["source"] == "ai"
    assert "Marc, the waiter" in llm.requests[-1].system and "Bonjour ! Qu'est-ce que je vous sers ?" in llm.requests[-1].system
    body["scenario_id"] = "fr.sc.nope"
    assert client.post("/v1/ai/scenario/turn", headers=auth(t), json=body).status_code == 404


def test_scenario_turn_offline_is_explicit(client, catalog, real_content):
    t = register(client)
    body = {"course_id": "fr", "explain_lang": "en", "scenario_id": "fr.sc.cafe-coffee",
            "messages": [{"role": "user", "content": "Bonjour"}]}
    r = client.post("/v1/ai/scenario/turn", headers=auth(t), json=body)
    assert r.status_code == 503 and "offline" in r.json()["detail"]


def test_scenario_progress_over_a_whole_conversation(real_content):
    import json
    sc = json.loads((REPO_PACKS / "fr-en-s01.json").read_text(encoding="utf-8"))["scenarios"]["fr.sc.meet-neighbour"]
    met, _ = scenario_progress(sc, ["Bonjour ! Oui.", "Je m'appelle Sam.", "ça va bien merci", "Au revoir !"])
    assert met == {"greet", "name", "wellbeing", "goodbye"}


def test_word_level_accent_corrections_are_verified(real_content):
    from multilingo_server.packs import PackStore
    from multilingo_server.tutor import content_corrections
    c = PackStore(REPO_PACKS).get("fr", "en")
    fixes = content_corrections("Bonjour ! Je veux un cafe et un croissant.", c)
    assert {"said": "cafe", "better": "café", "why": "accents", "source": "content", "verified": True} in fixes
    # Found on the phone: "aime" (known only inside "j'aime") was "corrected" to "aimé" as checked against the course.
    assert not [f for f in content_corrections("Oui, j aime beaucoup le cinéma.", c) if f["said"] == "aime"]
    assert content_corrections("Bonjour ! Je voudrais un café.", c) == []


def test_ai_corrections_that_repeat_checked_ones_are_dropped():
    from multilingo_server.tutor import new_ai_corrections
    verified = [{"said": "etait", "better": "était"}, {"said": "cafe", "better": "café"}, {"said": "ca", "better": "ça"}, {"said": "coute", "better": "coûte"}]
    ai = [{"said": "le cafe", "better": "le café"},
          {"said": "combien ca coute", "better": "combien ça coûte ?"},
          {"said": "je voudrais", "better": "Je voudrais"},
          {"said": "je aime", "better": "j'aime"},
          {"said": "a paris", "better": "à Paris"},
          {"said": "c'etait", "better": "c'était"}]
    wrote = "Le cafe, combien ca coute ? je voudrais, je aime a Paris, c’etait"
    assert [c["better"] for c in new_ai_corrections(ai, verified, wrote)] == ["j'aime", "à Paris"]


def test_the_models_own_words_are_never_shown_as_the_learners():
    from multilingo_server.tutor import new_ai_corrections
    # Found on the phone: Tina said "vous", then "corrected" herself, and the app showed "You wrote: Vous avez déjà goûté".
    own = {"said": "Vous avez déjà goûté", "better": "Tu as déjà goûté"}
    mine = {"said": "je suis aller", "better": "je suis allé"}
    assert new_ai_corrections([own, mine], [], "Hier, je suis aller au parc.") == [mine]
    assert new_ai_corrections([{"said": "suis all", "better": "suis allé"}], [], "je suis aller") == []


def test_a_job_is_not_a_name(real_content):
    import json
    scs = json.loads((REPO_PACKS / "fr-en-s01.json").read_text(encoding="utf-8"))["scenarios"]
    for sid in ("fr.sc.first-class", "fr.sc.meet-neighbour"):
        turn = next(t for t in scs[sid]["turns"] if any(r.get("objective") == "name" for r in t["replies"]))
        for said in ("Je suis Paul.", "Bonjour, je suis Paul", "Je m'appelle Paul, je suis serveur.", "Je suis Paul, je suis serveur."):
            assert (m := match_reply(turn, said)) and m.objective == "name", (sid, said)
        for said in ("Je suis serveur.", "Bonjour, je suis serveur dans un restaurant.", "Je suis étudiante", "je suis tres fatigue", "Je suis à l'école."):
            assert match_reply(turn, said) is None, (sid, said)
            assert "name" not in scenario_progress(scs[sid], [said])[0], (sid, said)


def test_markdown_is_taken_out_of_replies():
    parsed = parse_reply("## Règle\n**Tu** : un ami.\n- **Vous** : un inconnu.\n**CORRECTION:** je aime => j'aime || élision", False)
    assert parse_reply("Super !  \n\n\n\nEt toi ?", False).text == "Super !\n\nEt toi ?"
    assert parsed.text == "Règle\nTu : un ami.\nVous : un inconnu." and parsed.corrections[0]["better"] == "j'aime"
