"""Persistence for sessions, turns, corrections and the learner's error log."""

import logging
import re
import uuid
from dataclasses import dataclass
from datetime import datetime, timedelta
from pathlib import Path
from typing import Any, cast

from alembic import command
from alembic.config import Config
from sqlalchemy import create_engine, delete, event, func, select
from sqlalchemy.engine import CursorResult, Engine
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, sessionmaker

from .coaching import Clarity, TurnSignals
from .cost import CallRecord
from .db import (
    ClaudeCallRow,
    CorrectionRow,
    ErrorLogRow,
    FeedbackRow,
    LearnerFactRow,
    SessionRow,
    TurnMetricRow,
    TurnRow,
    utcnow,
)
from .metrics import Sample, TokenUsage, TurnRecorder
from .schemas import Correction, FactUpdate, Message, SessionReview, SessionSummary
from .stats import SessionActivity

SERVER_DIR = Path(__file__).resolve().parent.parent
# An error pattern absent for this many sessions in a row counts as fixed.
FIXED_AFTER_SESSIONS = 3
# A session only counts as evidence that a pattern is gone if the learner spoke
# at least this much in it.
EVIDENCE_MIN_LEARNER_TURNS = 3
EVIDENCE_MIN_LEARNER_WORDS = 50

log = logging.getLogger("english_tutor")


@dataclass(frozen=True)
class FeedbackRecord:
    id: int
    created_at: datetime
    session_id: str | None
    kind: str
    rating: int | None
    text: str | None
    app_version: str | None
    device_model: str | None
    network: str | None
    read: bool


def _feedback_record(row: FeedbackRow) -> FeedbackRecord:
    return FeedbackRecord(
        id=row.id,
        created_at=row.created_at,
        session_id=row.session_id,
        kind=row.kind,
        rating=row.rating,
        text=row.text,
        app_version=row.app_version,
        device_model=row.device_model,
        network=row.network,
        read=row.read_at is not None,
    )


MAX_SESSION_MINUTES = 60  # an app left open and forgotten must not count as hours of speaking


def active_minutes(started: datetime, last_learner_turn: datetime) -> float:
    """Minutes from the start of a session to the learner's last turn, at most an hour."""
    seconds = (last_learner_turn - started).total_seconds()
    return round(min(max(seconds, 0.0) / 60, MAX_SESSION_MINUTES), 1)


