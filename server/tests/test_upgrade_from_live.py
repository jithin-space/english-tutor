"""The live database is at migration 0019: upgrading it to head must keep every row.

The data is made up: two people, one with consent 0 and one with consent 2, talks, turns,
corrections, a plan, metrics. Nothing here is learner data."""

import sqlite3

import pytest
from alembic import command
from alembic.config import Config
from fastapi.testclient import TestClient
from sqlalchemy.exc import OperationalError

from app.config import Settings
from app.main import create_app
from app.store import SERVER_DIR

from .conftest import TOKEN, FakeSpeaker, FakeTranscriber, FakeTutor

NEW_TABLES = {
    "admin_audit",
    "tone_notes",
    "tone_tips",
    "daily_words",
    "lily_events",
    "practice_results",
}


def _config(db_path) -> Config:
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", f"sqlite:///{db_path}")
    config.attributes["from_app"] = True
    return config


def _tables(db: sqlite3.Connection) -> list[str]:
    rows = db.execute("SELECT name FROM sqlite_master WHERE type='table' ORDER BY 1")
    return [n for (n,) in rows if n != "alembic_version"]


def _snapshot(db: sqlite3.Connection) -> dict[str, tuple[list[str], list[tuple]]]:
    out = {}
    for table in _tables(db):
        columns = [r[1] for r in db.execute(f"PRAGMA table_info({table})")]
        rows = db.execute(f"SELECT {', '.join(columns)} FROM {table} ORDER BY 1, 2").fetchall()
        out[table] = (columns, rows)
    return out


def _fill(db: sqlite3.Connection) -> None:
    t = "2026-12-20 09:00:00"
    db.executescript(
        f"""
        INSERT OR REPLACE INTO users (id, display_name, is_admin, created_at) VALUES
            (1, 'Owner', 1, '{t}'), (2, 'Asha', 0, '{t}');
        INSERT INTO user_tokens (user_id, token_hash, device_name, source, created_at)
            VALUES (1, 'h1', 'phone', 'env', '{t}'), (2, 'h2', 'phone', 'invite', '{t}');
        INSERT INTO invites (user_id, code_hash, created_at, expires_at, used_at)
            VALUES (2, 'c2', '{t}', '2026-12-27 09:00:00', '{t}');
        INSERT OR REPLACE INTO user_profiles (user_id, tutor_name, level, strictness,
            consent_version,
            consent_at, daily_target_minutes) VALUES
            (1, 'Lily', 'B1', 'gentle', 0, NULL, 15),
            (2, NULL, 'A2', 'balanced', 2, '{t}', 10);
        INSERT INTO sessions (id, started_at, ended_at, summary_json, user_id, topic, topic_mode,
            target_minutes) VALUES
            ('s1', '{t}', '2026-12-20 09:12:00', '{{"summary": "ok"}}', 1, 'Work', 'free', 10),
            ('s2', '{t}', NULL, NULL, 2, NULL, 'auto', NULL);
        INSERT INTO turns (id, session_id, created_at, role, text, word_count) VALUES
            (1, 's1', '{t}', 'tutor', 'Hi there', 2), (2, 's1', '{t}', 'learner', 'I go', 2),
            (3, 's2', '{t}', 'learner', 'Hello', 1);
        INSERT INTO corrections (turn_id, original, corrected, explanation, pattern)
            VALUES (2, 'I go', 'I went', 'past tense', 'past_tense');
        INSERT INTO error_log (user_id, pattern, count, status, first_seen, last_seen,
            last_example, last_fix) VALUES
            (1, 'past_tense', 3, 'active', '{t}', '{t}', 'I go', 'I went');
        INSERT INTO learner_facts (user_id, key, category, fact, source_session_id, created_at,
            updated_at) VALUES (1, 'job', 'work', 'Works in IT.', 's1', '{t}', '{t}');
        INSERT INTO learning_plans (user_id, focus_skill, steps_json, updated_at, focus_pinned)
            VALUES (1, 'past tense', '[{{"kind": "talk"}}]', '{t}', 0);
        INSERT INTO turn_metrics (created_at, session_id, input_kind, streamed, total_ms,
            user_id) VALUES ('{t}', 's1', 'voice', 1, 4000, 1);
        INSERT INTO claude_calls (created_at, session_id, call, model, input_tokens,
            cache_read_tokens, cache_write_tokens, output_tokens, user_id) VALUES
            ('{t}', 's1', 'turn', 'm', 100, 0, 0, 20, 1);
        INSERT INTO feedback (created_at, session_id, kind, rating, user_id)
            VALUES ('{t}', 's1', 'session', 5, 1);
        INSERT INTO activities (user_id, session_id, kind, name, created_at, updated_at)
            VALUES (1, 's1', 'roleplay', 'Stand-up', '{t}', '{t}');
        """
    )
    db.commit()


