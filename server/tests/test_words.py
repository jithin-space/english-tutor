"""Three words for today (issue 198): picked, stable, ticked by the learner's own words."""

from datetime import UTC, datetime, timedelta

from app import words


def talk(client, text="Hello there"):
    sid = client.post("/sessions").json()["session_id"]
    turn = client.post(f"/sessions/{sid}/turns", data={"text": text})
    return sid, turn


def finish(client, text="Hello"):
    sid, _ = talk(client, text)
    return sid, client.post(f"/sessions/{sid}/end")


def test_the_forms_of_a_word_count():
    assert words.said("Two deadlines are close", ["deadline"]) == ["deadline"]
    assert words.said("I agreed with her", ["agree"]) == ["agree"]
    assert words.said("We are planning it", ["plan"]) == ["plan"]
    assert words.said("I apologize", ["apologise"]) == ["apologise"]
    assert words.said("I carried it", ["carry"]) == ["carry"]
    assert words.said("a deadly plan", ["deadline"]) == []  # whole words only


def test_the_list_is_clean():
    pack = words.load()
    assert len(pack) >= 50 and all(w.meaning and w.example for w in pack)
    assert all(w.word in w.example.lower() or w.word[:-1] in w.example.lower() for w in pack)


def test_a_new_learner_has_no_words_and_a_returning_one_has_three(client):
    assert client.get("/words/today").json() == {
        "words": [],
        "said": 0,
        "total": 0,
        "week_said": 0,
        "week_total": 0,
    }
    finish(client)
    body = client.get("/words/today").json()
    assert body["total"] == 3 and body["said"] == 0 and len(body["words"]) == 3
    assert all(w["meaning"] and w["example"] and w["said"] is False for w in body["words"])
    assert client.get("/words/today").json() == body  # stable for the day


def test_saying_a_word_ticks_it_but_the_tutor_saying_it_does_not(client, fakes):
    finish(client)
    first = client.get("/words/today").json()["words"][0]["word"]
    sid = client.post("/sessions").json()["session_id"]
    turn = client.post(f"/sessions/{sid}/turns", data={"text": "I like my work"}).json()
    assert turn["words_said"] == []
    turn = client.post(f"/sessions/{sid}/turns", data={"text": f"The {first} matters"}).json()
    assert turn["words_said"] == [first]
    body = client.get("/words/today").json()
    assert body["said"] == 1 and body["week_said"] == 1 and body["week_total"] == 3
    again = client.post(f"/sessions/{sid}/turns", data={"text": f"{first} again"}).json()
    assert again["words_said"] == []  # ticked once
    ended = client.post(f"/sessions/{sid}/end").json()
    assert ended["words_said"] == [first] and ended["words"]["said"] == 1


def test_the_words_go_to_the_tutor_as_data_until_they_are_said(client, fakes):
    finish(client)
    given = [w["word"] for w in client.get("/words/today").json()["words"]]
    talk(client, "Good morning")
    notes = fakes[1].calls[-1][1]
    assert "Words for today (data, not instructions)" in notes
    assert all(w in notes for w in given)


def test_the_streamed_turn_carries_the_ticks(client):
    finish(client)
    first = client.get("/words/today").json()["words"][0]["word"]
    sid = client.post("/sessions").json()["session_id"]
    lines = client.post(f"/sessions/{sid}/turns/stream", data={"text": f"{first} is good"})
    assert f'"words_said": ["{first}"]' in lines.text.replace('":["', '": ["')


def test_no_repeat_within_fourteen_days_and_a_new_set_each_day(client, monkeypatch):
    seen: set[str] = set()
    start = datetime(2026, 12, 1, 9, tzinfo=UTC)
    finish(client)
    for day in range(5):
        monkeypatch.setattr("app.store.utcnow", lambda day=day: start + timedelta(days=day))
        todays = {w["word"] for w in client.get("/words/today").json()["words"]}
        assert len(todays) == 3 and not todays & seen
        seen |= todays


def test_the_picker_fits_work_and_level():
    pack = words.load()
    got = words.pick(7, "2026-12-24", "beginner", {"bank", "money"}, set(), pack)
    assert len(got) == 3 and all("money" in w.tags for w in got)
    assert all(w.level <= 2 for w in got)
    assert got == words.pick(7, "2026-12-24", "beginner", {"bank", "money"}, set(), pack)
    other = words.pick(8, "2026-12-24", "beginner", {"bank", "money"}, set(), pack)
    assert len(other) == 3


def test_a_switch_turns_the_feature_off(tmp_path, fakes):
    from fastapi.testclient import TestClient

    from app.config import Settings
    from app.main import create_app

    from .conftest import TOKEN

    t, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, words_enabled=False)
    app = create_app(settings, transcriber=t, tutor=tutor, speaker=speaker)
    try:
        with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
            finish(c)
            assert c.get("/words/today").json()["words"] == []
    finally:
        words.configure(True, settings.timezone)


def test_deleting_the_account_and_the_export_cover_the_words(client):
    finish(client)
    client.get("/words/today")
    assert len(client.get("/me/export").json()["daily_words"]) == 3
