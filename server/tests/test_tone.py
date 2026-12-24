"""Wording tips (issue 265): words only, several talks, only for polite settings."""

from datetime import UTC, datetime, timedelta

import pytest
from fastapi.testclient import TestClient
from httpx import Response

from app import tone
from app.schemas import ToneNote

NOW = datetime(2026, 12, 24, 12, 0, tzinfo=UTC)
WORK_CARD = "team-standup"
FRIEND_CARD = "coffee-order"
BLUNT = ToneNote(kind="soften_requests", example="Send it.", better="Could you send it, please?")


def note(kind: str, sid: str) -> tone.NoteRow:
    return tone.NoteRow(kind, sid, "Send it.", "Could you send it, please?", NOW)


def test_five_talks_with_the_same_kind_make_a_tip():
    sids = [f"s{i}" for i in range(6)]
    notes = [note("soften_requests", s) for s in sids[:5]]
    assert tone.pick_tip(notes, sids, set(), None, NOW).kind == "soften_requests"


def test_four_talks_are_not_enough():
    sids = [f"s{i}" for i in range(6)]
    notes = [note("soften_requests", s) for s in sids[:4]]
    assert tone.pick_tip(notes, sids, set(), None, NOW) is None


def test_two_notes_in_one_talk_count_once():
    notes = [note("soften_requests", "s0")] * 6
    assert tone.pick_tip(notes, ["s0"], set(), None, NOW) is None


def test_old_talks_outside_the_lookback_do_not_count():
    sids = [f"s{i}" for i in range(20)]
    notes = [note("soften_requests", s) for s in sids[10:15]]
    assert tone.pick_tip(notes, sids, set(), None, NOW) is None


def test_a_dismissed_kind_and_the_cooldown_stop_a_tip():
    sids = [f"s{i}" for i in range(5)]
    notes = [note("soften_requests", s) for s in sids]
    assert tone.pick_tip(notes, sids, {"soften_requests"}, None, NOW) is None
    assert tone.pick_tip(notes, sids, set(), NOW - timedelta(days=3), NOW) is None
    assert tone.pick_tip(notes, sids, set(), NOW - timedelta(days=15), NOW) is not None


def talk(client: TestClient, card: str = WORK_CARD) -> tuple[str, Response]:
    sid = client.post("/sessions", json={"situation_id": card}).json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "Send it."})
    return sid, client.post(f"/sessions/{sid}/end")


def test_the_tip_comes_after_five_talks_for_a_work_card(client, fakes):
    fakes[1].tone_notes = [BLUNT]
    for _ in range(4):
        _, ended = talk(client)
        assert ended.json()["tone_tip"] is None
    _, ended = talk(client)
    tip = ended.json()["tone_tip"]
    assert tip["kind"] == "soften_requests" and tip["title"] == "Softer requests"
    assert tip["instead_of"] == "Send it." and tip["example"] == "Could you send it, please?"
    assert tip["note"] == "I can only read your words, not how they sound."
    assert "score" not in tip and "rude" not in str(tip).lower()
    _, again = talk(client)  # the cooldown holds it back
    assert again.json()["tone_tip"] is None


def test_the_tutor_is_asked_only_for_a_polite_setting(client, fakes):
    talk(client, WORK_CARD)
    assert "fill tone_notes" in fakes[1].known_facts
    talk(client, FRIEND_CARD)
    assert "tone_notes" not in fakes[1].known_facts


def test_a_friendly_card_or_free_talk_keeps_no_notes(client, fakes):
    fakes[1].tone_notes = [BLUNT]
    for _ in range(6):
        talk(client, FRIEND_CARD)
    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "Send it."})
    assert client.post(f"/sessions/{sid}/end").json()["tone_tip"] is None
    assert client.get("/me/export").json()["wording_notes"] == []


def test_the_switch_turns_the_tips_off(client, fakes):
    fakes[1].tone_notes = [BLUNT]
    assert client.get("/me").json()["wording_tips"] is True
    assert client.put("/me", json={"wording_tips": False}).json()["wording_tips"] is False
    for _ in range(6):
        _, ended = talk(client)
        assert ended.json()["tone_tip"] is None
    assert client.get("/me/export").json()["wording_notes"] == []
    # A save that leaves the field out keeps the choice.
    assert client.put("/me", json={"goals": "x"}).json()["wording_tips"] is False


def test_not_for_me_stops_that_tip(client, fakes):
    fakes[1].tone_notes = [BLUNT]
    for _ in range(5):
        talk(client)
    assert client.post("/tips/soften_requests/dismiss").status_code == 204
    for _ in range(2):
        assert talk(client)[1].json()["tone_tip"] is None


def test_practise_this_puts_a_tone_step_first_in_the_plan(client):
    assert client.post("/tips/soften_requests/practise").status_code == 204
    first = client.get("/plan").json()["steps"][0]
    assert first["kind"] == "tone" and first["title"] == "Practise softer requests"


@pytest.mark.parametrize("action", ["dismiss", "practise"])
def test_an_unknown_tip_is_a_404(client, action):
    assert client.post(f"/tips/nope/{action}").status_code == 404


def test_deleting_a_talk_removes_its_notes_and_all_notes_are_exported(client, fakes):
    fakes[1].tone_notes = [BLUNT]
    sid, _ = talk(client)
    assert len(client.get("/me/export").json()["wording_notes"]) == 1
    assert client.delete(f"/conversations/{sid}").status_code == 204
    assert client.get("/me/export").json()["wording_notes"] == []


def test_a_long_or_unknown_note_is_not_kept(client, fakes):
    fakes[1].tone_notes = [
        ToneNote.model_construct(kind="rude", example="x", better="y"),
        ToneNote.model_construct(kind="soften_requests", example=" ", better="y"),
    ]
    talk(client)
    assert client.get("/me/export").json()["wording_notes"] == []


def test_the_cooldown_is_read_from_the_database_and_ends(client, fakes, monkeypatch):
    fakes[1].tone_notes = [BLUNT]
    for _ in range(5):
        talk(client)
    assert client.post("/tips/soften_requests/practise").status_code == 204  # unrelated
    store = client.app.state.store.for_user(1)
    later = datetime.now(UTC) + timedelta(days=15)
    assert store.next_tone_tip(datetime.now(UTC)) is None  # shown on the 5th talk: cooling down
    picked = store.next_tone_tip(later)  # no error comparing with the stored time
    assert picked is not None and picked.kind == "soften_requests"
