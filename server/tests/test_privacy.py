"""Consent, export, erase, the tutor's notes, recordings and the daily limit (#112)."""

import json
from datetime import UTC, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.db import LearnerFactRow
from app.main import create_app

from .conftest import TOKEN, make_wav
from .test_accounts import signed_in

NOTICE = {"version": 3, "adult_confirmed": True}


def make_app(tmp_path, fakes, **settings):
    transcriber, tutor, speaker = fakes
    cfg = Settings(api_token=TOKEN, data_dir=tmp_path, **settings)
    return create_app(cfg, transcriber=transcriber, tutor=tutor, speaker=speaker)


def say(client, sid, text="hello", **headers):
    return client.post(f"/sessions/{sid}/turns", data={"text": text}, headers=headers)


def add_fact(app, user_id, sid, key="job"):
    with app.state.store._db() as db, db.begin():
        db.add(
            LearnerFactRow(
                user_id=user_id, key=key, category="work", fact="a nurse", source_session_id=sid
            )
        )


def test_consent_gate_can_be_turned_off_and_asks_before_a_session_when_on(tmp_path, fakes):
    off = make_app(tmp_path / "a", fakes, require_consent=False)
    with TestClient(off) as _:
        _, c, _ = signed_in(off)
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200
    on = make_app(tmp_path / "b", fakes, require_consent=True)
    with TestClient(on) as _:
        _, c, _ = signed_in(on)
        refused = c.post("/sessions")
        assert refused.status_code == 403 and refused.json()["code"] == "consent_required"
        assert (
            c.post("/me/consent", json={"version": 3, "adult_confirmed": False}).status_code == 422
        )
        assert c.post("/me/consent", json=NOTICE).status_code == 204
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200
        me = c.get("/me").json()
        assert me["consent_version"] == 3 and me["consent_at"] and me["adult_confirmed_at"]


def test_the_owner_is_already_consented(tmp_path, fakes):
    app = make_app(tmp_path, fakes, require_consent=True)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200


