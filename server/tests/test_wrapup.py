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


# --- Keep going: 5 more minutes, once, and the hard stop (#188) ---------------------------


def test_the_extension_is_offered_once_and_only_when_the_time_is_up(client, monkeypatch):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client, minutes=5).json()["session_id"]
    clock_at(monkeypatch, started + timedelta(minutes=3))
    early_try = client.post(f"/sessions/{sid}/extend")
    assert early_try.status_code == 409 and early_try.json()["code"] == "not_time_yet"
    clock_at(monkeypatch, started + timedelta(minutes=5, seconds=10))
    ok = client.post(f"/sessions/{sid}/extend")
    assert ok.status_code == 200 and ok.json()["extension_minutes"] == 5
    assert 4.7 < ok.json()["minutes_left"] <= 5.0
    again = client.post(f"/sessions/{sid}/extend")
    assert again.status_code == 409 and again.json()["code"] == "already_extended"
    # Counted once for the admin page (a kind and a time, no text).
    counts = client.app.state.store.for_user(1).lily_event_counts(started - timedelta(days=1))
    assert counts == {"extended": 1}


def test_no_extension_without_a_time_limit_or_after_the_session_ended(client):
    sid = start(client).json()["session_id"]
    assert client.post(f"/sessions/{sid}/extend").json()["code"] == "no_time_limit"
    client.post(f"/sessions/{sid}/turns", data={"text": "hello"})
    client.post(f"/sessions/{sid}/end")
    assert client.post(f"/sessions/{sid}/extend").json()["code"] == "session_ended"
    assert client.post("/sessions/nope/extend").status_code == 404


def test_the_extra_time_moves_the_goodbye_note_and_the_clock(client, fakes, monkeypatch):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client, minutes=5).json()["session_id"]
    clock_at(monkeypatch, started + timedelta(minutes=5, seconds=5))
    client.post(f"/sessions/{sid}/extend")
    clock_at(monkeypatch, started + timedelta(minutes=7))  # 3 minutes of the extra time left
    client.post(f"/sessions/{sid}/turns", data={"text": "I like trains"})
    assert "goodbye" not in fakes[1].coaching[-1]
    clock_at(monkeypatch, started + timedelta(minutes=10, seconds=5))  # the extra time is over
    client.post(f"/sessions/{sid}/turns", data={"text": "Sure"})
    assert "This reply is the goodbye" in fakes[1].coaching[-1]


def test_a_turn_is_refused_at_three_times_the_length_and_the_summary_still_works(
    client, monkeypatch
):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client, minutes=5).json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "hello"})
    clock_at(monkeypatch, started + timedelta(minutes=14))
    assert client.post(f"/sessions/{sid}/turns", data={"text": "still here"}).status_code == 200
    clock_at(monkeypatch, started + timedelta(minutes=15, seconds=5))
    refused = client.post(f"/sessions/{sid}/turns", data={"text": "forgot"})
    assert refused.status_code == 409 and refused.json()["code"] == "session_too_long"
    streamed = stream(client, sid, text="forgot")
    assert streamed.status_code == 409 and streamed.json()["code"] == "session_too_long"
    counts = client.app.state.store.for_user(1).lily_event_counts(started - timedelta(days=1))
    assert counts == {"hard_stop": 2}  # each refused turn is counted
    assert client.post(f"/sessions/{sid}/end").status_code == 200  # the app shows the summary


def test_a_session_without_a_limit_never_hits_the_hard_stop(client, monkeypatch):
    started = datetime.now(UTC)
    clock_at(monkeypatch, started)
    sid = start(client).json()["session_id"]
    clock_at(monkeypatch, started + timedelta(hours=30))
    assert client.post(f"/sessions/{sid}/turns", data={"text": "hello"}).status_code == 200


def test_a_focus_area_has_a_why_and_an_example_or_empty_text(client, fakes):
    from app.schemas import SessionSummary

    full = SessionSummary(
        summary="s",
        strengths=[],
        errors=[],
        focus_next=["Past tense in stories", "Articles"],
        focus_why=["Stories need the past.", "x" * 300],
        focus_example=["Yesterday I went to the office."],
    )
    assert full.focus_why[0] == "Stories need the past." and len(full.focus_why[1]) == 100
    assert full.focus_example == ["Yesterday I went to the office.", ""]
    old = SessionSummary(summary="s", strengths=[], errors=[], focus_next=["Articles"])
    assert old.focus_why == [""] and old.focus_example == [""]  # a summary saved before


def test_the_end_response_carries_the_why_and_example(client, fakes):
    fakes[1].focus = (["Because stories need it."], ["Yesterday I went."])
    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "hello"})
    body = client.post(f"/sessions/{sid}/end").json()
    assert body["focus_why"] == ["Because stories need it."]
    assert body["focus_example"] == ["Yesterday I went."]
