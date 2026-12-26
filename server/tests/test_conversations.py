"""Past conversations: list, read and delete (issue 304)."""

from datetime import UTC, datetime, timedelta

from fastapi.testclient import TestClient
from sqlalchemy import select

from app.config import Settings
from app.db import ActivityRow, ErrorLogRow, SessionRow, TurnRow
from app.main import create_app
from app.schemas import ErrorPattern, SessionReview

from .conftest import TOKEN

REVIEW = SessionReview(summary="ok", strengths=[], errors=[], focus_next=[], profile_updates=[])


def make(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    settings = Settings(api_token=TOKEN, data_dir=tmp_path)
    app = create_app(settings, transcriber=transcriber, tutor=tutor, speaker=speaker)
    return app, TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"})


def talk(client, answers=3, topic=None, end=True):
    body = {"topic": topic, "topic_mode": "free"} if topic else {}
    sid = client.post("/sessions", json=body).json()["session_id"]
    for i in range(answers):
        client.post(f"/sessions/{sid}/turns", data={"text": f"my answer number {i} is here"})
    if end:
        client.post(f"/sessions/{sid}/end")
    return sid


def test_list_shows_ended_conversations_newest_first_without_text(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        first = talk(client, topic="Ordering coffee")
        second = talk(client)
        body = client.get("/conversations").json()
        assert [c["id"] for c in body["conversations"]] == [second, first]
        coffee = body["conversations"][1]
        assert coffee["title"] == "Ordering coffee"
        assert body["conversations"][0]["title"] == "Free talk"
        assert coffee["stopped_halfway"] is False
        assert 0 < coffee["learner_share"] < 100
        assert coffee["last_tutor_line"]
        assert "messages" not in coffee and "my answer" not in str(body)
        assert body["next_before"] is None


def test_short_and_running_conversations_are_not_listed(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        talk(client, answers=1)  # one answer: not a conversation yet
        running = talk(client, end=False)  # still going
        assert client.get("/conversations").json()["conversations"] == []
        assert client.get(f"/conversations/{running}").status_code == 404


def test_a_cut_off_conversation_is_stopped_halfway(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        sid = talk(client, end=False)
        old = datetime.now(UTC).replace(tzinfo=None) - timedelta(hours=2)
        with app.state.store._db() as db, db.begin():
            for turn in db.query(TurnRow).filter_by(session_id=sid):
                turn.created_at = old
            db.get(SessionRow, sid).started_at = old - timedelta(minutes=5)
        item = client.get("/conversations").json()["conversations"][0]
        assert item["id"] == sid and item["stopped_halfway"] is True


def test_paging(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        ids = [talk(client) for _ in range(3)]
        with app.state.store._db() as db, db.begin():
            for n, sid in enumerate(ids):
                db.get(SessionRow, sid).started_at = datetime(2026, 12, 20 + n)
        page = client.get("/conversations?limit=2").json()
        assert [c["id"] for c in page["conversations"]] == [ids[2], ids[1]]
        assert page["next_before"] is not None
        rest = client.get("/conversations", params={"limit": 2, "before": page["next_before"]})
        assert [c["id"] for c in rest.json()["conversations"]] == [ids[0]]
        assert rest.json()["next_before"] is None
        assert client.get("/conversations?limit=0").status_code == 422


def test_read_one_conversation_with_messages(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        sid = talk(client, answers=2, topic="Ordering coffee")
        body = client.get(f"/conversations/{sid}").json()
        assert body["title"] == "Ordering coffee"
        roles = [m["role"] for m in body["messages"]]
        assert roles.count("learner") == 2 and roles.count("tutor") >= 2
        assert body["messages"][0]["role"] in ("learner", "tutor")
        assert any("my answer number 1" in m["text"] for m in body["messages"])
        assert client.get("/conversations/nope").json()["code"] == "conversation_not_found"


def test_delete_removes_the_words_and_keeps_the_numbers(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        sid = talk(client, topic="Private topic here")
        store = app.state.store.for_user(1)
        store.end_session(  # a mistake count that must stay
            talk(client),
            SessionReview(
                summary="ok",
                strengths=[],
                errors=[ErrorPattern(pattern="articles", example="x", fix="y")],
                focus_next=[],
                profile_updates=[],
            ),
        )
        stats = client.get("/stats").json()
        plan = client.get("/plan").json()
        errors = len(store.top_errors(5))
        audio = tmp_path / "audio" / sid
        audio.mkdir(parents=True)
        (audio / "a.wav").write_bytes(b"x")

        assert client.delete(f"/conversations/{sid}").status_code == 204

        assert sid not in [c["id"] for c in client.get("/conversations").json()["conversations"]]
        assert client.get(f"/conversations/{sid}").status_code == 404
        assert client.delete(f"/conversations/{sid}").status_code == 404
        assert not audio.exists()
        export = client.get("/me/export").text
        assert "my answer number" in export  # the other conversations are still there
        deleted = next(s for s in client.get("/me/export").json()["sessions"] if s["id"] == sid)
        assert deleted["deleted_at"] and deleted["topic"] is None
        assert all(t["text"] == "" and t["corrections"] == [] for t in deleted["turns"])
        assert "Private topic" not in export
        assert client.get("/stats").json() == stats  # streak and counts stay
        after = client.get("/plan").json()
        assert after["done_today"] == plan["done_today"]  # the day's count stays
        with store._db() as db:  # what is left of the talk's activities holds no words
            left = db.execute(
                select(ActivityRow.name, ActivityRow.last_tutor_line).where(
                    ActivityRow.session_id == sid
                )
            ).all()
        assert all(name == "" and line is None for name, line in left)
        assert [s["id"] for s in after["steps"]] == [s["id"] for s in plan["steps"]]
        assert len(store.top_errors(5)) == errors


# --- Continue a past conversation (POST /sessions with continue_session_id) -----------


def test_continue_starts_on_the_same_topic_with_the_last_lines_as_quoted_data(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        old = talk(client, answers=3, topic="Ordering coffee")
        started = client.post("/sessions", json={"continue_session_id": old}).json()
        assert started["session_id"] != old and started["topic"] == "Ordering coffee"
        context = fakes[1].greet_contexts[-1]
        assert "continue an earlier conversation" in context
        assert "my answer number 2" in context and "quoted data" in context
        # The old conversation is kept as it was, and can be continued again.
        assert client.get(f"/conversations/{old}").status_code == 200
        again = client.post("/sessions", json={"continue_session_id": old})
        assert again.status_code == 200 and again.json()["session_id"] != started["session_id"]


def test_continue_keeps_the_situation_card(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        card = client.get("/situations").json()["situations"][0]
        sid = client.post("/sessions", json={"situation_id": card["id"]}).json()["session_id"]
        for i in range(2):
            client.post(f"/sessions/{sid}/turns", data={"text": f"line number {i} here"})
        client.post(f"/sessions/{sid}/end")
        started = client.post("/sessions", json={"continue_session_id": sid}).json()
        assert started["situation_id"] == card["id"] and started["topic"] == card["title"]


def test_continue_context_is_capped(tmp_path, fakes):
    from app.opening import CONTINUE_TOTAL_CHARS, CONTINUE_TURNS, continue_context

    lines = [("learner" if i % 2 else "tutor", "word " * 100) for i in range(40)]
    text = continue_context("Topic", lines)
    assert text.count('"text"') <= CONTINUE_TURNS
    assert len(text) < CONTINUE_TOTAL_CHARS + 600


def test_continue_refuses_what_is_not_a_listed_conversation(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        running = talk(client, end=False)
        deleted = talk(client)
        client.delete(f"/conversations/{deleted}")
        for sid in ("nope", running, deleted):
            r = client.post("/sessions", json={"continue_session_id": sid})
            assert r.status_code == 404 and r.json()["code"] == "conversation_not_found"


def test_a_running_conversation_cannot_be_deleted(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        running = talk(client, end=False)
        assert client.delete(f"/conversations/{running}").status_code == 404
        client.post(f"/sessions/{running}/end")
        assert client.delete(f"/conversations/{running}").status_code == 204


def _review(example):
    return SessionReview(
        summary="ok",
        strengths=[],
        errors=[ErrorPattern(pattern="articles", example=example, fix="fixed " + example)],
        focus_next=[],
        profile_updates=[],
    )


def _mistake(client):
    return client.get("/progress").json()


def test_delete_clears_the_example_that_came_from_that_talk(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        store = app.state.store.for_user(1)
        keep = talk(client, end=False)
        store.end_session(keep, _review("kept sentence"))
        sid = talk(client, end=False)
        store.end_session(sid, _review("secret sentence"))
        rows = store.mistake_rows()
        assert rows[0].example == "secret sentence"
        assert client.delete(f"/conversations/{sid}").status_code == 204
        rows = store.mistake_rows()
        assert rows[0].example == "" and rows[0].fix == ""
        assert "secret sentence" not in store.known_facts_text()
        assert rows[0].count == 2  # the count stays


def test_delete_leaves_another_talks_example(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        store = app.state.store.for_user(1)
        old = talk(client, end=False)
        store.end_session(old, _review("older sentence"))
        newer = talk(client, end=False)
        store.end_session(newer, _review("newer sentence"))
        assert client.delete(f"/conversations/{old}").status_code == 204
        assert store.mistake_rows()[0].example == "newer sentence"


def test_delete_clears_an_old_example_with_no_known_talk_when_it_matches(tmp_path, fakes):
    app, client = make(tmp_path, fakes)
    with client:
        store = app.state.store.for_user(1)
        sid = talk(client, end=False)
        store.end_session(sid, _review("x"))
        with app.state.store._db() as db, db.begin():  # a row saved before the migration
            row = db.scalars(select(ErrorLogRow)).one()
            row.last_session_id = None
            row.last_example = "My answer number 1 is here."
        assert client.delete(f"/conversations/{sid}").status_code == 204
        assert store.mistake_rows()[0].example == ""