def _word_count(text: str) -> int:
    return len(re.findall(r"[A-Za-z']+", text))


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

    def create_session(self, tutor_name: str | None = None) -> str:
        session_id = uuid.uuid4().hex
        with self._db() as db, db.begin():
            db.add(SessionRow(id=session_id, tutor_name=tutor_name))
        return session_id

    def tutor_name(self, session_id: str, default: str) -> str:
        """This session's tutor name; sessions from before names existed get the default."""
        with self._db() as db:
            row = db.get(SessionRow, session_id)
        return (row.tutor_name if row else None) or default

    def session_state(self, session_id: str) -> str | None:
        """Returns 'open', 'ended', or None if the session does not exist."""
        with self._db() as db:
            row = db.get(SessionRow, session_id)
        if row is None:
            return None
        return "ended" if row.ended_at else "open"

    def add_turn(self, session_id: str, role: str, text: str, audio_path: str | None = None) -> int:
        with self._db() as db, db.begin():
            turn = TurnRow(
                session_id=session_id,
                role=role,
                text=text,
                audio_path=audio_path,
                word_count=_word_count(text),
            )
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
        signals: TurnSignals | None = None,
        idempotency_key: str | None = None,
    ) -> int:
        """Saves a learner turn, its corrections and the tutor's reply in one
        transaction. Returns the tutor turn's id."""
        with self._db() as db, db.begin():
            learner = TurnRow(
                session_id=session_id,
                role="learner",
                text=learner_text,
                audio_path=audio_path,
                word_count=signals.word_count if signals else _word_count(learner_text),
                filler_count=signals.filler_count if signals else None,
                restart_count=signals.restart_count if signals else None,
                clarity=signals.clarity if signals else None,
                idempotency_key=idempotency_key,
            )
            learner.corrections = [CorrectionRow(**c.model_dump()) for c in corrections]
            tutor = TurnRow(
                session_id=session_id,
                role="tutor",
                text=tutor_reply,
                word_count=_word_count(tutor_reply),
            )
            db.add_all([learner, tutor])
            db.flush()
            return tutor.id

    def find_exchange(
        self, session_id: str, idempotency_key: str
    ) -> tuple[str, str, list[Correction], int] | None:
        """The turn already saved for this key: (learner text, tutor reply, corrections,
        tutor turn id), or None."""
        with self._db() as db:
            learner = db.scalars(
                select(TurnRow).where(
                    TurnRow.session_id == session_id,
                    TurnRow.idempotency_key == idempotency_key,
                )
            ).first()
            if learner is None:
                return None
            tutor = db.scalars(
                select(TurnRow)
                .where(
                    TurnRow.session_id == session_id,
                    TurnRow.role == "tutor",
                    TurnRow.id > learner.id,
                )
                .order_by(TurnRow.id)
            ).first()
            if tutor is None:  # cannot happen: both rows are saved in one transaction
                return None
            corrections = [
                Correction(
                    original=c.original,
                    corrected=c.corrected,
                    explanation=c.explanation,
                    pattern=c.pattern,
                )
                for c in learner.corrections
            ]
            return learner.text, tutor.text, corrections, tutor.id

    def history(self, session_id: str) -> list[Message]:
        with self._db() as db:
            rows = db.scalars(
                select(TurnRow).where(TurnRow.session_id == session_id).order_by(TurnRow.id)
            ).all()
        return [Message(role=r.role, text=r.text) for r in rows]

    def learner_signals(self, session_id: str) -> list[TurnSignals]:
        """Rated learner turns of this session, oldest first."""
        with self._db() as db:
            rows = db.scalars(
                select(TurnRow)
                .where(
                    TurnRow.session_id == session_id,
                    TurnRow.role == "learner",
                    TurnRow.clarity.is_not(None),
                )
                .order_by(TurnRow.id)
            ).all()
        return [
            TurnSignals(
                r.word_count or 0,
                r.filler_count or 0,
                r.restart_count or 0,
                cast(Clarity, r.clarity),
            )
            for r in rows
        ]

    def word_counts(self, session_id: str) -> tuple[int, int]:
        """(learner words, tutor words) spoken in this session."""
        with self._db() as db:
            rows = db.execute(
                select(TurnRow.role, func.coalesce(func.sum(TurnRow.word_count), 0))
                .where(TurnRow.session_id == session_id)
                .group_by(TurnRow.role)
            ).all()
        totals = {role: int(total) for role, total in rows}
        return totals.get("learner", 0), totals.get("tutor", 0)

    def practice_sessions(
        self, min_learner_turns: int, since: datetime | None = None
    ) -> list[SessionActivity]:
        """Sessions with at least `min_learner_turns` learner turns, ended or not,
        with their learner words, fillers and restarts summed in SQL. `since` limits them
        to sessions that started then or later."""
        learner = TurnRow.role == "learner"
        query = (
            select(
                SessionRow.started_at,
                func.coalesce(func.sum(TurnRow.word_count), 0),
                func.coalesce(func.sum(TurnRow.filler_count), 0),
                func.coalesce(func.sum(TurnRow.restart_count), 0),
                func.max(TurnRow.created_at),
            )
            .join(TurnRow, (TurnRow.session_id == SessionRow.id) & learner)
            .group_by(SessionRow.id, SessionRow.started_at)
            .having(func.count(TurnRow.id) >= min_learner_turns)
            .order_by(SessionRow.started_at)
        )
        if since is not None:
            query = query.where(SessionRow.started_at >= since)
        with self._db() as db:
            rows = db.execute(query).all()
        return [
            SessionActivity(
                started,
                int(words),
                int(fillers),
                int(restarts),
                minutes=active_minutes(started, last_turn),
            )
            for started, words, fillers, restarts, last_turn in rows
        ]

    def focus_patterns(self, limit: int = 2) -> list[str]:
        """The learner's most frequent error patterns, to practise this session."""
        return [e.pattern for e in self.top_errors(limit)]

    def end_session(self, session_id: str, review: SessionReview) -> None:
        """Saves the summary, updates the error log and applies profile changes."""
        now = utcnow()
        summary = SessionSummary(**review.model_dump(exclude={"profile_updates"}))
        with self._db() as db, db.begin():
            session = db.get(SessionRow, session_id)
            if session is None:
                raise KeyError(session_id)
            session.ended_at = now
            session.summary_json = summary.model_dump_json()
            self._update_error_log(db, summary, now, self._is_evidence(db, session_id))
            self._apply_fact_updates(db, review.profile_updates, session_id, now)

    @staticmethod
    def _is_evidence(db: Session, session_id: str) -> bool:
        """True if the learner spoke enough for a missing pattern to mean something."""
        turns, words = db.execute(
            select(func.count(TurnRow.id), func.coalesce(func.sum(TurnRow.word_count), 0)).where(
                TurnRow.session_id == session_id, TurnRow.role == "learner"
            )
        ).one()
        return bool(turns >= EVIDENCE_MIN_LEARNER_TURNS or words >= EVIDENCE_MIN_LEARNER_WORDS)

    @staticmethod
    def _update_error_log(
        db: Session, summary: SessionSummary, now: datetime, evidence: bool
    ) -> None:
        seen = {e.pattern: e for e in summary.errors}
        for row in db.scalars(select(ErrorLogRow)).all():
            if row.pattern in seen or not evidence:
                continue
            row.sessions_absent += 1
            if row.status == "active" and row.sessions_absent >= FIXED_AFTER_SESSIONS:
                row.status = "fixed"
        for pattern, error in seen.items():
            log_row = db.get(ErrorLogRow, pattern)
            if log_row is None:
                db.add(
                    ErrorLogRow(
                        pattern=pattern,
                        count=1,
                        status="active",
                        sessions_absent=0,
                        first_seen=now,
                        last_seen=now,
                        last_example=error.example,
                        last_fix=error.fix,
                    )
                )
            else:
                log_row.count += 1
                log_row.status = "active"  # a fixed pattern that returns resurfaces
                log_row.sessions_absent = 0
                log_row.last_seen = now
                log_row.last_example = error.example
                log_row.last_fix = error.fix

    @staticmethod
    def _apply_fact_updates(
        db: Session, updates: list[FactUpdate], session_id: str, now: datetime
    ) -> None:
        for update in updates:
            row = db.get(LearnerFactRow, update.key)
            if update.action == "remove":
                if row is not None:
                    db.delete(row)
            elif row is None:
                db.add(
                    LearnerFactRow(
                        key=update.key,
                        category=update.category,
                        fact=update.fact,
                        source_session_id=session_id,
                        created_at=now,
                        updated_at=now,
                    )
                )
            else:  # "add" for a known key is treated as an update: no duplicates
                row.category = update.category
                row.fact = update.fact
                row.source_session_id = session_id
                row.updated_at = now
            db.flush()

    def learner_facts(self) -> list[LearnerFactRow]:
        with self._db() as db:
            return list(
                db.scalars(
                    select(LearnerFactRow).order_by(
                        LearnerFactRow.category, LearnerFactRow.updated_at.desc()
                    )
                ).all()
            )

    def top_errors(self, limit: int = 5) -> list[ErrorLogRow]:
        """Active error patterns, most frequent first."""
        with self._db() as db:
            return list(
                db.scalars(
                    select(ErrorLogRow)
                    .where(ErrorLogRow.status == "active")
                    .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
                    .limit(limit)
                ).all()
            )

    def fixed_errors(self) -> list[str]:
        with self._db() as db:
            return list(
                db.scalars(select(ErrorLogRow.pattern).where(ErrorLogRow.status == "fixed")).all()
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
        """What the tutor knows about the learner, read at the start of every turn."""
        lines: list[str] = []
        facts = self.learner_facts()
        if facts:
            lines.append("About the learner:")
            lines += [f"- [{f.category}] {f.fact}" for f in facts]
        errors = self.top_errors()
        if errors:
            lines.append("Recurring error patterns (most frequent first):")
            lines += [
                f'- {e.pattern} (seen in {e.count} sessions), e.g. "{e.last_example}" '
                f"-> {e.last_fix}"
                for e in errors
            ]
        fixed = self.fixed_errors()
        if fixed:
            lines.append(
                "Patterns they have fixed (praise them if these stay correct): " + ", ".join(fixed)
            )
        last = self.last_summary()
        if last:
            lines.append(f"Last session: {last.summary}")
            if last.focus_next:
                lines.append("Focus for this session: " + "; ".join(last.focus_next))
        return "\n".join(lines)

    def known_facts_text(self) -> str:
        """The current profile in key form, so Claude can update facts by key."""
        return "\n".join(f"{f.key} [{f.category}]: {f.fact}" for f in self.learner_facts())

    def add_turn_metric(self, recorder: TurnRecorder) -> None:
        usage = recorder.usage
        with self._db() as db, db.begin():
            db.add(
                TurnMetricRow(
                    session_id=recorder.session_id,
                    input_kind=recorder.input_kind,
                    streamed=recorder.streamed,
                    upload_bytes=recorder.upload_bytes,
                    upload_ms=recorder.upload_ms,
                    stt_ms=recorder.stt_ms,
                    tutor_ms=recorder.tutor_ms,
                    tts_ms=recorder.tts_ms,
                    first_audio_ms=recorder.first_audio_ms,
                    turn_id=recorder.turn_id,
                    total_ms=recorder.total_ms,
                    model=usage[-1].model if usage else None,
                    input_tokens=sum(u.input_tokens for u in usage) if usage else None,
                    cache_read_tokens=sum(u.cache_read_tokens for u in usage) if usage else None,
                    cache_write_tokens=sum(u.cache_write_tokens for u in usage) if usage else None,
                    output_tokens=sum(u.output_tokens for u in usage) if usage else None,
                    error_stage=recorder.error_stage,
                    error_code=recorder.error_code,
                    error_name=recorder.error_name,
                    app_version=recorder.app_version,
                    network=recorder.network,
                )
            )

    def set_first_sound(
        self, session_id: str, turn_id: int, first_sound_ms: int, network: str | None
    ) -> bool:
        """Adds the app-measured delay to the turn's metric. False if there is no such turn
        metric (yet). Sending again overwrites, so a retry is harmless."""
        with self._db() as db, db.begin():
            row = db.scalars(
                select(TurnMetricRow)
                .where(TurnMetricRow.session_id == session_id, TurnMetricRow.turn_id == turn_id)
                .where(TurnMetricRow.error_stage.is_(None))
            ).first()
            if row is None:
                return False
            row.first_sound_ms = first_sound_ms
            if network:
                row.network = network
            return True

    def metric_samples(self, since: datetime, session_id: str | None = None) -> list[Sample]:
        query = select(TurnMetricRow).where(TurnMetricRow.created_at >= since)
        if session_id:
            query = query.where(TurnMetricRow.session_id == session_id)
        with self._db() as db:
            rows = db.scalars(query.order_by(TurnMetricRow.id)).all()
        return [
            Sample(
                created_at=r.created_at,
                session_id=r.session_id,
                upload_bytes=r.upload_bytes,
                upload_ms=r.upload_ms,
                stt_ms=r.stt_ms,
                tutor_ms=r.tutor_ms,
                tts_ms=r.tts_ms,
                first_audio_ms=r.first_audio_ms,
                first_sound_ms=r.first_sound_ms,
                total_ms=r.total_ms,
                input_tokens=r.input_tokens,
                cache_read_tokens=r.cache_read_tokens,
                output_tokens=r.output_tokens,
                error_stage=r.error_stage,
                error_name=r.error_name,
                app_version=r.app_version,
                network=r.network,
            )
            for r in rows
        ]

    def add_claude_calls(self, session_id: str, usage: list[TokenUsage]) -> None:
        """Saves the tokens of each Claude call. Never raises: cost data must not fail a turn."""
        if not usage:
            return
        try:
            with self._db() as db, db.begin():
                db.add_all(
                    ClaudeCallRow(
                        session_id=session_id,
                        call=u.call,
                        model=u.model,
                        input_tokens=u.input_tokens,
                        cache_read_tokens=u.cache_read_tokens,
                        cache_write_tokens=u.cache_write_tokens,
                        output_tokens=u.output_tokens,
                        ms=u.ms,
                    )
                    for u in usage
                )
        except Exception:
            log.exception("Could not save Claude token usage")

    def claude_calls(self, since: datetime, session_id: str | None = None) -> list[CallRecord]:
        query = select(ClaudeCallRow).where(ClaudeCallRow.created_at >= since)
        if session_id:
            query = query.where(ClaudeCallRow.session_id == session_id)
        with self._db() as db:
            rows = db.scalars(query.order_by(ClaudeCallRow.id)).all()
        return [
            CallRecord(
                created_at=r.created_at,
                session_id=r.session_id,
                call=r.call,
                input_tokens=r.input_tokens,
                cache_read_tokens=r.cache_read_tokens,
                cache_write_tokens=r.cache_write_tokens,
                output_tokens=r.output_tokens,
                model=r.model,
            )
            for r in rows
        ]

    def save_feedback(
        self,
        session_id: str | None,
        *,
        kind: str,
        rating: int | None,
        text: str | None,
        app_version: str | None,
        device_model: str | None,
        network: str | None,
    ) -> tuple[int, bool]:
        """Saves feedback. A session keeps one item: sending again replaces it and makes it
        unread again. Returns (id, replaced)."""
        for attempt in (1, 2):
            try:
                return self._save_feedback(
                    session_id, kind, rating, text, app_version, device_model, network
                )
            except IntegrityError:
                # Two sends for one session at once: the second finds the first and replaces it.
                if attempt == 2 or session_id is None:
                    raise
        raise AssertionError("unreachable")

    def _save_feedback(
        self,
        session_id: str | None,
        kind: str,
        rating: int | None,
        text: str | None,
        app_version: str | None,
        device_model: str | None,
        network: str | None,
    ) -> tuple[int, bool]:
        with self._db() as db, db.begin():
            row = (
                db.scalars(select(FeedbackRow).where(FeedbackRow.session_id == session_id)).first()
                if session_id
                else None
            )
            replaced = row is not None
            if row is None:
                row = FeedbackRow(session_id=session_id)
                db.add(row)
            row.created_at = utcnow()
            row.kind = kind
            row.rating = rating
            row.text = text
            row.app_version = app_version
            row.device_model = device_model
            row.network = network
            row.read_at = None
            db.flush()
            return row.id, replaced

    def list_feedback(self, unread_only: bool, limit: int = 100) -> list[FeedbackRecord]:
        query = select(FeedbackRow).order_by(FeedbackRow.created_at.desc(), FeedbackRow.id.desc())
        if unread_only:
            query = query.where(FeedbackRow.read_at.is_(None))
        with self._db() as db:
            return [_feedback_record(r) for r in db.scalars(query.limit(limit)).all()]

    def mark_feedback_read(self, ids: list[int] | None) -> int:
        """Marks unread feedback as read: the given ids, or all of it. Returns how many."""
        query = select(FeedbackRow).where(FeedbackRow.read_at.is_(None))
        if ids is not None:
            query = query.where(FeedbackRow.id.in_(ids))
        with self._db() as db, db.begin():
            rows = db.scalars(query).all()
            for row in rows:
                row.read_at = utcnow()
            return len(rows)

    def prune_metrics(self, older_than_days: int) -> int:
        cutoff = utcnow() - timedelta(days=older_than_days)
        removed = 0
        with self._db() as db, db.begin():
            for table in (TurnMetricRow, ClaudeCallRow):
                result = cast(
                    CursorResult[Any],
                    db.execute(delete(table).where(table.created_at < cutoff)),
                )
                removed += result.rowcount
        return removed
