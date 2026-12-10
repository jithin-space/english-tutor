"""Persistence for sessions, turns, corrections and the learner's error log."""

import uuid
from pathlib import Path

from alembic import command
from alembic.config import Config
from sqlalchemy import create_engine, event, select
from sqlalchemy.engine import Engine
from sqlalchemy.orm import Session, sessionmaker

from .db import CorrectionRow, ErrorLogRow, SessionRow, TurnRow, utcnow
from .schemas import Correction, Message, SessionSummary

SERVER_DIR = Path(__file__).resolve().parent.parent


def migrate(database_url: str) -> None:
    """Bring the database schema up to date with Alembic."""
    config = Config(str(SERVER_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(SERVER_DIR / "migrations"))
    config.set_main_option("sqlalchemy.url", database_url)
    config.attributes["from_app"] = True
    command.upgrade(config, "head")


def _enable_sqlite_foreign_keys(engine: Engine) -> None:
    @event.listens_for(engine, "connect")
    def _on_connect(dbapi_connection, _record):  # type: ignore[no-untyped-def]
        dbapi_connection.execute("PRAGMA foreign_keys = ON")


class Store:
    def __init__(self, database_url: str) -> None:
        migrate(database_url)
        self._engine = create_engine(database_url)
        if self._engine.dialect.name == "sqlite":
            _enable_sqlite_foreign_keys(self._engine)
        self._sessions = sessionmaker(self._engine, expire_on_commit=False)

    @classmethod
    def for_data_dir(cls, data_dir: Path) -> "Store":
        data_dir.mkdir(parents=True, exist_ok=True)
        return cls(f"sqlite:///{data_dir / 'tutor.db'}")

    def _db(self) -> Session:
        return self._sessions()

    def create_session(self) -> str:
        session_id = uuid.uuid4().hex
        with self._db() as db, db.begin():
            db.add(SessionRow(id=session_id))
        return session_id

    def session_state(self, session_id: str) -> str | None:
        """Returns 'open', 'ended', or None if the session does not exist."""
        with self._db() as db:
            row = db.get(SessionRow, session_id)
        if row is None:
            return None
        return "ended" if row.ended_at else "open"

    def add_turn(self, session_id: str, role: str, text: str, audio_path: str | None = None) -> int:
        with self._db() as db, db.begin():
            turn = TurnRow(session_id=session_id, role=role, text=text, audio_path=audio_path)
            db.add(turn)
            db.flush()
            return turn.id

    def add_exchange(
        self,
        session_id: str,
        *,
        learner_text: str,
        audio_path: str | None,
        corrections: list[Correction],
        tutor_reply: str,
    ) -> int:
        """Saves a learner turn, its corrections and the tutor's reply in one
        transaction. Returns the tutor turn's id."""
        with self._db() as db, db.begin():
            learner = TurnRow(
                session_id=session_id, role="learner", text=learner_text, audio_path=audio_path
            )
            learner.corrections = [CorrectionRow(**c.model_dump()) for c in corrections]
            tutor = TurnRow(session_id=session_id, role="tutor", text=tutor_reply)
            db.add_all([learner, tutor])
            db.flush()
            return tutor.id

    def history(self, session_id: str) -> list[Message]:
        with self._db() as db:
            rows = db.scalars(
                select(TurnRow).where(TurnRow.session_id == session_id).order_by(TurnRow.id)
            ).all()
        return [Message(role=r.role, text=r.text) for r in rows]

    def end_session(self, session_id: str, summary: SessionSummary) -> None:
        now = utcnow()
        with self._db() as db, db.begin():
            session = db.get(SessionRow, session_id)
            if session is None:
                raise KeyError(session_id)
            session.ended_at = now
            session.summary_json = summary.model_dump_json()
            for error in summary.errors:
                row = db.get(ErrorLogRow, error.pattern)
                if row is None:
                    db.add(
                        ErrorLogRow(
                            pattern=error.pattern,
                            count=1,
                            first_seen=now,
                            last_seen=now,
                            last_example=error.example,
                            last_fix=error.fix,
                        )
                    )
                else:
                    row.count += 1
                    row.last_seen = now
                    row.last_example = error.example
                    row.last_fix = error.fix

    def top_errors(self, limit: int = 5) -> list[ErrorLogRow]:
        with self._db() as db:
            return list(
                db.scalars(
                    select(ErrorLogRow)
                    .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
                    .limit(limit)
                ).all()
            )

    def last_summary(self) -> SessionSummary | None:
        with self._db() as db:
            summary_json = db.scalar(
                select(SessionRow.summary_json)
                .where(SessionRow.summary_json.is_not(None))
                .order_by(SessionRow.ended_at.desc())
                .limit(1)
            )
        return SessionSummary.model_validate_json(summary_json) if summary_json else None

    def learner_notes(self) -> str:
        """A short text the tutor reads before each turn."""
        lines: list[str] = []
        errors = self.top_errors()
        if errors:
            lines.append("Recurring error patterns (most frequent first):")
            lines += [
                f'- {e.pattern} (seen in {e.count} sessions), e.g. "{e.last_example}" '
                f"-> {e.last_fix}"
                for e in errors
            ]
        last = self.last_summary()
        if last and last.focus_next:
            lines.append("Focus for this session: " + "; ".join(last.focus_next))
        return "\n".join(lines)
