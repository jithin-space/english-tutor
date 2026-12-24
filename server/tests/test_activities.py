"""Where the learner stopped (issue #207): one open activity per person, kept per user."""

from datetime import timedelta

from fastapi.testclient import TestClient

from app.db import ActivityRow, utcnow
from app.schemas import ErrorPattern, SessionReview
from app.store import Store

from .test_privacy import make_app, signed_in

CUTOFF = 30


def review() -> SessionReview:
    return SessionReview(
        summary="ok",
        strengths=[],
        errors=[ErrorPattern(pattern="articles", example="a", fix="b")],
        focus_next=[],
        profile_updates=[],
    )


def talk(store: Store, session_id: str, turns: int, line: str = "Go on.") -> None:
    for _ in range(turns):
        store.add_exchange(
            session_id,
            learner_text="I went to the office",
            audio_path=None,
            corrections=[],
            tutor_reply=line,
        )


def age(store: Store, minutes: int) -> None:
    """Makes every activity look untouched for `minutes`."""
    with store._db() as db, db.begin():
        for row in db.query(ActivityRow).all():
            row.updated_at = utcnow() - timedelta(minutes=minutes)


def leave(store: Store, sid: str) -> None:
    """The app was closed without End session: the activity is settled as unfinished."""
    with store._db() as db, db.begin():
        for row in db.query(ActivityRow).filter_by(session_id=sid, state="open"):
            Store._settle_activity(db, row, finished=False)
        db.flush()
        store._keep_newest_unfinished(db)


def store_for(tmp_path, user_id: int = 1) -> Store:
    return Store.for_data_dir(tmp_path).for_user(user_id)


