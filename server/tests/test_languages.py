"""WP1: language registry, independent language roles, enrollments in any learning/explanation pair."""
from conftest import auth, register

def test_registry_and_courses_are_published(client, catalog):
    assert {lang["code"] for lang in client.get("/v1/content/languages").json()} == {"en", "fr", "ur", "ja", "es"}
    courses = {c["id"]: c for c in client.get("/v1/content/courses").json()}
    assert courses["en"]["target"] == "en" and courses["fr"]["explain"][1]["complete"] is False
    complete = [p["id"] for p in client.get("/v1/content/packs").json()["packs"]]
    assert complete == ["fr-en-s01", "en-fr-s01"]
    assert [p["id"] for p in client.get("/v1/content/packs?course=fr&include_incomplete=true").json()["packs"]] == \
        ["fr-en-s01", "fr-ur-s01"]
    assert [p["id"] for p in client.get("/v1/content/packs?explain=fr").json()["packs"]] == ["en-fr-s01"]


def test_language_roles_are_independent(client, catalog):
    t = register(client, native_lang="ur")
    p = t["account"]["profiles"][0]
    # Defaults: translation and pronunciation follow the native language.
    assert (p["native_lang"], p["ui_lang"], p["translation_lang"], p["pronunciation_lang"]) == ("ur", "en", "ur", "ur")
    r = client.patch(f"/v1/profiles/{p['id']}", headers=auth(t),
                     json={"ui_lang": "en", "translation_lang": "en", "pronunciation_lang": "ur"})
    assert r.status_code == 200
    assert (r.json()["ui_lang"], r.json()["translation_lang"], r.json()["pronunciation_lang"]) == ("en", "en", "ur")


def test_unknown_languages_are_rejected(client, catalog):
    assert client.post("/v1/auth/register", json={"email": "x@example.com", "password": "correct horse 1",
                                                 "display_name": "X", "native_lang": "xx"}).status_code == 422
    t = register(client)
    pid = t["account"]["profiles"][0]["id"]
    r = client.patch(f"/v1/profiles/{pid}", headers=auth(t), json={"translation_lang": "zz"})
    assert r.status_code == 422 and "translation_lang" in r.json()["detail"]


def test_enrollment_in_any_available_pair(client, catalog):
    # A French speaker learning English uses the same endpoints as an English speaker learning French.
    t = register(client, native_lang="fr")
    h, pid = auth(t), t["account"]["profiles"][0]["id"]
    r = client.put(f"/v1/profiles/{pid}/enrollments/en", headers=h, json={"explain_lang": "fr"})
    assert r.status_code == 200 and r.json()["target_lang"] == "en"
    r = client.put(f"/v1/profiles/{pid}/enrollments/fr", headers=h, json={"explain_lang": "en", "start_level": 3})
    assert r.status_code == 200 and r.json()["start_level"] == 3
    assert [e["course_id"] for e in client.get(f"/v1/profiles/{pid}/enrollments", headers=h).json()] == ["en", "fr"]
    # Incomplete explanation languages and unknown courses are refused with a clear message.
    r = client.put(f"/v1/profiles/{pid}/enrollments/fr", headers=h, json={"explain_lang": "ur"})
    assert r.status_code == 422 and "not available in 'ur'" in r.json()["detail"]
    assert client.put(f"/v1/profiles/{pid}/enrollments/ja", headers=h, json={"explain_lang": "en"}).status_code == 404
    assert client.delete(f"/v1/profiles/{pid}/enrollments/en", headers=h).status_code == 204
    assert [e["course_id"] for e in client.get(f"/v1/profiles/{pid}/enrollments", headers=h).json()] == ["fr"]


def test_tutor_accepts_any_registered_pair(client, catalog, stub_llm):
    t = register(client, native_lang="fr")
    body = {"target_lang": "en", "native_lang": "fr", "cefr": "A2", "messages": [{"role": "user", "content": "Hello"}]}
    assert client.post("/v1/ai/tutor/chat", headers=auth(t), json=body).status_code == 200
    system = stub_llm.requests[-1].system
    assert "English tutor" in system and "native language is French" in system
    bad = client.post("/v1/ai/tutor/chat", headers=auth(t), json={**body, "target_lang": "xx"})
    assert bad.status_code == 422
    same = client.post("/v1/ai/tutor/chat", headers=auth(t), json={**body, "target_lang": "fr"})
    assert same.status_code == 422
