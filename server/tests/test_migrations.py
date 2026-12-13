import sqlite3

from alembic import command
from alembic.config import Config

from app.store import SERVER_DIR


def test_sessions_from_before_tutor_names_survive_the_upgrade(tmp_path):
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", f"sqlite:///{tmp_path / 't.db'}")
    config.attributes["from_app"] = True
    command.upgrade(config, "0003")
    db = sqlite3.connect(tmp_path / "t.db")
    db.execute("INSERT INTO sessions (id, started_at) VALUES ('old', '2026-12-10')")
    db.commit()
    command.upgrade(config, "head")
    assert db.execute("SELECT id, tutor_name FROM sessions").fetchall() == [("old", None)]
    db.close()


def test_turns_from_before_idempotency_keys_survive_the_upgrade(tmp_path):
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", f"sqlite:///{tmp_path / 't.db'}")
    config.attributes["from_app"] = True
    command.upgrade(config, "0005")
    db = sqlite3.connect(tmp_path / "t.db")
    db.execute("INSERT INTO sessions (id, started_at) VALUES ('s', '2026-12-10')")
    for text in ("one", "two"):
        db.execute(
            "INSERT INTO turns (session_id, created_at, role, text) "
            "VALUES ('s', '2026-12-10', 'learner', ?)",
            (text,),
        )
    db.commit()
    command.upgrade(config, "head")
    # Turns without a key never collide with each other.
    assert db.execute("SELECT text, idempotency_key FROM turns").fetchall() == [
        ("one", None),
        ("two", None),
    ]
    db.close()
