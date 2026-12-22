import logging
import sqlite3
import threading
from datetime import UTC, datetime, timedelta

import pytest
from alembic import command
from alembic.config import Config
from fastapi.testclient import TestClient

from app import auth
from app.config import Settings
from app.main import create_app
from app.store import SERVER_DIR, Store

from .conftest import TOKEN


@pytest.fixture(autouse=True)
def no_delay(monkeypatch):
    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 0)


def make_app(tmp_path, fakes, token=TOKEN, **settings):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=token, data_dir=tmp_path, **settings)
    return create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)


@pytest.fixture
def app(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        yield app


def bearer(token):
    return {"Authorization": f"Bearer {token}"}


def invite(app, name="Asha", days=7, user_id=None):
    """A new person (or a new phone for `user_id`) and the code to pair it."""
    root: Store = app.state.store
    uid = user_id or root.create_user(name)
    code = auth.new_invite_code()
    root.create_invite(uid, auth.hash_invite_code(code), datetime.now(UTC) + timedelta(days=days))
    return uid, code


def pair(app, code, device="Pixel"):
    return TestClient(app).post("/auth/redeem", json={"code": code, "device_name": device})


def signed_in(app, name="Asha"):
    uid, code = invite(app, name)
    body = pair(app, code).json()
    return uid, TestClient(app, headers=bearer(body["token"])), body["token"]


# --- Pairing ---------------------------------------------------------------------------


def test_a_code_gives_a_token_that_works(app):
    uid, code = invite(app)
    response = pair(app, code)
    assert response.status_code == 200
    body = response.json()
    assert body["user_id"] == uid and body["display_name"] == "Asha"
    me = TestClient(app, headers=bearer(body["token"]))
    assert me.post("/sessions").status_code == 200


def test_a_code_works_once(app):
    _, code = invite(app)
    assert pair(app, code).status_code == 200
    again = pair(app, code)
    assert again.status_code == 404 and again.json()["code"] == "invite_invalid"


def test_codes_can_be_typed_loosely(app):
    _, code = invite(app)
    assert pair(app, "  " + code.lower().replace("-", " ") + " ").status_code == 200


def test_a_wrong_code_is_invalid(app):
    response = pair(app, "AAAA-BBBB-CCCC-DDDD-EEEE-FFFF-GG")
    assert response.status_code == 404 and response.json()["code"] == "invite_invalid"


def test_an_expired_code_says_so(app):
    _, code = invite(app, days=-1)
    response = pair(app, code)
    assert response.status_code == 410 and response.json()["code"] == "invite_expired"


def test_a_disabled_person_cannot_pair(app):
    uid, code = invite(app)
    app.state.store.set_disabled(uid, True)
    response = pair(app, code)
    assert response.status_code == 403 and response.json()["code"] == "user_disabled"


def test_two_phones_cannot_use_one_code(app):
    root: Store = app.state.store
    _, code = invite(app)
    results = []
    barrier = threading.Barrier(8)

    def go(n):
        barrier.wait()
        results.append(
            root.redeem_invite(
                auth.hash_invite_code(code),
                auth.hash_secret(f"token-{n}"),
                "phone",
                datetime.now(UTC),
            ).status
        )

    threads = [threading.Thread(target=go, args=(n,)) for n in range(8)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    assert results.count("ok") == 1 and results.count("invalid") == 7


def test_a_second_phone_for_the_same_person(app):
    uid, code = invite(app)
    first = pair(app, code, "Pixel").json()
    _, second_code = invite(app, user_id=uid)
    second = pair(app, second_code, "Tablet").json()
    assert first["token"] != second["token"] and first["user_id"] == second["user_id"]
    assert [u for u in app.state.store.list_users() if u.id == uid][0].devices == 2


def test_redeeming_is_rate_limited(app):
    client = TestClient(app)
    for _ in range(auth.REDEEM_FAILURES_PER_IP):
        assert client.post("/auth/redeem", json={"code": "WRONG"}).status_code == 404
    blocked = client.post("/auth/redeem", json={"code": "WRONG"})
    assert blocked.status_code == 429 and blocked.json()["code"] == "too_many_attempts"
    _, code = invite(app)
    assert pair(app, code).status_code == 200  # a good code always works


def test_the_limiter_forgets_addresses_with_no_recent_tries():
    now = [0.0]
    limiter = auth.RedeemLimiter(clock=lambda: now[0])
    limiter.failed("203.0.113.9")
    now[0] += auth.REDEEM_WINDOW_SECONDS + 1
    assert not limiter.blocked("203.0.113.9")
    assert limiter._by_ip == {}


def test_the_limiter_counts_everyone_together_and_forgets():
    now = [0.0]
    limiter = auth.RedeemLimiter(clock=lambda: now[0])
    for n in range(auth.REDEEM_FAILURES_GLOBAL):
        limiter.failed(f"10.0.0.{n}")  # a different address each time
    assert limiter.blocked("203.0.113.9")
    now[0] += auth.REDEEM_WINDOW_SECONDS + 1
    assert not limiter.blocked("203.0.113.9")


def test_a_wrong_code_waits_before_it_answers(app, monkeypatch):
    slept = []

    async def fake_sleep(seconds):
        slept.append(seconds)

    monkeypatch.setattr(auth, "INVALID_CODE_DELAY", 1.0)
    monkeypatch.setattr("app.main.asyncio.sleep", fake_sleep)
    pair(app, "NOPE")
    assert 1.0 in slept


# --- Tokens ------------------------------------------------------------------------------


def test_the_old_api_token_still_works_as_the_owner(app):
    owner = TestClient(app, headers=bearer(TOKEN))
    assert owner.post("/sessions").status_code == 200
    assert owner.get("/metrics/performance").status_code == 200  # the owner is admin
    users = app.state.store.list_users()
    assert users[0].id == 1 and users[0].is_admin


def test_no_token_or_a_wrong_token_is_401(app):
    for headers in ({}, bearer("nope"), {"Authorization": "Basic abc"}):
        response = TestClient(app, headers=headers).get("/stats")
        assert response.status_code == 401 and response.json()["code"] == "unauthorized"


def test_a_disabled_person_is_refused_at_once(app):
    uid, client, _ = signed_in(app)
    assert client.get("/stats").status_code == 200
    app.state.store.set_disabled(uid, True)
    response = client.get("/stats")
    assert response.status_code == 401 and response.json()["code"] == "user_disabled"
    app.state.store.set_disabled(uid, False)
    assert client.get("/stats").status_code == 200


def test_logout_ends_only_this_phone(app):
    uid, phone, phone_token = signed_in(app)
    _, code = invite(app, user_id=uid)
    tablet = TestClient(app, headers=bearer(pair(app, code, "Tablet").json()["token"]))
    assert phone.post("/auth/logout").status_code == 204
    assert phone.get("/stats").status_code == 401
    assert tablet.get("/stats").status_code == 200


def test_logout_with_the_owners_env_token_changes_nothing(app):
    owner = TestClient(app, headers=bearer(TOKEN))
    assert owner.get("/stats").status_code == 200
    assert owner.post("/auth/logout").status_code == 204
    assert owner.get("/stats").status_code == 200  # the owner's other devices are not signed out


def test_changing_api_token_replaces_the_owners_key(tmp_path, fakes):
    old, new = "old-token-0123456789-abcdefghijklmnop", "new-token-9876543210-zyxwvutsrqponm"
    with TestClient(make_app(tmp_path, fakes, token=old), headers=bearer(old)) as client:
        sid = client.post("/sessions").json()["session_id"]
    with TestClient(make_app(tmp_path, fakes, token=new)) as client:
        assert client.get("/stats", headers=bearer(old)).status_code == 401
        assert client.get("/stats", headers=bearer(new)).status_code == 200
        owner_session = client.post(f"/sessions/{sid}/end", headers=bearer(new))
        assert owner_session.status_code == 200  # same person, same data
    with TestClient(make_app(tmp_path, fakes, token=old)) as client:  # and back again
        assert client.get("/stats", headers=bearer(old)).status_code == 200


def test_last_used_is_written_at_most_once_a_minute():
    now = [0.0]
    last = auth.LastUsed(clock=lambda: now[0])
    assert last.due(1) and not last.due(1) and last.due(2)
    now[0] += auth.LAST_USED_EVERY_SECONDS + 1
    assert last.due(1)


def test_requests_do_not_write_last_used_every_time(app):
    uid, client, _ = signed_in(app)
    root: Store = app.state.store
    calls = []
    real = root.touch_token
    root.touch_token = lambda *a: (calls.append(a), real(*a))[1]  # type: ignore[method-assign]
    for _ in range(5):
        client.get("/stats")
    assert len(calls) <= 1


def test_tokens_and_codes_are_stored_only_as_hashes_and_never_logged(tmp_path, fakes, caplog):
    caplog.set_level(logging.DEBUG)
    app = make_app(tmp_path, fakes)
    with TestClient(app):
        uid, code = invite(app)
        body = pair(app, code).json()
        client = TestClient(app, headers=bearer(body["token"]))
        client.post("/auth/logout")
        pair(app, "WRONG-CODE")
    raw = (tmp_path / "tutor.db").read_bytes()
    wal = tmp_path / "tutor.db-wal"
    raw += wal.read_bytes() if wal.exists() else b""
    for secret in (body["token"], code, code.replace("-", ""), TOKEN):
        assert secret.encode() not in raw, "a secret is in the database file"
        assert secret not in caplog.text, "a secret is in the logs"
    db = sqlite3.connect(tmp_path / "tutor.db")
    hashes = {h for (h,) in db.execute("SELECT token_hash FROM user_tokens")}
    assert auth.hash_secret(body["token"]) in hashes and auth.hash_secret(TOKEN) in hashes
    db.close()


# --- Admin routes ------------------------------------------------------------------------


def test_metrics_are_for_admins_only(app):
    _, client, _ = signed_in(app)
    for path in ("/metrics/performance", "/metrics/cost"):
        response = client.get(path)
        assert response.status_code == 403 and response.json()["code"] == "forbidden"
    app.state.store.set_admin(2, True)
    assert client.get("/metrics/performance").status_code == 200


def test_metrics_can_be_filtered_and_split_by_person(app):
    owner = TestClient(app, headers=bearer(TOKEN))
    uid, asha, _ = signed_in(app)
    for who in (owner, asha, asha):
        sid = who.post("/sessions").json()["session_id"]
        who.post(f"/sessions/{sid}/turns", data={"text": "hello there"})
    everyone = owner.get("/metrics/performance").json()
    assert {u["user_id"]: u["turns"] for u in everyone["users"]} == {1: 1, uid: 2}
    only = owner.get("/metrics/performance", params={"user_id": uid}).json()
    assert only["windows"][0]["turns"] == 2 and len(only["users"]) == 1
    cost = owner.get("/metrics/cost").json()
    assert set(cost["by_user"]) == {"1", str(uid)}
    assert owner.get("/metrics/cost", params={"user_id": uid}).json()["sessions_counted"] == 2


# --- Database ----------------------------------------------------------------------------


def test_the_database_uses_wal_and_a_busy_timeout(tmp_path):
    store = Store.for_data_dir(tmp_path)
    with store._db() as db:
        assert db.connection().exec_driver_sql("PRAGMA journal_mode").scalar() == "wal"
        assert db.connection().exec_driver_sql("PRAGMA busy_timeout").scalar() == 5000
        assert db.connection().exec_driver_sql("PRAGMA foreign_keys").scalar() == 1


def test_an_unscoped_store_cannot_read_a_persons_data(tmp_path):
    store = Store.for_data_dir(tmp_path)
    with pytest.raises(RuntimeError):
        store.create_session()
    with pytest.raises(RuntimeError):
        store.learner_notes()


def test_a_store_for_one_person_does_not_see_anothers_session(tmp_path):
    root = Store.for_data_dir(tmp_path)
    other = root.create_user("Asha")
    sid = root.for_user(1).create_session()
    assert root.for_user(1).session_state(sid) == "open"
    assert root.for_user(other).session_state(sid) is None
    with pytest.raises(KeyError):
        root.for_user(other).history(sid)
    with pytest.raises(KeyError):
        root.for_user(other).add_turn(sid, "learner", "hi")


# --- Migration ---------------------------------------------------------------------------


def alembic_config(tmp_path):
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", f"sqlite:///{tmp_path / 't.db'}")
    config.attributes["from_app"] = True
    return config


def old_database(tmp_path):
    config = alembic_config(tmp_path)
    command.upgrade(config, "0010")
    db = sqlite3.connect(tmp_path / "t.db")
    db.execute(
        "INSERT INTO sessions (id, started_at, tutor_name) VALUES ('s1','2026-12-10','Lily')"
    )
    db.execute(
        "INSERT INTO turns (session_id, created_at, role, text) VALUES "
        "('s1','2026-12-10','learner','I goes to office')"
    )
    db.execute(
        "INSERT INTO error_log (pattern,count,status,sessions_absent,first_seen,last_seen,"
        "last_example,last_fix) VALUES ('verb_form',3,'active',0,'2026-12-10','2026-12-10','a','b')"
    )
    db.execute(
        "INSERT INTO learner_facts (key,category,fact,source_session_id,created_at,updated_at) "
        "VALUES ('job','work','Builds maps','s1','2026-12-10','2026-12-10')"
    )
    db.execute(
        "INSERT INTO turn_metrics (created_at, session_id, input_kind, streamed, total_ms) "
        "VALUES ('2026-12-10','s1','text',0,4000)"
    )
    db.execute(
        "INSERT INTO claude_calls (created_at, session_id, call, model, input_tokens,"
        "cache_read_tokens,cache_write_tokens,output_tokens) VALUES "
        "('2026-12-10','s1','turn','m',10,0,0,5)"
    )
    db.execute(
        "INSERT INTO feedback (created_at, session_id, kind, rating) "
        "VALUES ('2026-12-10','s1','bug',4)"
    )
    db.commit()
    db.close()
    return config


def test_everything_that_exists_goes_to_the_owner(tmp_path):
    config = old_database(tmp_path)
    command.upgrade(config, "head")
    db = sqlite3.connect(tmp_path / "t.db")
    assert db.execute("SELECT id, display_name, is_admin FROM users").fetchall() == [
        (1, "Owner", 1)
    ]
    for table in (
        "sessions",
        "error_log",
        "learner_facts",
        "turn_metrics",
        "claude_calls",
        "feedback",
    ):
        assert db.execute(f"SELECT DISTINCT user_id FROM {table}").fetchall() == [(1,)], table
    assert db.execute("SELECT pattern, count FROM error_log").fetchall() == [("verb_form", 3)]
    assert db.execute("SELECT key, fact FROM learner_facts").fetchall() == [("job", "Builds maps")]
    assert db.execute("SELECT text FROM turns").fetchall() == [("I goes to office",)]
    assert db.execute("SELECT consent_version FROM user_profiles WHERE user_id = 1").fetchone() == (
        0,
    )
    assert db.execute("PRAGMA foreign_key_check").fetchall() == []
    db.close()


def test_the_migration_keeps_a_working_copy_of_the_old_database(tmp_path):
    config = old_database(tmp_path)
    command.upgrade(config, "head")
    copies = list(tmp_path.glob("t.db.before-0011-*"))
    assert len(copies) == 1
    old = sqlite3.connect(copies[0])
    assert old.execute("SELECT id FROM sessions").fetchall() == [("s1",)]
    assert "users" not in {r[0] for r in old.execute("SELECT name FROM sqlite_master")}
    old.close()


def test_the_new_keys_let_two_people_have_the_same_pattern_and_fact(tmp_path):
    config = old_database(tmp_path)
    command.upgrade(config, "head")
    db = sqlite3.connect(tmp_path / "t.db")
    db.execute("INSERT INTO users (id, display_name, created_at) VALUES (2,'Asha','2026-12-11')")
    db.execute("INSERT INTO sessions (id, user_id, started_at) VALUES ('s2',2,'2026-12-11')")
    db.execute(
        "INSERT INTO error_log (user_id,pattern,count,first_seen,last_seen,last_example,last_fix)"
        " VALUES (2,'verb_form',1,'2026-12-11','2026-12-11','x','y')"
    )
    db.execute(
        "INSERT INTO learner_facts (user_id,key,category,fact,source_session_id,created_at,"
        "updated_at) VALUES (2,'job','work','Teacher','s2','2026-12-11','2026-12-11')"
    )
    db.commit()
    with pytest.raises(sqlite3.IntegrityError):
        db.execute(
            "INSERT INTO error_log (user_id,pattern,count,first_seen,last_seen,last_example,"
            "last_fix) VALUES (2,'verb_form',1,'x','x','x','x')"
        )
    db.close()


def test_a_row_without_a_user_is_an_error_not_the_owner(tmp_path):
    config = old_database(tmp_path)
    command.upgrade(config, "head")
    db = sqlite3.connect(tmp_path / "t.db")
    with pytest.raises(sqlite3.IntegrityError):
        db.execute("INSERT INTO sessions (id, started_at) VALUES ('x','2026-12-12')")
    db.close()


def test_the_migration_cannot_be_undone_in_place(tmp_path):
    config = old_database(tmp_path)
    command.upgrade(config, "head")
    with pytest.raises(NotImplementedError, match="restore"):
        command.downgrade(config, "0010")


def test_a_new_database_has_the_owner_and_makes_no_backup(tmp_path):
    Store.for_data_dir(tmp_path)
    assert list(tmp_path.glob("*.before-*")) == []
    assert Store.for_data_dir(tmp_path).list_users()[0].id == 1