def test_a_session_without_a_topic_makes_no_activity(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session()
    talk(store, sid, 3)
    store.end_session(sid, review())
    assert store.unfinished_activity(CUTOFF) is None


def test_a_cut_off_session_is_unfinished_with_a_recap_line(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Client call", kind="roleplay")
    talk(store, sid, 3, line="And what is your price?")
    leave(store, sid)  # the app was closed: no End session, no goodbye
    found = store.unfinished_activity(CUTOFF)
    assert found is not None
    assert (found.kind, found.name, found.state, found.turn_count) == (
        "roleplay",
        "Client call",
        "unfinished",
        3,
    )
    assert found.last_tutor_line == "And what is your price?"


def test_the_goodbye_makes_it_finished_and_it_is_not_offered_to_resume(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Football")
    talk(store, sid, 2)
    store.add_exchange(
        sid,
        learner_text="ok bye",
        audio_path=None,
        corrections=[],
        tutor_reply="Goodbye!",
        end_session=True,
    )
    store.end_session(sid, review())
    assert store.unfinished_activity(CUTOFF) is None
    today = store.activities_since(utcnow() - timedelta(hours=1))
    assert [(a.name, a.state) for a in today] == [("Football", "finished")]


def test_a_goodbye_the_learner_took_back_and_then_left_is_not_finished(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Football")
    talk(store, sid, 2)
    store.add_exchange(
        sid,
        learner_text="ok",
        audio_path=None,
        corrections=[],
        tutor_reply="Goodbye!",
        end_session=True,
    )
    talk(store, sid, 2, line="Where were we?")  # "Keep practising", then went on
    leave(store, sid)
    found = store.unfinished_activity(CUTOFF)
    assert found is not None and found.state == "unfinished"
    assert found.last_tutor_line == "Where were we?"


def test_only_the_newest_unfinished_activity_is_kept(tmp_path):
    store = store_for(tmp_path)
    for name in ("One", "Two", "Three"):
        sid = store.create_session(topic=name)
        talk(store, sid, 3)
        leave(store, sid)
    with store._db() as db:
        rows = [(a.name, a.state) for a in db.query(ActivityRow).all()]
    assert rows == [("Three", "unfinished")]
    # A cut-off session opened later also leaves only itself behind.
    sid = store.create_session(topic="Four")
    talk(store, sid, 3)
    store.create_session(topic="Five")
    with store._db() as db:
        names = sorted(a.name for a in db.query(ActivityRow).all())
    assert names == ["Five", "Four"]


def test_a_barely_started_activity_is_dropped_not_kept(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Interview")
    talk(store, sid, 1)
    store.end_session(sid, review())
    assert store.unfinished_activity(CUTOFF) is None
    assert store.activities_since(utcnow() - timedelta(days=1)) == []


def test_a_cut_off_session_is_unfinished_after_the_timeout(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Client call")
    talk(store, sid, 4)  # no /end, the app was closed
    assert store.unfinished_activity(CUTOFF) is None  # still running
    age(store, CUTOFF + 1)
    found = store.unfinished_activity(CUTOFF)
    assert found is not None and found.name == "Client call"


def test_resuming_an_activity_replaces_its_unfinished_row(tmp_path):
    store = store_for(tmp_path)
    first = store.create_session(topic="Client call")
    talk(store, first, 3)
    leave(store, first)
    second = store.create_session(topic="Football")
    talk(store, second, 2)
    leave(store, second)
    assert store.unfinished_activity(CUTOFF).name == "Football"  # type: ignore[union-attr]
    resumed = store.create_session(topic="Client call")  # the learner said yes to "Client call"
    talk(store, resumed, 2)
    leave(store, resumed)
    names = []
    with store._db() as db:
        names = sorted((a.name, a.state) for a in db.query(ActivityRow).all())
    assert names == [("Client call", "unfinished")]
    assert store.unfinished_activity(CUTOFF).name == "Client call"  # type: ignore[union-attr]


def test_changing_the_topic_settles_the_old_activity(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Client call")
    talk(store, sid, 3)
    assert store.set_topic(sid, "Football", max_changes=3)
    # The learner chose another topic: that is not "stopped halfway".
    assert store.unfinished_activity(CUTOFF) is None
    with store._db() as db:
        assert {a.name: a.state for a in db.query(ActivityRow).all()} == {
            "Client call": "finished",
            "Football": "open",
        }
    talk(store, sid, 1)  # counts for the new topic, not the old one
    with store._db() as db:
        counts = {a.name: a.turn_count for a in db.query(ActivityRow).all()}
    assert counts == {"Client call": 3, "Football": 1}


def test_a_declined_activity_is_kept_for_the_day_and_old_ones_are_removed(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Interview")
    talk(store, sid, 3)
    leave(store, sid)
    activity = store.unfinished_activity(CUTOFF)
    assert activity is not None and store.set_activity_state(activity.id, "declined")
    assert store.unfinished_activity(CUTOFF) is None
    midnight = utcnow() - timedelta(hours=2)
    assert [a.state for a in store.activities_since(midnight)] == ["declined"]
    # Tomorrow's window does not see it, and the next new activity cleans it up.
    assert store.activities_since(utcnow() + timedelta(hours=1)) == []
    age(store, 60 * 24 * 3)
    store.create_session(topic="Another")
    with store._db() as db:
        assert [a.name for a in db.query(ActivityRow).all()] == ["Another"]


def test_another_user_is_not_affected_and_cannot_decline_it(tmp_path):
    a = store_for(tmp_path, 1)
    b = Store.for_data_dir(tmp_path)
    with b._db() as db, db.begin():
        from app.db import UserRow

        db.add(UserRow(id=2, display_name="Ben"))
    b = b.for_user(2)
    sid = a.create_session(topic="Client call")
    talk(a, sid, 3)
    leave(a, sid)
    mine = a.unfinished_activity(CUTOFF)
    assert mine is not None
    assert b.unfinished_activity(CUTOFF) is None
    assert b.activities_since(utcnow() - timedelta(days=1)) == []
    assert not b.set_activity_state(mine.id, "declined")
    assert a.unfinished_activity(CUTOFF) is not None
    # Starting an activity for B leaves A's alone.
    other = b.create_session(topic="Football")
    talk(b, other, 3)
    assert a.unfinished_activity(CUTOFF).name == "Client call"  # type: ignore[union-attr]


def test_export_has_the_activity_with_only_the_last_tutor_line(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        _, a, _ = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        sid = a.post("/sessions", json={"topic": "Client call", "topic_mode": "free"}).json()[
            "session_id"
        ]
        for _i in range(2):
            a.post(f"/sessions/{sid}/turns", data={"text": "I want to talk about prices"})
        exported = a.get("/me/export").json()["activities"]
        assert [(x["name"], x["state"], x["turn_count"]) for x in exported] == [
            ("Client call", "open", 2)
        ]
        assert exported[0]["last_tutor_line"]
        assert b.get("/me/export").json()["activities"] == []
        assert a.post(f"/sessions/{sid}/end").status_code == 200
        state = a.get("/me/export").json()["activities"][0]["state"]
        assert state == "finished"  # the learner ended it on purpose


def test_ending_the_session_on_purpose_is_finished_with_or_without_a_goodbye(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Client call")
    talk(store, sid, 3, line="And what is your price?")
    store.end_session(sid, review())  # the learner tapped End session: no goodbye from Lily
    assert store.unfinished_activity(CUTOFF) is None
    today = store.activities_since(utcnow() - timedelta(hours=1))
    assert [(a.name, a.state) for a in today] == [("Client call", "finished")]


def test_a_topic_left_with_too_few_turns_is_dropped_not_finished(tmp_path):
    store = store_for(tmp_path)
    sid = store.create_session(topic="Client call")
    talk(store, sid, 1)
    assert store.set_topic(sid, "Football", max_changes=3)
    with store._db() as db:
        assert [a.name for a in db.query(ActivityRow).all()] == ["Football"]