def test_a_database_at_0019_upgrades_to_head_with_every_row_kept(tmp_path):
    path = tmp_path / "tutor.db"
    config = _config(path)
    command.upgrade(config, "0019")
    db = sqlite3.connect(path)
    _fill(db)
    before = _snapshot(db)
    assert sum(len(rows) for _, rows in before.values()) > 15

    command.upgrade(config, "head")

    after = _snapshot(db)
    for table, (columns, rows) in before.items():
        new_columns, _ = after[table]
        assert set(columns) <= set(new_columns), f"{table} lost a column"
        kept = db.execute(f"SELECT {', '.join(columns)} FROM {table} ORDER BY 1, 2").fetchall()
        assert kept == rows, f"{table} changed"
    assert set(after) - set(before) == NEW_TABLES
    assert all(not after[t][1] for t in NEW_TABLES)  # new tables start empty
    # New columns on old rows hold the safe defaults.
    assert db.execute("SELECT extended_minutes, summary_status FROM sessions").fetchall() == [
        (0, None),
        (0, None),
    ]
    assert db.execute("SELECT wording_tips FROM user_profiles").fetchall() == [(1,), (1,)]
    assert db.execute("SELECT topics FROM feedback").fetchall() == [("",)]
    assert db.execute("SELECT consent_version FROM user_profiles ORDER BY user_id").fetchall() == [
        (0,),
        (2,),
    ]
    db.close()


def test_the_app_starts_on_the_upgraded_database_and_serves_the_old_people(tmp_path):
    path = tmp_path / "tutor.db"
    config = _config(path)
    command.upgrade(config, "0019")
    db = sqlite3.connect(path)
    _fill(db)
    db.close()
    settings = Settings(api_token=TOKEN, data_dir=tmp_path)
    app = create_app(
        settings, transcriber=FakeTranscriber(), tutor=FakeTutor(), speaker=FakeSpeaker()
    )
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as client:
        assert client.get("/me").status_code == 200
        assert client.get("/stats").status_code == 200
        assert client.get("/plan").status_code == 200


def test_a_failure_halfway_leaves_the_earlier_steps_applied_and_the_old_code_can_still_run(
    tmp_path,
):
    """When 0029 fails, 0020 to 0028 stay applied and alembic_version says 0028: SQLite commits
    each step. Every step only adds, so code from migration 0019 still reads that database, and
    starting the new server again carries on from 0028."""
    path = tmp_path / "tutor.db"
    config = _config(path)
    command.upgrade(config, "0019")
    db = sqlite3.connect(path)
    _fill(db)
    before = _snapshot(db)
    db.close()

    # A leftover table makes step 0029 fail, as a real half-done earlier attempt could.
    db = sqlite3.connect(path)
    db.execute("CREATE TABLE daily_words (x INTEGER)")
    db.commit()
    db.close()
    with pytest.raises(OperationalError):
        command.upgrade(config, "head")

    db = sqlite3.connect(path)
    assert db.execute("SELECT version_num FROM alembic_version").fetchone() == ("0028",)
    for table, (columns, rows) in before.items():
        kept = db.execute(f"SELECT {', '.join(columns)} FROM {table} ORDER BY 1, 2").fetchall()
        assert kept == rows, f"{table} changed"
    db.close()

    db = sqlite3.connect(path)
    db.execute("DROP TABLE daily_words")
    db.commit()
    db.close()
    command.upgrade(config, "head")  # started again: it carries on from 0028
    db = sqlite3.connect(path)
    assert db.execute("SELECT version_num FROM alembic_version").fetchone() == ("0035",)
    db.close()
