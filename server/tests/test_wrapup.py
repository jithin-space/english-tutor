"""Ending a session: the learner asks to stop, or the length they chose is over (#188)."""

import logging  # noqa: F401
from datetime import UTC, datetime, timedelta

import pytest

from app import store as store_module
from app.coaching import TurnSignals, coaching_note
from app.config import Settings
from app.tutor import SYSTEM_PROMPT

from .conftest import TOKEN
from .test_streaming import early, lines, stream

SIGNALS = [TurnSignals(word_count=20, filler_count=0, restart_count=0, clarity="clear")]


def start(client, **body):
    return client.post("/sessions", json=body)


def clock_at(monkeypatch, moment):
    monkeypatch.setattr(store_module, "utcnow", lambda: moment)


# --- The note the tutor gets ------------------------------------------------------------


def test_no_time_note_without_a_chosen_length_or_with_plenty_left():
    for left in (None, 9.0, 2.5):
        note = coaching_note(SIGNALS, [], minutes_left=left)
        assert "goodbye" not in note and "nearly up" not in note
        assert note.endswith("open follow-up question about what they said.")


def test_the_note_winds_down_in_the_last_two_minutes_and_keeps_the_question():
    note = coaching_note(SIGNALS, [], minutes_left=1.4)
    assert "nearly up" in note and "Do not start a new topic" in note
    assert note.endswith("open follow-up question about what they said.")


@pytest.mark.parametrize("left", [0.0, -0.5, -12.0])
def test_when_time_is_up_the_reply_is_a_goodbye_with_no_question(left):
    note = coaching_note(SIGNALS, [], minutes_left=left)
    assert "This reply is the goodbye" in note and "end_session to true" in note
    assert "answer it in one short sentence first" in note
    assert "open follow-up question" not in note  # it replaces the usual last line


def test_the_prompt_tells_the_tutor_when_to_say_goodbye_and_when_not_to():
    assert "end_session to true" in SYSTEM_PROMPT
    assert "let's \\\nwrap up" in SYSTEM_PROMPT.replace("let's wrap up", "let's \\\nwrap up") or (
        "wrap up" in SYSTEM_PROMPT
    )
    assert "not a request to stop" in SYSTEM_PROMPT


# --- Choosing a length --------------------------------------------------------------------


def test_the_app_can_read_the_lengths_and_start_a_session_with_one(client):
    assert client.get("/me").json()["session_minutes"] == [5, 10, 15]
    body = start(client, minutes=10).json()
    assert body["minutes"] == 10
    assert start(client).json()["minutes"] is None  # no length: no limit, as before


@pytest.mark.parametrize("minutes", [3, 7, 20, 0, -5])
def test_a_length_that_is_not_offered_is_refused(client, minutes):
    response = start(client, minutes=minutes)
    assert response.status_code == 422


def test_the_offered_lengths_are_a_setting_not_code(tmp_path, fakes):
    from fastapi.testclient import TestClient

    from app.main import create_app

    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path, session_minutes="5,20")
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        assert c.get("/me").json()["session_minutes"] == [5, 20]
        assert start(c, minutes=20).status_code == 200
        refused = start(c, minutes=10)
        assert refused.status_code == 422 and refused.json()["code"] == "minutes_not_allowed"
    with pytest.raises(ValueError):
        Settings(api_token=TOKEN, session_minutes="five")


# --- The goodbye reaches the app ------------------------------------------------------------


def test_a_turn_says_when_the_reply_is_a_goodbye(client, fakes):
    sid = start(client).json()["session_id"]
    first = client.post(f"/sessions/{sid}/turns", data={"text": "hello there"}).json()
    assert first["end_session"] is False
    fakes[1].goodbye = True
    last = client.post(f"/sessions/{sid}/turns", data={"text": "let's wrap up"}).json()
    assert last["end_session"] is True


def test_the_streamed_turn_lines_carry_the_flag(client, fakes):
    fakes[1].goodbye = True
    sid = start(client).json()["session_id"]
    plain = [line for line in lines(stream(client, sid, text="bye")) if line["type"] == "turn"]
    assert plain[0]["end_session"] is True
    sid = start(client).json()["session_id"]
    early_lines = [line for line in lines(early(client, sid, text="bye")) if line["type"] == "turn"]
    assert early_lines[0]["end_session"] is True


def test_a_retry_of_a_goodbye_turn_still_says_goodbye(client, fakes):
    fakes[1].goodbye = True
    sid = start(client).json()["session_id"]
    headers = {"Idempotency-Key": "retry-key-0001"}
    first = client.post(f"/sessions/{sid}/turns", data={"text": "bye"}, headers=headers).json()
    again = client.post(f"/sessions/{sid}/turns", data={"text": "bye"}, headers=headers).json()
    assert first["end_session"] is True and again["end_session"] is True
    assert again["turn_id"] == first["turn_id"]


# --- Time up ----------------------------------------------------------------------------------


def test_when_the_chosen_time_is_over_the_tutor_is_told_and_the_server_sets_the_flag(
    client, fakes, monkeypatch
):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client, minutes=5).json()["session_id"]

    clock_at(monkeypatch, started + timedelta(minutes=1))
    early_turn = client.post(f"/sessions/{sid}/turns", data={"text": "hello there"}).json()
    assert early_turn["end_session"] is False
    assert "goodbye" not in fakes[1].coaching[-1]

    clock_at(monkeypatch, started + timedelta(minutes=4))  # one minute left: wind down
    near = client.post(f"/sessions/{sid}/turns", data={"text": "I like trains"}).json()
    assert near["end_session"] is False and "nearly up" in fakes[1].coaching[-1]

    clock_at(monkeypatch, started + timedelta(minutes=5, seconds=10))
    last = client.post(f"/sessions/{sid}/turns", data={"text": "and buses too"}).json()
    assert "This reply is the goodbye" in fakes[1].coaching[-1]
    assert last["end_session"] is True  # even though the fake tutor did not set it itself


def test_a_session_without_a_length_never_ends_by_itself(client, fakes, monkeypatch):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client).json()["session_id"]
    clock_at(monkeypatch, started + timedelta(hours=3))
    reply = client.post(f"/sessions/{sid}/turns", data={"text": "still here"}).json()
    assert reply["end_session"] is False and "goodbye" not in fakes[1].coaching[-1]
