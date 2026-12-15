import sqlite3
from datetime import datetime

from alembic import command
from alembic.config import Config
from fastapi.testclient import TestClient

from app.store import SERVER_DIR

from .conftest import make_wav


def new_session(client) -> str:
    return client.post("/sessions").json()["session_id"]


def first_sound(client, sid, turn_id, ms=1800, **extra):
    return client.post(
        f"/sessions/{sid}/turns/{turn_id}/first-sound", json={"first_sound_ms": ms, **extra}
    )


def turn(client, sid, text="I goes to office"):
    return client.post(f"/sessions/{sid}/turns", data={"text": text}).json()["turn_id"]


def rows(client):
    return client.app.state.store.for_user(1).metric_samples(datetime(2000, 1, 1))


def test_first_sound_needs_the_token(client):
    sid = new_session(client)
    tid = turn(client, sid)
    bare = TestClient(client.app)
    assert (
        bare.post(
            f"/sessions/{sid}/turns/{tid}/first-sound", json={"first_sound_ms": 1}
        ).status_code
        == 401
    )


def test_the_app_value_is_stored_with_the_turn_and_shown_next_to_the_total(client):
    sid = new_session(client)
    tid = turn(client, sid)
    assert first_sound(client, sid, tid, 2400, network="cellular").status_code == 204
    assert [(s.first_sound_ms, s.network) for s in rows(client)] == [(2400, "cellular")]
    window = client.get("/metrics/performance").json()["windows"][0]
    assert window["stages"]["first_sound_ms"]["median_ms"] == 2400
    assert window["total"]["median_ms"] is not None


def test_each_turn_gets_its_own_value(client):
    sid = new_session(client)
    one, two = turn(client, sid, "one"), turn(client, sid, "two")
    first_sound(client, sid, one, 1000)
    first_sound(client, sid, two, 3000)
    assert sorted(s.first_sound_ms for s in rows(client)) == [1000, 3000]


def test_sending_again_overwrites(client):
    sid = new_session(client)
    tid = turn(client, sid)
    first_sound(client, sid, tid, 1000)
    assert first_sound(client, sid, tid, 1200).status_code == 204
    assert [s.first_sound_ms for s in rows(client)] == [1200]


def test_streamed_turn_value_can_be_added_after_the_stream(client):
    sid = new_session(client)
    response = client.post(f"/sessions/{sid}/turns/stream", data={"text": "hello there"})
    assert response.status_code == 200
    turn_id = next(
        __import__("json").loads(line)["turn_id"]
        for line in response.text.splitlines()
        if '"turn_id"' in line
    )
    assert first_sound(client, sid, turn_id, 900).status_code == 204


def test_unknown_session_or_turn_is_404_and_stores_nothing(client):
    sid = new_session(client)
    tid = turn(client, sid)
    missing_session = first_sound(client, "0" * 32, tid)
    assert missing_session.status_code == 404
    assert missing_session.json()["code"] == "session_not_found"
    missing_turn = first_sound(client, sid, tid + 999)
    assert missing_turn.status_code == 404
    assert missing_turn.json()["code"] == "turn_not_found"
    assert all(s.first_sound_ms is None for s in rows(client))


def test_a_turn_of_another_session_is_not_reachable(client):
    one, two = new_session(client), new_session(client)
    tid = turn(client, one)
    assert first_sound(client, two, tid).status_code == 404


def test_a_failed_turn_has_no_value(client, fakes):
    transcriber, _, _ = fakes
    sid = new_session(client)
    transcriber.fail = True
    client.post(f"/sessions/{sid}/turns", files={"audio": ("a.wav", make_wav(), "audio/wav")})
    assert first_sound(client, sid, 1).status_code == 404
    assert all(s.first_sound_ms is None for s in rows(client))


def test_values_are_bounded(client):
    sid = new_session(client)
    tid = turn(client, sid)
    assert first_sound(client, sid, tid, -1).status_code == 422
    assert first_sound(client, sid, tid, 600_001).status_code == 422
    assert client.post(f"/sessions/{sid}/turns/{tid}/first-sound", json={}).status_code == 422
    assert first_sound(client, sid, tid, 0).status_code == 204


def test_metric_rows_from_before_the_upgrade_survive(tmp_path):
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", f"sqlite:///{tmp_path / 't.db'}")
    config.attributes["from_app"] = True
    command.upgrade(config, "0009")
    db = sqlite3.connect(tmp_path / "t.db")
    db.execute(
        "INSERT INTO turn_metrics (created_at, session_id, input_kind, streamed, total_ms) "
        "VALUES ('2026-12-10', 'old', 'text', 0, 4000)"
    )
    db.commit()
    command.upgrade(config, "head")
    assert db.execute("SELECT total_ms, turn_id, first_sound_ms FROM turn_metrics").fetchall() == [
        (4000, None, None)
    ]
    db.close()


def test_the_store_checks_the_user_itself_when_adding_a_first_sound(client):
    sid = new_session(client)
    tid = turn(client, sid)
    store = client.app.state.store
    assert store.for_user(1).set_first_sound(sid, tid, 100, None) is True
    other = store.create_user("Other")
    assert store.for_user(other).set_first_sound(sid, tid, 5, None) is False
