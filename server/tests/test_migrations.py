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