def test_export_has_the_persons_data_and_nothing_of_anyone_else(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        uid, a, _ = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        sid = a.post("/sessions").json()["session_id"]
        say(a, sid, "I goes to office")
        a.post(f"/sessions/{sid}/end")
        a.put("/me", json={"goals": "talk at work", "age_group": "35_44"})
        a.post("/me/welcome")
        a.post("/feedback", json={"text": "nice app", "rating": 4, "topics": ["design"]})
        add_fact(app, uid, sid)
        b_sid = b.post("/sessions").json()["session_id"]
        say(b, b_sid, "Ben's private words")
        response = a.get("/me/export")
        assert "attachment" in response.headers["content-disposition"]
        data = response.json()
        text = json.dumps(data)
        assert "Ben" not in text and "private words" not in text
        assert data["profile"]["goals"] == "talk at work"
        assert data["profile"]["age_group"] == "35_44" and data["profile"]["welcomed_at"]
        assert [s["id"] for s in data["sessions"]] == [sid]
        turns = data["sessions"][0]["turns"]
        assert any(t["text"] == "I goes to office" for t in turns)
        assert any(t["corrections"] for t in turns)
        assert "job" in {f["key"] for f in data["learned_facts"]}
        assert data["feedback"][0]["text"] == "nice app"
        assert data["feedback"][0]["rating"] == 4 and data["feedback"][0]["topics"] == ["design"]
        assert data["error_log"] and data["sessions"][0]["summary"]


def test_erase_leaves_nothing(tmp_path, fakes):
    app = make_app(tmp_path, fakes, keep_audio_days=3)
    with TestClient(app) as _:
        uid, a, token = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        sid = a.post("/sessions").json()["session_id"]
        a.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
        a.post(f"/sessions/{sid}/end")
        a.post("/feedback", json={"text": "bye"})
        add_fact(app, uid, sid)
        b_sid = b.post("/sessions").json()["session_id"]
        say(b, b_sid)
        assert (tmp_path / "audio" / sid).exists()
        assert a.delete("/me").status_code == 204
        assert not (tmp_path / "audio" / sid).exists()
        assert a.get("/me").status_code == 401  # the token is gone
        from sqlalchemy import text

        with app.state.store._db() as db:
            for table in (
                "sessions",
                "turns",
                "learner_facts",
                "error_log",
                "turn_metrics",
                "claude_calls",
                "feedback",
                "user_tokens",
                "user_profiles",
                "invites",
                "activities",
                "learning_plans",
            ):
                column = "user_id"
                if table == "turns":
                    query = "select count(*) from turns where session_id = :s"
                    params = {"s": sid}
                else:
                    query = f"select count(*) from {table} where {column} = :u"
                    params = {"u": uid}
                assert db.execute(text(query), params).scalar() == 0, table
            assert (
                db.execute(text("select count(*) from users where id = :u"), {"u": uid}).scalar()
                == 0
            )
            assert db.execute(text("select count(*) from corrections")).scalar() > 0  # Ben's
        assert b.get("/me/export").json()["sessions"][0]["id"] == b_sid


def test_the_owner_cannot_erase_the_owner_account(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        r = c.delete("/me")
        assert r.status_code == 409 and r.json()["code"] == "owner_cannot_be_erased"
        assert c.get("/me").status_code == 200


def test_the_person_can_see_and_delete_the_tutors_notes(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        uid, a, _ = signed_in(app)
        sid = a.post("/sessions").json()["session_id"]
        add_fact(app, uid, sid)
        notes = a.get("/me/facts").json()
        assert notes[0]["key"] == "job" and notes[0]["fact"] == "a nurse"
        assert a.delete("/me/facts/job").status_code == 204
        assert a.get("/me/facts").json() == []
        missing = a.delete("/me/facts/job")
        assert missing.status_code == 404 and missing.json()["code"] == "fact_not_found"


def test_a_recording_is_deleted_after_transcription_by_default(client, tmp_path):
    sid = client.post("/sessions").json()["session_id"]
    r = client.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
    assert r.status_code == 200
    assert list((tmp_path / "audio" / sid).iterdir()) == []
    with client.app.state.store._db() as db:
        from sqlalchemy import text

        assert (
            db.execute(text("select count(*) from turns where audio_path is not null")).scalar()
            == 0
        )


def test_old_recordings_are_swept_even_when_none_are_kept(client, tmp_path):
    from datetime import timedelta

    from sqlalchemy import text

    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "hi"})
    old = tmp_path / "audio" / sid / "old.wav"
    new = tmp_path / "audio" / sid / "new.wav"
    old.parent.mkdir(parents=True)
    old.write_bytes(b"x")
    new.write_bytes(b"y")
    store = client.app.state.store
    with store._db() as db, db.begin():
        db.execute(text("update turns set audio_path = :p where role = 'learner'"), {"p": str(old)})
        db.execute(
            text("update turns set created_at = :t where role = 'learner'"),
            {"t": (datetime.now(UTC) - timedelta(hours=2)).replace(tzinfo=None)},
        )
    assert store.prune_audio(0, tmp_path) == 1
    assert not old.exists() and new.exists()  # a file no row points to is left alone
    new.unlink()
    store.prune_audio(0, tmp_path)
    assert not (tmp_path / "audio" / sid).exists()  # the empty folder goes too
    # A recording from the last hour is safe (a turn may be in progress).
    fresh = tmp_path / "audio" / sid / "fresh.wav"
    fresh.parent.mkdir(parents=True)
    fresh.write_bytes(b"z")
    with store._db() as db, db.begin():
        db.execute(
            text("update turns set audio_path = :p, created_at = :t where role = 'learner'"),
            {"p": str(fresh), "t": datetime.now(UTC)},
        )
    assert store.prune_audio(0, tmp_path) == 0 and fresh.exists()


def test_old_recordings_are_deleted_when_kept_for_days(client_keeping_audio, tmp_path):
    c = client_keeping_audio
    sid = c.post("/sessions").json()["session_id"]
    c.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
    store = c.app.state.store
    assert store.prune_audio(3, tmp_path) == 0 and list((tmp_path / "audio" / sid).iterdir())
    from datetime import timedelta

    from sqlalchemy import text

    with store._db() as db, db.begin():
        db.execute(
            text("update turns set created_at = :t"),
            {"t": (datetime.now(UTC) - timedelta(days=4)).replace(tzinfo=None)},
        )
    assert store.prune_audio(3, tmp_path) == 1
    assert not (tmp_path / "audio" / sid).exists()


def test_the_daily_limit_counts_done_turns_only_and_resets_at_local_midnight(tmp_path, fakes):
    moment = [datetime.now(UTC)]  # turns are saved with the real clock, so start from it
    transcriber, tutor, speaker = fakes
    cfg = Settings(api_token=TOKEN, data_dir=tmp_path, user_daily_turn_limit=2)
    app = create_app(
        cfg, transcriber=transcriber, tutor=tutor, speaker=speaker, clock=lambda: moment[0]
    )
    with TestClient(app) as _:
        uid, c, _ = signed_in(app)
        sid = c.post("/sessions").json()["session_id"]
        tutor.error = None
        assert say(c, sid, "one", **{"Idempotency-Key": "key-0001"}).status_code == 200
        from app.tutor import TutorUnavailable

        tutor.error = TutorUnavailable("down", code="tutor_unavailable")
        assert say(c, sid, "fails").status_code == 503  # a failed turn does not count
        tutor.error = None
        assert say(c, sid, "two").status_code == 200
        refused = say(c, sid, "three")
        assert refused.status_code == 429 and refused.json()["code"] == "daily_limit"
        # A retry of an answered turn is still served.
        assert say(c, sid, "one", **{"Idempotency-Key": "key-0001"}).status_code == 200
        # Yesterday's turns do not count after local midnight in India.
        local = moment[0].astimezone(ZoneInfo("Asia/Kolkata"))
        midnight = datetime(local.year, local.month, local.day, tzinfo=local.tzinfo)
        moment[0] = (midnight + timedelta(days=1, minutes=1)).astimezone(UTC)
        assert say(c, sid, "next day").status_code == 200


def test_a_per_person_limit_and_no_limit(tmp_path, fakes):
    app = make_app(tmp_path, fakes, user_daily_turn_limit=1)
    with TestClient(app) as _:
        uid, c, _ = signed_in(app)
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200 and say(c, sid).status_code == 429
        app.state.store.set_daily_limit(uid, 0)  # no limit
        assert say(c, sid).status_code == 200 and say(c, sid).status_code == 200
        app.state.store.set_daily_limit(uid, None)  # back to the default
        assert say(c, sid).status_code == 429
        assert not app.state.store.set_daily_limit(999, 5)


def test_the_admin_command_sets_a_limit(tmp_path, fakes, capsys):
    from io import StringIO

    from app import admin_cli

    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        uid, _, _ = signed_in(app)
        out = StringIO()
        assert (
            admin_cli.main(
                ["limit", str(uid), "50"], Settings(api_token=TOKEN, data_dir=tmp_path), out
            )
            == 0
        )
        assert app.state.store.for_user(uid).daily_limit(200) == 50
        assert (
            admin_cli.main(
                ["limit", str(uid), "default"], Settings(api_token=TOKEN, data_dir=tmp_path), out
            )
            == 0
        )
        assert app.state.store.for_user(uid).daily_limit(200) == 200
        assert (
            admin_cli.main(
                ["limit", str(uid), "lots"], Settings(api_token=TOKEN, data_dir=tmp_path), out
            )
            == 2
        )


@pytest.fixture
def client_until_end(tmp_path, fakes):
    """KEEP_AUDIO_UNTIL_END on: a recording stays until its session ends."""
    app = make_app(tmp_path, fakes, keep_audio_until_end=True)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c


def audio_files(tmp_path, sid):
    folder = tmp_path / "audio" / sid
    return list(folder.glob("*.wav")) if folder.exists() else []


def test_audio_stays_until_the_session_ends_then_goes(client_until_end, tmp_path):
    c = client_until_end
    sid = c.post("/sessions").json()["session_id"]
    for _ in range(2):
        c.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
    assert len(audio_files(tmp_path, sid)) == 2
    with c.app.state.store._db() as db:
        from sqlalchemy import text

        assert (
            db.execute(text("select count(*) from turns where audio_path is not null")).scalar()
            == 2
        )
    assert c.post(f"/sessions/{sid}/end").status_code == 200
    assert audio_files(tmp_path, sid) == [] and not (tmp_path / "audio" / sid).exists()
    with c.app.state.store._db() as db:
        assert (
            db.execute(text("select count(*) from turns where audio_path is not null")).scalar()
            == 0
        )


def test_the_sweep_spares_an_open_session_but_not_an_old_or_ended_one(client_until_end, tmp_path):
    import os
    import time

    from sqlalchemy import text

    c = client_until_end
    store = c.app.state.store
    open_sid = c.post("/sessions").json()["session_id"]
    c.post(f"/sessions/{open_sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
    long_ago = (datetime.now(UTC) - timedelta(hours=3)).replace(tzinfo=None)
    with store._db() as db, db.begin():
        db.execute(text("update turns set created_at = :t"), {"t": long_ago})
    assert store.prune_audio(0, tmp_path, until_end=True) == 0  # open for 3 hours: kept
    assert len(audio_files(tmp_path, open_sid)) == 1
    older = (datetime.now(UTC) - timedelta(hours=30)).replace(tzinfo=None)
    with store._db() as db, db.begin():
        db.execute(text("update turns set created_at = :t"), {"t": older})
    assert store.prune_audio(0, tmp_path, until_end=True) == 1  # never ended, over 24 hours
    assert audio_files(tmp_path, open_sid) == []
    # A file with no row goes after a day, a younger one stays.
    orphan = tmp_path / "audio" / open_sid / "orphan.wav"
    young = tmp_path / "audio" / open_sid / "young.wav"
    orphan.parent.mkdir(parents=True, exist_ok=True)
    orphan.write_bytes(b"x")
    young.write_bytes(b"y")
    os.utime(orphan, (time.time() - 48 * 3600,) * 2)
    store.prune_audio(0, tmp_path, until_end=True)
    assert not orphan.exists() and young.exists()


def test_without_the_setting_audio_is_still_deleted_at_once(client, tmp_path):
    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")})
    assert audio_files(tmp_path, sid) == []


# --- The rule for new people (#114): no consent, no voice or text processed ----------------


def gated_calls(c, sid):
    """Every route that records, stores or sends a person's words, as (name, call)."""
    return {
        "start session": lambda: c.post("/sessions"),
        "turn": lambda: c.post(f"/sessions/{sid}/turns", data={"text": "hi"}),
        "turn with audio": lambda: c.post(
            f"/sessions/{sid}/turns", files={"audio": ("t.wav", make_wav(), "audio/wav")}
        ),
        "turn stream": lambda: c.post(f"/sessions/{sid}/turns/stream", data={"text": "hi"}),
        "turn stream early": lambda: c.post(
            f"/sessions/{sid}/turns/stream?early=true", data={"text": "hi"}
        ),
        "topic": lambda: c.post(f"/sessions/{sid}/topic", json={"topic": "travel"}),
        "end session": lambda: c.post(f"/sessions/{sid}/end"),
        "session feedback": lambda: c.post(
            f"/sessions/{sid}/feedback", json={"rating": 4, "comment": "ok"}
        ),
        "app feedback": lambda: c.post("/feedback", json={"text": "an idea"}),
        "profile": lambda: c.put("/me", json={"goals": "talk at work"}),
    }


def open_session_for(app, user_id):
    """A session made straight in the store, because a person without consent cannot start one."""
    return app.state.store.for_user(user_id).create_session(tutor_name="Lily", topic=None)


def test_a_new_invited_person_is_refused_everywhere_until_they_agree(tmp_path, fakes):
    app = make_app(tmp_path, fakes, require_consent=True)
    with TestClient(app) as _:
        uid, c, _ = signed_in(app, "Asha")
        sid = open_session_for(app, uid)
        for name, call in gated_calls(c, sid).items():
            response = call()
            assert response.status_code == 403, name
            assert response.json()["code"] == "consent_required", name
        assert fakes[1].calls == []  # nothing reached Claude
        assert fakes[2].spoken == []
        # Their own data and the consent route itself still work.
        assert c.get("/me").status_code == 200
        assert c.get("/me/export").status_code == 200
        assert c.post("/me/consent", json=NOTICE).status_code == 204
        for name, call in gated_calls(c, sid).items():
            assert call().status_code != 403, name


def test_one_persons_consent_never_counts_for_another(tmp_path, fakes):
    app = make_app(tmp_path, fakes, require_consent=True)
    with TestClient(app) as _:
        _, a, _ = signed_in(app, "Asha")
        b_uid, b, _ = signed_in(app, "Ben")
        a.post("/me/consent", json=NOTICE)
        assert b.post("/sessions").status_code == 403
        assert a.post("/sessions").status_code == 200
        assert b.get("/me").json()["consent_version"] is None


def test_an_older_notice_version_asks_again_and_withdrawing_stops_the_work(tmp_path, fakes):
    app = make_app(tmp_path, fakes, require_consent=True, consent_version=4)
    with TestClient(app) as _:
        _, c, _ = signed_in(app, "Asha")
        c.post("/me/consent", json=NOTICE)  # version 3 of a notice that is now at 4
        assert c.post("/sessions").status_code == 403
        assert (
            c.post("/me/consent", json={"version": 4, "adult_confirmed": True}).status_code == 204
        )
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200
        assert c.delete("/me/consent").status_code == 204
        assert say(c, sid).json()["code"] == "consent_required"
        me = c.get("/me").json()
        assert me["consent_version"] is None and me["adult_confirmed_at"] is None
        assert c.get("/me/export").status_code == 200  # their data is still theirs to take


def test_the_owner_keeps_working_when_the_notice_version_goes_up(tmp_path, fakes):
    app = make_app(tmp_path, fakes, require_consent=True, consent_version=5)
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200
        assert c.put("/me", json={"goals": "x"}).status_code == 200


def test_consent_is_required_by_default(tmp_path, monkeypatch):
    monkeypatch.delenv("REQUIRE_CONSENT")
    assert Settings(api_token=TOKEN, data_dir=tmp_path).require_consent is True


# --- Calls to Claude that are not turns: the same checks (security review) -----------------


def test_a_person_at_the_daily_limit_cannot_start_a_session_or_change_topic_but_can_end(
    tmp_path, fakes
):
    app = make_app(tmp_path, fakes, user_daily_turn_limit=1)
    with TestClient(app) as _:
        _, c, _ = signed_in(app, "Asha")
        sid = c.post("/sessions").json()["session_id"]
        assert say(c, sid).status_code == 200  # the one turn of the day
        calls = len(fakes[1].calls) + len(fakes[1].greets)
        for refused in (
            c.post("/sessions"),
            c.post(f"/sessions/{sid}/topic", json={"topic": "travel"}),
            say(c, sid),
        ):
            assert refused.status_code == 429 and refused.json()["code"] == "daily_limit"
        assert len(fakes[1].calls) + len(fakes[1].greets) == calls  # Claude was not called
        ended = c.post(f"/sessions/{sid}/end")  # the summary is never lost
        assert ended.status_code == 200 and ended.json()["summary"]


def test_a_person_cannot_start_unlimited_sessions_even_with_no_turns(tmp_path, fakes):
    app = make_app(tmp_path, fakes, user_daily_session_limit=3)
    with TestClient(app) as _:
        _, c, _ = signed_in(app, "Asha")
        for _ in range(3):
            assert c.post("/sessions").status_code == 200
        refused = c.post("/sessions")
        assert refused.status_code == 429 and refused.json()["code"] == "daily_limit"
        _, other, _ = signed_in(app, "Ben")
        assert other.post("/sessions").status_code == 200  # their own count


def test_error_messages_never_carry_the_values_of_a_query(tmp_path, fakes):
    from sqlalchemy import text
    from sqlalchemy.exc import SQLAlchemyError

    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        engine = app.state.store._engine
        with pytest.raises(SQLAlchemyError) as caught, engine.begin() as conn:
            conn.execute(text("INSERT INTO no_such_table VALUES (:v)"), {"v": "my private words"})
        assert "private" not in str(caught.value)


def test_the_current_notice_is_version_3_and_older_ones_are_asked_again(tmp_path, fakes):
    assert Settings(api_token=TOKEN, data_dir=tmp_path).consent_version == 3
    app = make_app(tmp_path, fakes, require_consent=True)  # default notice version
    with TestClient(app) as _:
        _, c, _ = signed_in(app, "Asha")
        for old in (1, 2):  # 0.1.0 sends 1, 0.1.1 builds before notice 3 send 2
            assert (
                c.post("/me/consent", json={"version": old, "adult_confirmed": True}).status_code
                == 204
            )
            refused = c.post("/sessions")
            assert refused.status_code == 403 and refused.json()["code"] == "consent_required"
        assert (
            c.post("/me/consent", json={"version": 3, "adult_confirmed": True}).status_code == 204
        )
        assert c.post("/sessions").status_code == 200
