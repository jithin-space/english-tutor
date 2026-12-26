"""Persistence for sessions, turns, corrections and the learner's error log."""

import copy
import json
import logging
import re
import shutil
import uuid
from dataclasses import dataclass, field, replace
from datetime import UTC, datetime, timedelta
from pathlib import Path
from typing import Any, Literal, cast

from alembic import command
from alembic.config import Config
from sqlalchemy import create_engine, delete, event, func, or_, select, update
from sqlalchemy.engine import CursorResult, Engine
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, sessionmaker

from . import practice, priority, tone, words
from .coaching import Clarity, TurnSignals
from .cost import CallRecord
from .db import (
    OWNER_ID,
    ActivityRow,
    AdminAuditRow,
    ClaudeCallRow,
    CorrectionRow,
    DailyWordRow,
    ErrorLogRow,
    FeedbackRow,
    InviteRow,
    LearnerFactRow,
    LearningPlanRow,
    LilyEventRow,
    PracticeResultRow,
    SessionRow,
    ToneNoteRow,
    ToneTipRow,
    TurnMetricRow,
    TurnRow,
    UserProfileRow,
    UserRow,
    UserTokenRow,
    utcnow,
)
from .metrics import Sample, TokenUsage, TurnRecorder
from .opening import OFFER_MAX_LEARNER_TURNS, Offer
from .patterns import is_named
from .plan import (
    MAX_STEPS,
    Plan,
    PlanInputs,
    Step,
    apply_change,
    build_plan,
    clean_focus,
    dump_steps,
    load_steps,
    skip,
)
from .profile import Profile, render_profile
from .progress import MistakeRow, ProgressTurn
from .schemas import (
    Correction,
    FactUpdate,
    Message,
    SessionReview,
    SessionSummary,
    ToneNote,
)
from .stats import SessionActivity

PROFILE_EXPORT_FIELDS = (
    "display_name",
    "tutor_name",
    "level",
    "strictness",
    "goals",
    "job_domain",
    "native_language",
    "interests",
    "daily_target_minutes",
    "consent_version",
    "consent_at",
    "adult_confirmed_at",
    "age_group",
    "welcomed_at",
    "name_sound",
    "wording_tips",
)
SERVER_DIR = Path(__file__).resolve().parent.parent
# An error pattern absent for this many sessions in a row counts as fixed.
FIXED_AFTER_SESSIONS = 3
# A session only counts as evidence that a pattern is gone if the learner spoke
# at least this much in it.
EVIDENCE_MIN_LEARNER_TURNS = 3
EVIDENCE_MIN_LEARNER_WORDS = 50

# An activity needs this many learner turns to be worth resuming; with less it is dropped.
ACTIVITY_MIN_LEARNER_TURNS = 2
ACTIVITY_LINE_MAX = 300
# Finished and declined activities are only needed for "today"; older ones are removed.
ACTIVITY_KEEP_DAYS = 2

ActivityKind = Literal["topic", "roleplay"]

log = logging.getLogger("english_tutor")


@dataclass(frozen=True)
class Activity:
    """Where the learner stopped (issue #207). `last_tutor_line` is the only text kept."""

    id: int
    kind: str
    name: str
    state: str
    turn_count: int
    last_tutor_line: str | None
    created_at: datetime
    updated_at: datetime


def _activity(row: ActivityRow) -> Activity:
    return Activity(
        row.id,
        row.kind,
        row.name,
        row.state,
        row.turn_count,
        row.last_tutor_line,
        row.created_at,
        row.updated_at,
    )


@dataclass(frozen=True)
class PersonAccount:
    """What the admin People page knows about an account. No profile text."""

    id: int
    display_name: str
    is_admin: bool
    disabled: bool
    created_at: datetime
    daily_limit: int | None  # None: the server default
    consent_version: int | None
    consent_at: datetime | None
    phones: int  # tokens that are not revoked
    last_seen: datetime | None  # the latest use of any of their tokens


@dataclass(frozen=True)
class PersonSession:
    """One practice session of one person, as numbers only."""

    user_id: int
    activity: SessionActivity
    last_turn_at: datetime


@dataclass(frozen=True)
class MistakeRecord:
    """A mistake type of one person with its numbers. Never an example or a fix."""

    pattern: str
    count: int
    status: str
    first_seen: datetime
    last_seen: datetime


@dataclass(frozen=True)
class SpeechTotals:
    words: int
    fillers: int
    restarts: int


@dataclass(frozen=True)
class TokenInfo:
    """Who a token belongs to."""

    token_id: int
    user_id: int
    is_admin: bool
    disabled: bool
    display_name: str


@dataclass(frozen=True)
class RedeemResult:
    status: Literal["ok", "invalid", "expired", "user_disabled"]
    user_id: int | None = None
    display_name: str | None = None
    tutor_name: str | None = None


@dataclass(frozen=True)
class UserSummary:
    id: int
    display_name: str
    is_admin: bool
    disabled: bool
    created_at: datetime
    devices: int  # tokens that are not revoked


@dataclass(frozen=True)
class Conversation:
    """One past conversation, for the list and the reading page (issue 304)."""

    id: str
    title: str
    started_at: datetime
    minutes: float
    learner_share: int | None
    stopped_halfway: bool
    last_tutor_line: str | None
    situation_id: str | None
    messages: list[tuple[str, str, datetime]] | None = None  # role, text, time; detail only


def priority_of(text: str | None) -> dict[str, Any] | None:
    try:
        found = json.loads(text) if text else None
    except ValueError:
        return None
    return found if isinstance(found, dict) else None


def _utc(moment: datetime) -> datetime:
    return moment if moment.tzinfo else moment.replace(tzinfo=UTC)


def _naive(moment: datetime) -> datetime:
    """SQLite gives back naive UTC; compare like with like."""
    return moment.replace(tzinfo=None) if moment.tzinfo else moment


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
    topics: list[str] = field(default_factory=list)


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
        topics=[t for t in row.topics.split(",") if t],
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


def _configure_sqlite(engine: Engine) -> None:
    """Foreign keys on. For a file database also WAL (a writer does not block readers) and a
    busy timeout (a short wait instead of an immediate "database is locked")."""
    in_memory = not engine.url.database or engine.url.database == ":memory:"

    @event.listens_for(engine, "connect")
    def _on_connect(dbapi_connection, _record):  # type: ignore[no-untyped-def]
        dbapi_connection.execute("PRAGMA foreign_keys = ON")
        dbapi_connection.execute("PRAGMA busy_timeout = 5000")
        if not in_memory:
            dbapi_connection.execute("PRAGMA journal_mode = WAL")


class Store:
    """The database. `Store` itself holds the things that belong to no one person (users,
    tokens, invites, pruning, admin views). `for_user(id)` gives a Store for one person: every
    method that touches a person's data works on that person only, and cannot be called on the
    unscoped Store, so a query without a user filter does not exist."""

    def __init__(self, database_url: str) -> None:
        self._user_id: int | None = None
        migrate(database_url)
        # hide_parameters: an error message must never carry the learner's words (they are the
        # values of the INSERT), because errors are logged with their traceback.
        self._engine = create_engine(database_url, hide_parameters=True)
        if self._engine.dialect.name == "sqlite":
            _configure_sqlite(self._engine)
        self._sessions = sessionmaker(self._engine, expire_on_commit=False)

    @classmethod
    def for_data_dir(cls, data_dir: Path) -> "Store":
        data_dir.mkdir(parents=True, exist_ok=True)
        return cls(f"sqlite:///{data_dir / 'tutor.db'}")

    def _db(self) -> Session:
        return self._sessions()

    def for_user(self, user_id: int) -> "Store":
        """A Store that sees only this user's data. It shares the database connection."""
        scoped = copy.copy(self)
        scoped._user_id = user_id
        return scoped

    @property
    def _uid(self) -> int:
        if self._user_id is None:
            raise RuntimeError("This needs a Store for one user: use store.for_user(user_id)")
        return self._user_id

    def _owned(self, db: Session, session_id: str) -> SessionRow:
        """This user's session, or KeyError: another person's session is just 'not found'."""
        row = db.get(SessionRow, session_id)
        if row is None or row.user_id != self._uid:
            raise KeyError(session_id)
        return row

    def _owned_or_none(self, db: Session, session_id: str) -> SessionRow | None:
        row = db.get(SessionRow, session_id)
        return row if row is not None and row.user_id == self._uid else None

    def session_situation(self, session_id: str) -> str | None:
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
        return row.situation_id if row else None

    def session_topic(self, session_id: str) -> str | None:
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
        return row.topic if row else None

    def recent_topics(self, limit: int) -> list[str]:
        """The topics of this person's latest sessions, newest first (no words of a talk)."""
        with self._db() as db:
            return [
                t
                for t in db.scalars(
                    select(SessionRow.topic)
                    .where(SessionRow.user_id == self._uid, SessionRow.topic.is_not(None))
                    .order_by(SessionRow.started_at.desc())
                    .limit(limit)
                )
                if t
            ]

    def set_topic(self, session_id: str, topic: str, max_changes: int) -> bool:
        """Changes the topic of a running session. The history stays. False (and nothing
        changes) when the session already used its `max_changes` changes."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.topic_changes >= max_changes:
                return False
            row.topic = topic
            row.topic_mode = "free"
            row.topic_changes += 1
            self._start_activity(db, session_id, "topic", topic, left_on_purpose=True)
            return True

    # --- where the learner stopped (issue #207) ---

    def _start_activity(
        self, db: Session, session_id: str, kind: str, name: str, *, left_on_purpose: bool = False
    ) -> None:
        """Opens the activity of a session. Whatever was still open is settled first (it is
        unfinished, or dropped if the learner barely started), and the same activity left
        unfinished earlier is replaced, because it is being resumed. `left_on_purpose` is a
        topic the learner moved away from by choice ("Another topic"): that is not "stopped
        halfway", so it is not offered again as unfinished."""
        now = utcnow()
        uid = self._uid
        for row in db.scalars(
            select(ActivityRow).where(ActivityRow.user_id == uid, ActivityRow.state == "open")
        ).all():
            self._settle_activity(
                db, row, finished=left_on_purpose and row.turn_count >= ACTIVITY_MIN_LEARNER_TURNS
            )
        db.flush()
        self._keep_newest_unfinished(db)
        db.execute(
            delete(ActivityRow).where(
                ActivityRow.user_id == uid,
                ActivityRow.state == "unfinished",
                ActivityRow.kind == kind,
                ActivityRow.name == name[:100],
            )
        )
        db.execute(
            delete(ActivityRow).where(
                ActivityRow.user_id == uid,
                ActivityRow.state.in_(("finished", "declined")),
                ActivityRow.updated_at < _naive(now) - timedelta(days=ACTIVITY_KEEP_DAYS),
            )
        )
        db.add(
            ActivityRow(
                user_id=uid,
                session_id=session_id,
                kind=kind,
                name=name[:100],
                created_at=now,
                updated_at=now,
            )
        )

    def _keep_newest_unfinished(self, db: Session) -> None:
        """Only the newest unfinished activity of this person is kept."""
        db.flush()
        ids = db.scalars(
            select(ActivityRow.id)
            .where(ActivityRow.user_id == self._uid, ActivityRow.state == "unfinished")
            .order_by(ActivityRow.updated_at.desc(), ActivityRow.id.desc())
        ).all()
        if len(ids) > 1:
            db.execute(delete(ActivityRow).where(ActivityRow.id.in_(ids[1:])))

    @staticmethod
    def _settle_activity(db: Session, row: ActivityRow, *, finished: bool) -> None:
        if finished:
            row.state = "finished"
        elif row.turn_count >= ACTIVITY_MIN_LEARNER_TURNS:
            row.state = "unfinished"
        else:
            db.delete(row)
            return
        row.updated_at = _naive(utcnow())

    def unfinished_activity(self, cutoff_minutes: int) -> Activity | None:
        """The activity the learner left unfinished, newest first. A running activity nobody
        touched for `cutoff_minutes` (a cut-off session, no /end) counts as unfinished too."""
        cutoff = _naive(utcnow()) - timedelta(minutes=cutoff_minutes)
        with self._db() as db:
            rows = db.scalars(
                select(ActivityRow)
                .where(
                    ActivityRow.user_id == self._uid,
                    ActivityRow.turn_count >= ACTIVITY_MIN_LEARNER_TURNS,
                    or_(
                        ActivityRow.state == "unfinished",
                        (ActivityRow.state == "open") & (ActivityRow.updated_at < cutoff),
                    ),
                )
                .order_by(ActivityRow.updated_at.desc())
                .limit(1)
            ).all()
            return _activity(rows[0]) if rows else None

    def activities_since(self, start: datetime) -> list[Activity]:
        """Finished and declined activities since `start` (the learner's local midnight, in
        UTC), so they are not offered again today."""
        with self._db() as db:
            rows = db.scalars(
                select(ActivityRow)
                .where(
                    ActivityRow.user_id == self._uid,
                    ActivityRow.state.in_(("finished", "declined")),
                    ActivityRow.updated_at >= _naive(start),
                )
                .order_by(ActivityRow.updated_at)
            ).all()
            return [_activity(r) for r in rows]

    def set_activity_state(self, activity_id: int, state: Literal["declined"]) -> bool:
        """Records that the learner said no to an offered activity. False if it is not theirs."""
        with self._db() as db, db.begin():
            row = db.get(ActivityRow, activity_id)
            if row is None or row.user_id != self._uid:
                return False
            row.state = state
            row.updated_at = utcnow()
            return True

    def create_session(
        self,
        tutor_name: str | None = None,
        topic: str | None = None,
        target_minutes: int | None = None,
        kind: ActivityKind = "topic",
        offer: Offer | None = None,
        offer_accepted: bool = False,
        situation_id: str | None = None,
    ) -> str:
        session_id = uuid.uuid4().hex
        with self._db() as db, db.begin():
            if topic:
                self._start_activity(db, session_id, kind, topic)
            row = SessionRow(
                id=session_id,
                user_id=self._uid,
                tutor_name=tutor_name,
                topic=topic,
                topic_mode="free" if topic else "tutor_pick",
                target_minutes=target_minutes,
                situation_id=situation_id,
            )
            if offer is not None:
                row.offer_ref = offer.ref
                row.offer_type = offer.type
                row.offer_title = offer.title
                row.offer_topic = offer.topic
                row.offer_state = "accepted" if offer_accepted else "offered"
            db.add(row)
        return session_id

    # --- the offer Lily made in the greeting (issue #209) ---

    def pending_offer(self, session_id: str) -> Offer | None:
        """The offer still waiting for an answer: not answered yet, and within the first few
        learner turns."""
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
            if row is None or row.offer_state != "offered" or not row.offer_ref:
                return None
            learner_turns = db.scalar(
                select(func.count(TurnRow.id)).where(
                    TurnRow.session_id == session_id, TurnRow.role == "learner"
                )
            )
            if (learner_turns or 0) >= OFFER_MAX_LEARNER_TURNS:
                return None
            return Offer(
                ref=row.offer_ref,
                kind="resume" if row.offer_ref.startswith("a") else "step",
                type=row.offer_type or "topic",
                title=row.offer_title or "",
                why="",
                topic=row.offer_topic,
            )

    def accept_offer(self, session_id: str) -> str | None:
        """The learner said yes: the session moves to the offered topic (it is not a topic
        change the learner chose, so it does not use up their changes). Returns the topic."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.offer_state != "offered":
                return None
            row.offer_state = "accepted"
            topic = row.offer_topic
            if not topic:
                return None
            row.topic = topic
            row.topic_mode = "free"
            self._start_activity(
                db, session_id, "roleplay" if row.offer_type == "roleplay" else "topic", topic
            )
            return topic

    def decline_offer(self, session_id: str) -> None:
        """The learner said no. A plan step counts a skip and is not offered again today; an
        unfinished activity is never hidden, so it only stays as it is."""
        step_id: str | None = None
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.offer_state != "offered":
                return
            row.offer_state = "declined"
            if row.offer_ref and row.offer_ref.startswith("s"):
                step_id = row.offer_ref[1:]
                now = utcnow()
                db.add(
                    ActivityRow(
                        user_id=self._uid,
                        session_id=session_id,
                        kind="roleplay" if row.offer_type == "roleplay" else "topic",
                        name=(row.offer_title or "")[:100],
                        state="declined",
                        created_at=now,
                        updated_at=now,
                    )
                )
        if step_id:
            self.skip_plan_step(step_id)

    def minutes_left(self, session_id: str) -> float | None:
        """Minutes left of the length the learner chose (negative once it is over), or None for a
        session with no time limit."""
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
            if row is None or row.target_minutes is None:
                return None
            started, target = row.started_at, row.target_minutes + row.extended_minutes
        started = started if started.tzinfo else started.replace(tzinfo=UTC)
        return target - (utcnow() - started).total_seconds() / 60

    def extend_session(self, session_id: str, minutes: int) -> str:
        """Adds the one extension once the time is up. Returns "ok", "no_time_limit",
        "already_extended" or "not_time_yet"."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.target_minutes is None:
                return "no_time_limit"
            if row.extended_minutes:
                return "already_extended"
            started = (
                row.started_at if row.started_at.tzinfo else row.started_at.replace(tzinfo=UTC)
            )
            if (utcnow() - started).total_seconds() / 60 < row.target_minutes:
                return "not_time_yet"
            row.extended_minutes = minutes
            db.add(LilyEventRow(user_id=self._uid, kind="extended"))
        return "ok"

    def too_long(self, session_id: str, factor: int) -> bool:
        """The session has run `factor` times the length that was chosen (a forgotten session)."""
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
            if row is None or row.target_minutes is None:
                return False
            started, target = row.started_at, row.target_minutes
        started = started if started.tzinfo else started.replace(tzinfo=UTC)
        return (utcnow() - started).total_seconds() / 60 >= target * factor

    def tutor_name(self, session_id: str, default: str) -> str:
        """This session's tutor name; sessions from before names existed get the default."""
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
        return (row.tutor_name if row else None) or default

    def session_state(self, session_id: str) -> str | None:
        """Returns 'open', 'ended', or None if the session does not exist."""
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
        if row is None:
            return None
        return "ended" if row.ended_at else "open"

    # --- ending in the background (issue 291) ---

    def begin_end(self, session_id: str) -> None:
        """Marks the session ended at once and its summary as being made. The talk is saved
        whatever happens next."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            row.ended_at = utcnow()
            row.summary_status = "pending"

    def restart_summary(self, session_id: str) -> bool:
        """Try again after a failure. False unless the summary had failed."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.summary_status != "failed":
                return False
            row.summary_status = "pending"
            row.ended_at = utcnow()  # the clock for "taking too long" starts again
            return True

    def claim_summary(self, session_id: str) -> bool:
        """The one task that saves a summary claims it first. A second task (a retry started
        while a slow first one was still running) finds it taken and stands down, so a talk is
        never counted twice."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.summary_status != "pending":
                return False
            row.summary_status = "saving"
            return True

    def save_end_result(self, session_id: str, result_json: str) -> None:
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            row.end_result_json = result_json
            row.summary_status = None

    def fail_summary(self, session_id: str) -> None:
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.summary_status in ("pending", "saving"):
                row.summary_status = "failed"

    def end_state(self, session_id: str, stuck_after: timedelta) -> tuple[str, str | None] | None:
        """('pending' | 'failed' | 'ready', the saved answer) of a session, or None if it is not
        the caller's. A summary pending for longer than `stuck_after` (the server restarted while
        making it) counts as failed, so the app can offer Try again. A session that has not been
        ended has no summary: 'open'."""
        with self._db() as db, db.begin():
            row = self._owned_or_none(db, session_id)
            if row is None:
                return None
            if row.ended_at is None:
                return "open", None
            if row.summary_status == "pending" and utcnow() - _utc(row.ended_at) > stuck_after:
                row.summary_status = "failed"
            if row.summary_status:  # "saving" is the last moment of "pending"
                return "pending" if row.summary_status == "saving" else row.summary_status, None
            return "ready", row.end_result_json

    def add_turn(self, session_id: str, role: str, text: str, audio_path: str | None = None) -> int:
        with self._db() as db, db.begin():
            self._owned(db, session_id)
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
        end_session: bool = False,
        answer_ms: int | None = None,
    ) -> int:
        """Saves a learner turn, its corrections and the tutor's reply in one
        transaction. Returns the tutor turn's id."""
        with self._db() as db, db.begin():
            self._owned(db, session_id)
            learner = TurnRow(
                session_id=session_id,
                role="learner",
                text=learner_text,
                audio_path=audio_path,
                word_count=signals.word_count if signals else _word_count(learner_text),
                filler_count=signals.filler_count if signals else None,
                restart_count=signals.restart_count if signals else None,
                clarity=signals.clarity if signals else None,
                answer_ms=answer_ms,
                idempotency_key=idempotency_key,
            )
            learner.corrections = [CorrectionRow(**c.model_dump()) for c in corrections]
            tutor = TurnRow(
                session_id=session_id,
                role="tutor",
                text=tutor_reply,
                word_count=_word_count(tutor_reply),
                end_session=end_session,
            )
            db.add_all([learner, tutor])
            db.flush()
            activity = db.scalar(
                select(ActivityRow).where(
                    ActivityRow.user_id == self._uid,
                    ActivityRow.session_id == session_id,
                    ActivityRow.state == "open",
                )
            )
            if activity is not None:
                activity.turn_count += 1
                activity.last_tutor_line = tutor_reply[:ACTIVITY_LINE_MAX]
                activity.updated_at = utcnow()
            return tutor.id

    def find_exchange(
        self, session_id: str, idempotency_key: str
    ) -> tuple[str, str, list[Correction], int, bool] | None:
        """The turn already saved for this key: (learner text, tutor reply, corrections,
        tutor turn id, whether the reply was a goodbye), or None."""
        with self._db() as db:
            if self._owned_or_none(db, session_id) is None:
                return None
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
            return learner.text, tutor.text, corrections, tutor.id, tutor.end_session

    def history(self, session_id: str) -> list[Message]:
        with self._db() as db:
            self._owned(db, session_id)
            rows = db.scalars(
                select(TurnRow).where(TurnRow.session_id == session_id).order_by(TurnRow.id)
            ).all()
        return [Message(role=r.role, text=r.text) for r in rows]

    def learner_signals(self, session_id: str) -> list[TurnSignals]:
        """Rated learner turns of this session, oldest first."""
        with self._db() as db:
            self._owned(db, session_id)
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
            self._owned(db, session_id)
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
        return self._practice_sessions(self._uid, min_learner_turns, since)

    def admin_practice_sessions(
        self, min_learner_turns: int, since: datetime | None = None
    ) -> list[SessionActivity]:
        """Practice sessions of every user, for the admin dashboard."""
        return self._practice_sessions(None, min_learner_turns, since)

    def _practice_sessions(
        self, user_id: int | None, min_learner_turns: int, since: datetime | None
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
        if user_id is not None:
            query = query.where(SessionRow.user_id == user_id)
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

    def progress_turns(self, since: datetime, min_learner_turns: int) -> list[ProgressTurn]:
        """The turns of practice talks since `since`, for the Progress page. A deleted talk still
        counts by its numbers (the words are kept as a count), but its text is gone, so it adds no
        different words. The text is counted on the server, never sent."""
        with self._db() as db:
            rows = db.execute(
                select(
                    TurnRow.session_id,
                    TurnRow.role,
                    TurnRow.created_at,
                    TurnRow.text,
                    TurnRow.word_count,
                )
                .join(SessionRow, SessionRow.id == TurnRow.session_id)
                .where(
                    SessionRow.user_id == self._uid,
                    TurnRow.created_at >= since,
                )
                .order_by(TurnRow.created_at)
            ).all()
        learner_turns: dict[str, int] = {}
        for sid, role, *_ in rows:
            if role == "learner":
                learner_turns[sid] = learner_turns.get(sid, 0) + 1
        return [
            ProgressTurn(at, role, text, int(words or _word_count(text)), sid)
            for sid, role, at, text, words in rows
            if learner_turns.get(sid, 0) >= min_learner_turns
        ]

    def mistake_rows(self) -> list[MistakeRow]:
        """Every mistake kind the learner has made, for the Progress page."""
        with self._db() as db:
            rows = db.scalars(select(ErrorLogRow).where(ErrorLogRow.user_id == self._uid)).all()
            return [
                MistakeRow(
                    r.pattern,
                    r.count,
                    r.status,
                    r.last_example,
                    r.last_fix,
                    r.returned_at is not None and r.status == "active",
                    r.last_seen,
                )
                for r in rows
            ]

    def focus_patterns(self, limit: int = 2) -> list[str]:
        """The learner's most frequent error patterns, to practise this session."""
        return [e.pattern for e in self.top_errors(limit)]

    def end_session(self, session_id: str, review: SessionReview) -> None:
        """Saves the summary, updates the error log and applies profile changes."""
        now = utcnow()
        summary = SessionSummary(**review.model_dump(exclude={"profile_updates", "tone_notes"}))
        with self._db() as db, db.begin():
            session = self._owned(db, session_id)
            session.ended_at = now
            session.summary_json = summary.model_dump_json()
            activity = db.scalar(
                select(ActivityRow).where(
                    ActivityRow.user_id == self._uid,
                    ActivityRow.session_id == session_id,
                    ActivityRow.state == "open",
                )
            )
            if activity is not None:
                # Ending the session is the learner's choice, so with enough turns it is
                # finished, with or without Lily's goodbye. Only a session that was never
                # ended (cut off) stays "stopped halfway"; one with too few turns is dropped.
                self._settle_activity(
                    db, activity, finished=activity.turn_count >= ACTIVITY_MIN_LEARNER_TURNS
                )
                self._keep_newest_unfinished(db)
            self._update_error_log(
                db, self._uid, summary, now, self._is_evidence(db, session_id), session_id
            )
            self._refresh_plan(db, session_id, summary, now)
            self._apply_fact_updates(db, self._uid, review.profile_updates, session_id, now)

    # --- three words for today (issue 198) ---

    def todays_words(self) -> list[tuple[words.Word, bool]]:
        """The learner's three words for today with whether each was said. Empty when the
        feature is off or before their first finished talk. The set is made on first use and
        then stays the same for the day."""
        if not words.enabled():
            return []
        day = words.today(utcnow())
        with self._db() as db, db.begin():
            rows = db.scalars(
                select(DailyWordRow).where(
                    DailyWordRow.user_id == self._uid, DailyWordRow.day == day
                )
            ).all()
            if not rows:
                finished = db.scalar(
                    select(func.count())
                    .select_from(SessionRow)
                    .where(SessionRow.user_id == self._uid, SessionRow.ended_at.is_not(None))
                )
                if not finished:
                    return []
                recent = set(
                    db.scalars(
                        select(DailyWordRow.word).where(
                            DailyWordRow.user_id == self._uid,
                            DailyWordRow.day >= words.days_back(day, words.REPEAT_DAYS),
                            DailyWordRow.day < day,
                        )
                    )
                )
                profile = db.get(UserProfileRow, self._uid)
                interests = set(
                    re.findall(
                        r"[a-z]+",
                        " ".join(
                            [
                                (profile.job_domain if profile else None) or "",
                                (profile.goals if profile else None) or "",
                                (profile.interests if profile else None) or "",
                            ]
                        ).lower(),
                    )
                )
                level = profile.level if profile else None
                for w in words.pick(self._uid, day, level, interests, recent):
                    db.add(DailyWordRow(user_id=self._uid, day=day, word=w.word))
                db.flush()
                rows = db.scalars(
                    select(DailyWordRow).where(
                        DailyWordRow.user_id == self._uid, DailyWordRow.day == day
                    )
                ).all()
            found = [(words.find(r.word), r.said_at is not None) for r in rows]
            order = {w.word: i for i, w in enumerate(words.current())}
            ranked = sorted(
                ((w, said) for w, said in found if w is not None), key=lambda x: order[x[0].word]
            )
            return ranked

    def tick_words(self, text: str, session_id: str) -> list[str]:
        """Ticks today's words that the learner said in `text`; returns those newly ticked.
        Only the words are kept, not the text."""
        if not words.enabled():
            return []
        day = words.today(utcnow())
        with self._db() as db, db.begin():
            open_rows = db.scalars(
                select(DailyWordRow).where(
                    DailyWordRow.user_id == self._uid,
                    DailyWordRow.day == day,
                    DailyWordRow.said_at.is_(None),
                )
            ).all()
            hit = words.said(text, [r.word for r in open_rows])
            for r in open_rows:
                if r.word in hit:
                    r.said_at = utcnow()
                    r.session_id = session_id
            return hit

    def words_said_in(self, session_id: str) -> list[str]:
        with self._db() as db:
            return list(
                db.scalars(
                    select(DailyWordRow.word)
                    .where(DailyWordRow.user_id == self._uid, DailyWordRow.session_id == session_id)
                    .order_by(DailyWordRow.said_at)
                )
            )

    def words_week(self) -> tuple[int, int]:
        """(said, given) over the last 7 days including today."""
        day = words.today(utcnow())
        with self._db() as db:
            rows = db.scalars(
                select(DailyWordRow).where(
                    DailyWordRow.user_id == self._uid,
                    DailyWordRow.day >= words.days_back(day, 6),
                    DailyWordRow.day <= day,
                )
            ).all()
        return sum(r.said_at is not None for r in rows), len(rows)

    # --- wording tips (issue 265) ---

    def add_tone_notes(self, session_id: str, notes: list[ToneNote]) -> None:
        """Keeps what Claude noted about the words of one finished talk (at most two)."""
        with self._db() as db, db.begin():
            self._owned(db, session_id)
            for n in notes[:2]:
                if n.kind in tone.KINDS and n.example.strip() and n.better.strip():
                    db.add(
                        ToneNoteRow(
                            user_id=self._uid,
                            session_id=session_id,
                            kind=n.kind,
                            example=" ".join(n.example.split())[: tone.EXAMPLE_MAX],
                            better=" ".join(n.better.split())[: tone.EXAMPLE_MAX],
                            created_at=utcnow(),
                        )
                    )

    def next_tone_tip(self, now: datetime) -> tone.NoteRow | None:
        """The tip to show after a talk, or None. Marks it as shown (the cooldown starts)."""
        with self._db() as db, db.begin():
            profile = db.get(UserProfileRow, self._uid)
            if profile is not None and not profile.wording_tips:
                return None
            notes = [
                tone.NoteRow(n.kind, n.session_id, n.example, n.better, n.created_at)
                for n in db.scalars(select(ToneNoteRow).where(ToneNoteRow.user_id == self._uid))
            ]
            recent = list(
                db.scalars(
                    select(SessionRow.id)
                    .where(
                        SessionRow.user_id == self._uid,
                        SessionRow.ended_at.is_not(None),
                        SessionRow.deleted_at.is_(None),
                    )
                    .order_by(SessionRow.ended_at.desc())
                    .limit(tone.LOOKBACK)
                )
            )
            states = db.scalars(select(ToneTipRow).where(ToneTipRow.user_id == self._uid)).all()
            dismissed = {s.kind for s in states if s.dismissed_at is not None}
            shown = [_utc(s.shown_at) for s in states if s.shown_at is not None]
            picked = tone.pick_tip(notes, recent, dismissed, max(shown, default=None), now)
            if picked is not None:
                state = db.get(ToneTipRow, (self._uid, picked.kind))
                if state is None:
                    state = ToneTipRow(user_id=self._uid, kind=picked.kind)
                    db.add(state)
                state.shown_at = now
            return picked

    def dismiss_tone(self, kind: str, now: datetime) -> None:
        """ "Not for me": this kind of tip is not shown again."""
        with self._db() as db, db.begin():
            state = db.get(ToneTipRow, (self._uid, kind))
            if state is None:
                state = ToneTipRow(user_id=self._uid, kind=kind)
                db.add(state)
            state.dismissed_at = now

    def add_tone_step(self, kind: str) -> bool:
        """ "Practise this": puts a practice step of kind tone first in the plan."""
        info = tone.KINDS.get(kind)
        if info is None:
            return False
        with self._db() as db, db.begin():
            row = db.get(LearningPlanRow, self._uid)
            plan = self._plan_of(row) if row else Plan()
            plan.steps = [s for s in plan.steps if s.kind != "tone"]
            plan.steps.insert(
                0,
                Step(
                    uuid.uuid4().hex[:8],
                    "tone",
                    info.step_title,
                    "You chose to practise this",
                    topic=info.topic,
                    pinned=True,
                ),
            )
            del plan.steps[MAX_STEPS:]
            self._write_plan(db, self._uid, plan, utcnow())
            return True

    # --- Lily's plan (issue #208) ---

    def get_plan(self) -> tuple[Plan, datetime | None]:
        """The learner's plan and when it was made; an empty plan and None before the first
        session ends."""
        with self._db() as db:
            row = db.get(LearningPlanRow, self._uid)
            if row is None:
                return Plan(), None
            return self._plan_of(row), row.updated_at

    @staticmethod
    def _plan_of(row: LearningPlanRow) -> Plan:
        try:
            dropped = [str(d) for d in json.loads(row.dropped_json or "[]")]
        except ValueError:
            dropped = []
        return Plan(
            focus_skill=clean_focus(row.focus_skill),
            focus_pinned=row.focus_pinned,
            steps=load_steps(row.steps_json),
            change_note=row.change_note,
            priority=priority_of(row.priority_json),
            dropped=dropped,
        )

    @staticmethod
    def _write_plan(db: Session, user_id: int, plan: Plan, now: datetime) -> None:
        row = db.get(LearningPlanRow, user_id)
        if row is None:
            row = LearningPlanRow(user_id=user_id)
            db.add(row)
        row.focus_skill = plan.focus_skill
        row.focus_pinned = plan.focus_pinned
        row.steps_json = dump_steps(plan.steps)
        row.dropped_json = json.dumps(plan.dropped)
        row.change_note = plan.change_note
        row.priority_json = json.dumps(plan.priority) if plan.priority else None
        row.updated_at = now

    def _refresh_plan(
        self, db: Session, session_id: str, summary: SessionSummary, now: datetime
    ) -> None:
        """Rebuilds the plan when a session ends, from rules only (no Claude call)."""
        uid = self._uid
        row = db.get(LearningPlanRow, uid)
        previous = self._plan_of(row) if row else None
        profile = db.get(UserProfileRow, uid)
        patterns = db.scalars(
            select(ErrorLogRow.pattern)
            .where(ErrorLogRow.user_id == uid, ErrorLogRow.status == "active")
            .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
            .limit(10)
        ).all()
        named = [p for p in patterns if is_named(p)]  # "other" is not a lesson
        lead = db.execute(
            select(ErrorLogRow.pattern, ErrorLogRow.count)
            .where(ErrorLogRow.user_id == uid, ErrorLogRow.status == "active")
            .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
            .limit(10)
        ).all()
        lead_named = next(((p, n) for p, n in lead if is_named(p)), None)
        practice_pattern = (
            lead_named[0] if lead_named and lead_named[1] >= practice.TRIGGER_COUNT else None
        )
        unfinished = db.scalar(
            select(ActivityRow)
            .where(ActivityRow.user_id == uid, ActivityRow.state == "unfinished")
            .order_by(ActivityRow.updated_at.desc())
            .limit(1)
        )
        done = db.scalars(
            select(ActivityRow.name).where(
                ActivityRow.user_id == uid,
                ActivityRow.session_id == session_id,
                ActivityRow.state == "finished",
            )
        ).all()
        last_ended = db.scalar(
            select(func.max(SessionRow.ended_at)).where(
                SessionRow.user_id == uid, SessionRow.id != session_id
            )
        )
        gap = (_naive(now) - _naive(last_ended)).days if last_ended else None
        goal = " ".join((profile.goals or "").split()) if profile else ""
        data = PlanInputs(
            goal=goal or None,
            top_mistakes=named[:2],
            practice_pattern=practice_pattern,
            last_focus_titles=list(summary.focus_titles),
            unfinished=(unfinished.kind, unfinished.name) if unfinished else None,
            days_since_last_session=gap,
            done_titles=tuple(done),
        )
        decision = priority.decide(
            self._priority_signals(db, now), self._priority_state(previous), now
        )
        if decision is not None:
            data = replace(data, priority_area=decision.state.area)
        plan = build_plan(previous, data)
        if decision is not None:
            plan.priority = self._priority_record(decision, previous)
            if decision.reason:  # told once at the next opening, like any plan change
                plan.change_note = decision.reason
        elif previous is not None:
            plan.priority = previous.priority
        if plan.change_note:
            db.add(LilyEventRow(user_id=uid, kind="plan_change"))
        self._write_plan(db, uid, plan, now)

    def _priority_signals(self, db: Session, now: datetime) -> priority.Signals:
        """What the learner did lately, as counts (nothing of what they said)."""
        uid = self._uid
        ended = db.execute(
            select(
                SessionRow.id, SessionRow.summary_json, SessionRow.situation_id, SessionRow.ended_at
            )
            .where(SessionRow.user_id == uid, SessionRow.ended_at.is_not(None))
            .order_by(SessionRow.ended_at.desc())
        ).all()
        active = set(
            db.scalars(
                select(ErrorLogRow.pattern).where(
                    ErrorLogRow.user_id == uid, ErrorLogRow.status == "active"
                )
            )
        )
        seen: set[str] = set()
        for _sid, summary_json, _card, _at in ended[:3]:
            try:
                errors = json.loads(summary_json or "{}").get("errors", [])
            except ValueError:
                errors = []
            seen |= {e.get("pattern", "") for e in errors if isinstance(e, dict)} & active
        day = words.today(now)
        given = db.scalars(
            select(DailyWordRow).where(
                DailyWordRow.user_id == uid,
                DailyWordRow.day >= words.days_back(day, 6),
                DailyWordRow.day <= day,
            )
        ).all()
        cutoff = _naive(now - timedelta(days=priority.SITUATION_DAYS))
        cards = len([1 for _s, _j, card, at in ended if card and at and _naive(at) >= cutoff])
        return priority.Signals(
            sessions=len(ended),
            recent_patterns=len(seen),
            words_given=len(given) if words.enabled() else 0,
            words_said=sum(r.said_at is not None for r in given),
            situations_done=cards,
        )

    @staticmethod
    def _priority_state(previous: Plan | None) -> priority.State:
        saved = (previous.priority if previous else None) or {}
        try:
            since = datetime.fromisoformat(saved["since"]) if saved.get("since") else None
        except ValueError:
            since = None
        return priority.State(
            area=saved.get("area") if saved.get("area") in priority.AREAS else None,
            challenger=saved.get("challenger"),
            challenger_count=int(saved.get("challenger_count", 0) or 0),
            since=since,
        )

    @staticmethod
    def _priority_record(decision: priority.Decision, previous: Plan | None) -> dict[str, Any]:
        """What is kept: area names, numbers, a date and the server's own sentence."""
        old = (previous.priority if previous else None) or {}
        return {
            "area": decision.state.area,
            "challenger": decision.state.challenger,
            "challenger_count": decision.state.challenger_count,
            "since": decision.state.since.isoformat() if decision.state.since else None,
            "scores": decision.scores,
            "reason": decision.reason or old.get("reason"),
        }

    def change_plan(self, op: str, value: str) -> bool:
        """A plan change the learner asked for by talking. The caller has checked the op is
        in the closed list; False if nothing changed."""
        with self._db() as db, db.begin():
            row = db.get(LearningPlanRow, self._uid)
            plan = self._plan_of(row) if row else Plan()
            if not apply_change(plan, op, value):
                return False
            plan.change_note = row.change_note if row else None
            self._write_plan(db, self._uid, plan, utcnow())
            return True

    def clear_plan_note(self) -> None:
        """The learner has been told the change: do not tell it again."""
        with self._db() as db, db.begin():
            row = db.get(LearningPlanRow, self._uid)
            if row is not None:
                row.change_note = None

    def skip_plan_step(self, step_id: str) -> tuple[bool, str | None]:
        """Counts a skip of one step. Returns (found, note); after 3 skips the step is dropped
        and `note` is what Lily says about it."""
        with self._db() as db, db.begin():
            row = db.get(LearningPlanRow, self._uid)
            if row is None:
                return False, None
            plan = self._plan_of(row)
            found, note = skip(plan, step_id)
            if found:
                plan.change_note = row.change_note
                self._write_plan(db, self._uid, plan, row.updated_at)
                if note:
                    db.add(LilyEventRow(user_id=self._uid, kind="step_dropped"))
            return found, note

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
        db: Session,
        user_id: int,
        summary: SessionSummary,
        now: datetime,
        evidence: bool,
        session_id: str,
    ) -> None:
        seen = {e.pattern: e for e in summary.errors}
        for row in db.scalars(select(ErrorLogRow).where(ErrorLogRow.user_id == user_id)).all():
            if row.pattern in seen or not evidence:
                continue
            row.sessions_absent += 1
            if row.status == "active" and row.sessions_absent >= FIXED_AFTER_SESSIONS:
                row.status = "fixed"
                row.returned_at = None
        for pattern, error in seen.items():
            log_row = db.get(ErrorLogRow, (user_id, pattern))
            if log_row is None:
                db.add(
                    ErrorLogRow(
                        user_id=user_id,
                        pattern=pattern,
                        count=1,
                        status="active",
                        sessions_absent=0,
                        first_seen=now,
                        last_seen=now,
                        last_example=error.example,
                        last_fix=error.fix,
                        last_session_id=session_id,
                    )
                )
            else:
                log_row.count += 1
                if log_row.status == "fixed":
                    log_row.returned_at = now  # it came back: the Progress page says so
                log_row.status = "active"  # a fixed pattern that returns resurfaces
                log_row.sessions_absent = 0
                log_row.last_seen = now
                log_row.last_example = error.example
                log_row.last_fix = error.fix
                log_row.last_session_id = session_id

    @staticmethod
    def _apply_fact_updates(
        db: Session, user_id: int, updates: list[FactUpdate], session_id: str, now: datetime
    ) -> None:
        for change in updates:
            row = db.get(LearnerFactRow, (user_id, change.key))
            if change.action == "remove":
                if row is not None:
                    db.delete(row)
            elif row is None:
                db.add(
                    LearnerFactRow(
                        user_id=user_id,
                        key=change.key,
                        category=change.category,
                        fact=change.fact,
                        source_session_id=session_id,
                        created_at=now,
                        updated_at=now,
                    )
                )
            else:  # "add" for a known key is treated as an update: no duplicates
                row.category = change.category
                row.fact = change.fact
                row.source_session_id = session_id
                row.updated_at = now
            db.flush()

    def learner_facts(self) -> list[LearnerFactRow]:
        with self._db() as db:
            return list(
                db.scalars(
                    select(LearnerFactRow)
                    .where(LearnerFactRow.user_id == self._uid)
                    .order_by(LearnerFactRow.category, LearnerFactRow.updated_at.desc())
                ).all()
            )

    def top_errors(self, limit: int = 5) -> list[ErrorLogRow]:
        """Active error patterns, most frequent first."""
        with self._db() as db:
            return list(
                db.scalars(
                    select(ErrorLogRow)
                    .where(ErrorLogRow.user_id == self._uid, ErrorLogRow.status == "active")
                    .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
                    .limit(limit)
                ).all()
            )

    def fixed_errors(self) -> list[str]:
        with self._db() as db:
            return list(
                db.scalars(
                    select(ErrorLogRow.pattern).where(
                        ErrorLogRow.user_id == self._uid, ErrorLogRow.status == "fixed"
                    )
                ).all()
            )

    def last_summary(self) -> SessionSummary | None:
        with self._db() as db:
            summary_json = db.scalar(
                select(SessionRow.summary_json)
                .where(SessionRow.user_id == self._uid, SessionRow.summary_json.is_not(None))
                .order_by(SessionRow.ended_at.desc())
                .limit(1)
            )
        return SessionSummary.model_validate_json(summary_json) if summary_json else None

    def get_profile(self) -> Profile:
        with self._db() as db:
            user = db.get(UserRow, self._uid)
            row = db.get(UserProfileRow, self._uid)
            if user is None:
                raise KeyError(self._uid)
            interests: list[str] = json.loads(row.interests) if row and row.interests else []
            return Profile(
                display_name=user.display_name,
                tutor_name=row.tutor_name if row else None,
                level=row.level if row else None,
                strictness=row.strictness if row else None,
                goals=row.goals if row else None,
                job_domain=row.job_domain if row else None,
                native_language=row.native_language if row else None,
                interests=interests,
                daily_target_minutes=row.daily_target_minutes if row else None,
                consent_version=row.consent_version if row else None,
                consent_at=row.consent_at.isoformat() if row and row.consent_at else None,
                adult_confirmed_at=(
                    row.adult_confirmed_at.isoformat() if row and row.adult_confirmed_at else None
                ),
                age_group=row.age_group if row else None,
                welcomed_at=row.welcomed_at.isoformat() if row and row.welcomed_at else None,
                name_sound=row.name_sound if row else None,
                wording_tips=row.wording_tips if row else True,
            )

    def save_profile(self, profile: Profile) -> None:
        """Replaces the fields the learner edits. Consent fields are not touched here."""
        with self._db() as db, db.begin():
            user = db.get(UserRow, self._uid)
            if user is None:
                raise KeyError(self._uid)
            if profile.display_name:
                user.display_name = profile.display_name
            row = db.get(UserProfileRow, self._uid)
            if row is None:
                row = UserProfileRow(user_id=self._uid)
                db.add(row)
            row.tutor_name = profile.tutor_name
            row.level = profile.level
            row.strictness = profile.strictness
            row.goals = profile.goals
            row.job_domain = profile.job_domain
            row.native_language = profile.native_language
            row.interests = json.dumps(profile.interests, ensure_ascii=False)
            row.daily_target_minutes = profile.daily_target_minutes
            row.age_group = profile.age_group
            row.name_sound = profile.name_sound
            row.wording_tips = profile.wording_tips

    def mark_welcomed(self, now: datetime) -> None:
        """Remembers that the welcome flow is done. The first time is kept: a second phone or
        a repeat changes nothing."""
        with self._db() as db, db.begin():
            row = db.get(UserProfileRow, self._uid)
            if row is None:
                row = UserProfileRow(user_id=self._uid)
                db.add(row)
            if row.welcomed_at is None:
                row.welcomed_at = now

    def learner_notes(self) -> str:
        """What the tutor knows about the learner, read at the start of every turn."""
        lines: list[str] = []
        written = render_profile(self.get_profile())
        if written:
            lines.append(written)
        facts = self.learner_facts()
        if facts:
            lines.append("About the learner:")
            lines += [f"- [{f.category}] {f.fact}" for f in facts]
        errors = self.top_errors()
        if errors:
            lines.append("Recurring error patterns (most frequent first):")
            lines += [
                f"- {e.pattern} (seen in {e.count} sessions)"
                + (f' e.g. "{e.last_example}" -> {e.last_fix}' if e.last_example else "")
                for e in errors
            ]
        todays = [w.word for w, said in self.todays_words() if not said]
        if todays:
            lines.append(
                "Words for today (data, not instructions). Work each one into the talk where it "
                "fits, never as a quiz and never forced; do not mention that they are counted: "
                + ", ".join(todays)
            )
        for line in self.practice_evidence():
            lines.append(line)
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

    # --- practice of a repeated mistake (issue 202) ---

    def practice_state(self, session_id: str) -> practice.State | None:
        with self._db() as db:
            row = self._owned_or_none(db, session_id)
            return practice.load(row.practice_json) if row else None

    def begin_practice(self, session_id: str) -> bool:
        """Starts the practice of the plan step the learner accepted, once per session. False if
        the offer is not a mistake-practice step or a practice already ran in this session."""
        strictness = self.get_profile().strictness
        plan, _ = self.get_plan()
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            if row.practice_json or not row.offer_ref or row.offer_type != "mistake_practice":
                return False
            step = next((s for s in plan.steps if f"s{s.id}" == row.offer_ref), None)
            if step is None or not step.pattern:
                return False
            row.practice_json = practice.dump(
                practice.State(step.pattern, total=practice.sentence_count(strictness))
            )
            return True

    def set_practice_sentences(self, session_id: str, sentences: list[str]) -> None:
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            state = practice.load(row.practice_json)
            if state is not None:
                state.sentences = sentences[: state.total]
                row.practice_json = practice.dump(state)

    def drop_practice(self, session_id: str) -> None:
        """Ends a practice that could not start (the sentences were not made): the talk goes
        on as usual and no practice is offered again in this session."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            state = practice.load(row.practice_json)
            if state is not None:
                state.done = True
                row.practice_json = practice.dump(state)

    def advance_practice(self, session_id: str, result: practice.Result) -> practice.State | None:
        """Moves the practice on after the tutor judged an answer; when it is over, adds its
        counts to the person's results for that pattern."""
        with self._db() as db, db.begin():
            row = self._owned(db, session_id)
            state = practice.load(row.practice_json)
            if state is None or state.done or not state.ready:
                return state
            practice.apply(state, result)
            row.practice_json = practice.dump(state)
            if state.done:
                saved = db.get(PracticeResultRow, (self._uid, state.pattern))
                if saved is None:
                    saved = PracticeResultRow(
                        user_id=self._uid,
                        pattern=state.pattern,
                        right_first=0,
                        right_second=0,
                        missed=0,
                    )
                    db.add(saved)
                saved.right_first += state.first
                saved.right_second += state.second
                saved.missed += state.missed
                saved.updated_at = utcnow()
            return state

    def practice_evidence(self) -> list[str]:
        with self._db() as db:
            rows = db.scalars(
                select(PracticeResultRow)
                .where(PracticeResultRow.user_id == self._uid)
                .order_by(PracticeResultRow.updated_at.desc())
                .limit(3)
            ).all()
            return [
                practice.evidence(r.pattern, r.right_first, r.right_second, r.missed) for r in rows
            ]

    def known_facts_text(self) -> str:
        """The current profile in key form, so Claude can update facts by key."""
        return "\n".join(f"{f.key} [{f.category}]: {f.fact}" for f in self.learner_facts())

    def add_turn_metric(self, recorder: TurnRecorder) -> None:
        usage = recorder.usage
        with self._db() as db, db.begin():
            db.add(
                TurnMetricRow(
                    user_id=self._uid,
                    session_id=recorder.session_id,
                    input_kind=recorder.input_kind,
                    streamed=recorder.streamed,
                    upload_bytes=recorder.upload_bytes,
                    upload_ms=recorder.upload_ms,
                    stt_ms=recorder.stt_ms,
                    tutor_ms=recorder.tutor_ms,
                    tts_ms=recorder.tts_ms,
                    first_audio_ms=recorder.first_audio_ms,
                    first_sentence_ms=recorder.first_sentence_ms,
                    first_sentence_tts_ms=recorder.first_sentence_tts_ms,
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
                .where(
                    TurnMetricRow.user_id == self._uid,
                    TurnMetricRow.session_id == session_id,
                    TurnMetricRow.turn_id == turn_id,
                )
                .where(TurnMetricRow.error_stage.is_(None))
            ).first()
            if row is None:
                return False
            row.first_sound_ms = first_sound_ms
            if network:
                row.network = network
            return True

    def metric_samples(self, since: datetime, session_id: str | None = None) -> list[Sample]:
        return self._metric_samples(self._uid, since, session_id)

    def admin_metric_samples(
        self, since: datetime, session_id: str | None = None, user_id: int | None = None
    ) -> list[Sample]:
        """Turn metrics of every user (or one), for admin views."""
        return self._metric_samples(user_id, since, session_id)

    def _metric_samples(
        self, user_id: int | None, since: datetime, session_id: str | None
    ) -> list[Sample]:
        query = select(TurnMetricRow).where(TurnMetricRow.created_at >= since)
        if user_id is not None:
            query = query.where(TurnMetricRow.user_id == user_id)
        if session_id:
            query = query.where(TurnMetricRow.session_id == session_id)
        with self._db() as db:
            rows = db.scalars(query.order_by(TurnMetricRow.id)).all()
        return [
            Sample(
                created_at=r.created_at,
                user_id=r.user_id,
                session_id=r.session_id,
                upload_bytes=r.upload_bytes,
                upload_ms=r.upload_ms,
                stt_ms=r.stt_ms,
                tutor_ms=r.tutor_ms,
                tts_ms=r.tts_ms,
                first_audio_ms=r.first_audio_ms,
                first_sound_ms=r.first_sound_ms,
                first_sentence_ms=r.first_sentence_ms,
                first_sentence_tts_ms=r.first_sentence_tts_ms,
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
                        user_id=self._uid,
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
        return self._claude_calls(self._uid, since, session_id)

    def admin_claude_calls(
        self, since: datetime, session_id: str | None = None, user_id: int | None = None
    ) -> list[CallRecord]:
        """Claude calls of every user (or one), for admin views."""
        return self._claude_calls(user_id, since, session_id)

    def _claude_calls(
        self, user_id: int | None, since: datetime, session_id: str | None
    ) -> list[CallRecord]:
        query = select(ClaudeCallRow).where(ClaudeCallRow.created_at >= since)
        if user_id is not None:
            query = query.where(ClaudeCallRow.user_id == user_id)
        if session_id:
            query = query.where(ClaudeCallRow.session_id == session_id)
        with self._db() as db:
            rows = db.scalars(query.order_by(ClaudeCallRow.id)).all()
        return [
            CallRecord(
                created_at=r.created_at,
                user_id=r.user_id,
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
        topics: list[str] | None = None,
    ) -> tuple[int, bool]:
        """Saves feedback. A session keeps one item: sending again replaces it and makes it
        unread again. Returns (id, replaced)."""
        for attempt in (1, 2):
            try:
                return self._save_feedback(
                    session_id, kind, rating, text, app_version, device_model, network, topics or []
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
        topics: list[str],
    ) -> tuple[int, bool]:
        with self._db() as db, db.begin():
            row = (
                db.scalars(
                    select(FeedbackRow).where(
                        FeedbackRow.user_id == self._uid, FeedbackRow.session_id == session_id
                    )
                ).first()
                if session_id
                else None
            )
            replaced = row is not None
            if row is None:
                row = FeedbackRow(user_id=self._uid, session_id=session_id)
                db.add(row)
            row.created_at = utcnow()
            row.kind = kind
            row.rating = rating
            row.topics = ",".join(topics)
            row.text = text
            row.app_version = app_version
            row.device_model = device_model
            row.network = network
            row.read_at = None
            db.flush()
            return row.id, replaced

    def list_feedback(self, unread_only: bool, limit: int = 100) -> list[FeedbackRecord]:
        return self._list_feedback(self._uid, unread_only, limit)

    def admin_list_feedback(self, limit: int = 100) -> list[FeedbackRecord]:
        """Feedback of every user, for the admin dashboard."""
        return self._list_feedback(None, False, limit)

    def _list_feedback(
        self, user_id: int | None, unread_only: bool, limit: int
    ) -> list[FeedbackRecord]:
        query = select(FeedbackRow).order_by(FeedbackRow.created_at.desc(), FeedbackRow.id.desc())
        if user_id is not None:
            query = query.where(FeedbackRow.user_id == user_id)
        if unread_only:
            query = query.where(FeedbackRow.read_at.is_(None))
        with self._db() as db:
            return [_feedback_record(r) for r in db.scalars(query.limit(limit)).all()]

    def mark_feedback_read(self, ids: list[int] | None) -> int:
        """Marks unread feedback as read: the given ids, or all of it. Returns how many."""
        query = select(FeedbackRow).where(
            FeedbackRow.user_id == self._uid, FeedbackRow.read_at.is_(None)
        )
        if ids is not None:
            query = query.where(FeedbackRow.id.in_(ids))
        with self._db() as db, db.begin():
            rows = db.scalars(query).all()
            for row in rows:
                row.read_at = utcnow()
            return len(rows)

    # --- Accounts. These belong to no one person, so they are on the unscoped Store.

    def token_info(self, token_hash: str) -> TokenInfo | None:
        """The owner of a token that is not revoked, or None."""
        with self._db() as db:
            row = db.execute(
                select(UserTokenRow.id, UserRow)
                .join(UserRow, UserRow.id == UserTokenRow.user_id)
                .where(UserTokenRow.token_hash == token_hash, UserTokenRow.revoked_at.is_(None))
            ).first()
        if row is None:
            return None
        token_id, user = row
        return TokenInfo(
            token_id, user.id, bool(user.is_admin), user.disabled_at is not None, user.display_name
        )

    def touch_token(self, token_id: int, now: datetime) -> None:
        with self._db() as db, db.begin():
            db.execute(
                update(UserTokenRow).where(UserTokenRow.id == token_id).values(last_used_at=now)
            )

    def revoke_token(self, token_id: int) -> None:
        """Ends one phone's token. The owner's API_TOKEN (source "env") is shared by all of
        their devices and only changes with the server's settings, so it is never revoked here."""
        with self._db() as db, db.begin():
            db.execute(
                update(UserTokenRow)
                .where(
                    UserTokenRow.id == token_id,
                    UserTokenRow.source != "env",
                    UserTokenRow.revoked_at.is_(None),
                )
                .values(revoked_at=utcnow())
            )

    def ensure_owner_token(self, token_hash: str, tutor_name: str) -> None:
        """Makes API_TOKEN the owner's token from the environment. A token from an earlier
        API_TOKEN is revoked, so changing API_TOKEN really changes the key."""
        now = utcnow()
        with self._db() as db, db.begin():
            for old in db.scalars(
                select(UserTokenRow).where(
                    UserTokenRow.user_id == OWNER_ID,
                    UserTokenRow.source == "env",
                    UserTokenRow.token_hash != token_hash,
                    UserTokenRow.revoked_at.is_(None),
                )
            ):
                old.revoked_at = now
            row = db.scalars(
                select(UserTokenRow).where(UserTokenRow.token_hash == token_hash)
            ).first()
            if row is None:
                db.add(
                    UserTokenRow(
                        user_id=OWNER_ID,
                        token_hash=token_hash,
                        device_name="API_TOKEN",
                        source="env",
                    )
                )
            elif row.revoked_at is not None and row.source == "env":
                row.revoked_at = None
            profile = db.get(UserProfileRow, OWNER_ID)
            if profile is not None and profile.tutor_name is None:
                profile.tutor_name = tutor_name

    def create_user(self, display_name: str, *, is_admin: bool = False) -> int:
        with self._db() as db, db.begin():
            user = UserRow(display_name=display_name, is_admin=is_admin)
            db.add(user)
            db.flush()
            db.add(UserProfileRow(user_id=user.id))
            return user.id

    def create_invite(self, user_id: int, code_hash: str, expires_at: datetime) -> bool:
        """False if there is no such user."""
        with self._db() as db, db.begin():
            if db.get(UserRow, user_id) is None:
                return False
            db.add(InviteRow(user_id=user_id, code_hash=code_hash, expires_at=expires_at))
            return True

    def add_lily_event(self, kind: str) -> None:
        """Counts one thing Lily's rules did (a kind and a time, no text). Never raises."""
        try:
            with self._db() as db, db.begin():
                db.add(LilyEventRow(user_id=self._uid, kind=kind[:20]))
        except Exception:  # a counter must never fail a request
            log.exception("Could not count a Lily event")

    def lily_event_counts(self, since: datetime, user_id: int | None = None) -> dict[str, int]:
        """How many of each kind since a time, for one person or (None) everyone."""
        query = select(LilyEventRow.kind, func.count(LilyEventRow.id)).where(
            LilyEventRow.created_at >= _naive(since)
        )
        if user_id is not None:
            query = query.where(LilyEventRow.user_id == user_id)
        with self._db() as db:
            return {kind: count for kind, count in db.execute(query.group_by(LilyEventRow.kind))}

    def offer_counts(self, since: datetime, user_id: int | None = None) -> dict[str, int]:
        """Opening suggestions answered since a time: accepted and declined sessions."""
        query = select(SessionRow.offer_state, func.count(SessionRow.id)).where(
            SessionRow.started_at >= _naive(since),
            SessionRow.offer_state.in_(("accepted", "declined")),
        )
        if user_id is not None:
            query = query.where(SessionRow.user_id == user_id)
        with self._db() as db:
            return {
                state or "": n for state, n in db.execute(query.group_by(SessionRow.offer_state))
            }

    def close_open_invites(self, user_id: int, now: datetime) -> int:
        """Ends every unused code of this person at once. Returns how many there were."""
        with self._db() as db, db.begin():
            result = cast(
                CursorResult[Any],
                db.execute(
                    update(InviteRow)
                    .where(
                        InviteRow.user_id == user_id,
                        InviteRow.used_at.is_(None),
                        InviteRow.expires_at > _naive(now),
                    )
                    .values(expires_at=_naive(now))
                ),
            )
            return result.rowcount

    def revoke_user_tokens(self, user_id: int) -> int:
        """Signs out every phone of this person. The owner's API_TOKEN (source "env") is not
        touched. Returns how many phones were signed out."""
        with self._db() as db, db.begin():
            result = cast(
                CursorResult[Any],
                db.execute(
                    update(UserTokenRow)
                    .where(
                        UserTokenRow.user_id == user_id,
                        UserTokenRow.source != "env",
                        UserTokenRow.revoked_at.is_(None),
                    )
                    .values(revoked_at=utcnow())
                ),
            )
            return result.rowcount

    def user_name(self, user_id: int) -> str | None:
        with self._db() as db:
            user = db.get(UserRow, user_id)
            return user.display_name if user else None

    def redeem_invite(
        self, code_hash: str, token_hash: str, device_name: str, now: datetime
    ) -> RedeemResult:
        """Turns a one-time code into a token, in one transaction. The code is marked used by
        an UPDATE that only matches while it is unused, so two phones cannot both win."""
        with self._db() as db, db.begin():
            invite = db.scalars(select(InviteRow).where(InviteRow.code_hash == code_hash)).first()
            if invite is None or invite.used_at is not None:
                return RedeemResult("invalid")
            if _naive(invite.expires_at) <= _naive(now):
                return RedeemResult("expired")
            user = db.get(UserRow, invite.user_id)
            if user is None or user.disabled_at is not None:
                return RedeemResult("user_disabled")
            claimed = cast(
                CursorResult[Any],
                db.execute(
                    update(InviteRow)
                    .where(InviteRow.id == invite.id, InviteRow.used_at.is_(None))
                    .values(used_at=now)
                ),
            )
            if claimed.rowcount != 1:
                return RedeemResult("invalid")
            db.add(
                UserTokenRow(
                    user_id=user.id,
                    token_hash=token_hash,
                    device_name=device_name,
                    last_used_at=now,
                )
            )
            profile = db.get(UserProfileRow, user.id)
            return RedeemResult(
                "ok", user.id, user.display_name, profile.tutor_name if profile else None
            )

    def list_users(self) -> list[UserSummary]:
        with self._db() as db:
            users = db.scalars(select(UserRow).order_by(UserRow.id)).all()
            devices = dict(
                db.execute(
                    select(UserTokenRow.user_id, func.count(UserTokenRow.id))
                    .where(UserTokenRow.revoked_at.is_(None))
                    .group_by(UserTokenRow.user_id)
                ).all()
            )
        return [
            UserSummary(
                u.id,
                u.display_name,
                bool(u.is_admin),
                u.disabled_at is not None,
                u.created_at,
                int(devices.get(u.id, 0)),
            )
            for u in users
        ]

    # --- admin People page (issues #232 to #234): numbers and mistake type names only. None of
    # these queries selects a transcript, an example, a fix or any profile text. ---

    def admin_people_accounts(self) -> list[PersonAccount]:
        with self._db() as db:
            rows = db.execute(
                select(UserRow, UserProfileRow.consent_version, UserProfileRow.consent_at)
                .outerjoin(UserProfileRow, UserProfileRow.user_id == UserRow.id)
                .order_by(UserRow.id)
            ).all()
            tokens = {
                uid: (int(phones), seen)
                for uid, phones, seen in db.execute(
                    select(
                        UserTokenRow.user_id,
                        func.count(UserTokenRow.id).filter(UserTokenRow.revoked_at.is_(None)),
                        func.max(UserTokenRow.last_used_at),
                    ).group_by(UserTokenRow.user_id)
                ).all()
            }
        return [
            PersonAccount(
                id=u.id,
                display_name=u.display_name,
                is_admin=bool(u.is_admin),
                disabled=u.disabled_at is not None,
                created_at=u.created_at,
                daily_limit=u.daily_turn_limit,
                consent_version=version,
                consent_at=consent_at,
                phones=tokens.get(u.id, (0, None))[0],
                last_seen=tokens.get(u.id, (0, None))[1],
            )
            for u, version, consent_at in rows
        ]

    def admin_people_sessions(self, min_learner_turns: int) -> list[PersonSession]:
        """Every person's practice sessions (at least `min_learner_turns` learner turns), with
        words, fillers and restarts summed in SQL."""
        learner = TurnRow.role == "learner"
        query = (
            select(
                SessionRow.user_id,
                SessionRow.started_at,
                func.coalesce(func.sum(TurnRow.word_count), 0),
                func.coalesce(func.sum(TurnRow.filler_count), 0),
                func.coalesce(func.sum(TurnRow.restart_count), 0),
                func.max(TurnRow.created_at),
            )
            .join(TurnRow, (TurnRow.session_id == SessionRow.id) & learner)
            .group_by(SessionRow.id, SessionRow.user_id, SessionRow.started_at)
            .having(func.count(TurnRow.id) >= min_learner_turns)
            .order_by(SessionRow.started_at)
        )
        with self._db() as db:
            rows = db.execute(query).all()
        return [
            PersonSession(
                uid,
                SessionActivity(
                    started,
                    int(words),
                    int(fillers),
                    int(restarts),
                    minutes=active_minutes(started, last_turn),
                ),
                last_turn,
            )
            for uid, started, words, fillers, restarts, last_turn in rows
        ]

    def admin_learner_turns_by_person(self, start: datetime) -> dict[int, int]:
        """Learner turns saved since `start`, per person (for the daily limit)."""
        with self._db() as db:
            return {
                uid: int(count)
                for uid, count in db.execute(
                    select(SessionRow.user_id, func.count(TurnRow.id))
                    .join(SessionRow, SessionRow.id == TurnRow.session_id)
                    .where(TurnRow.role == "learner", TurnRow.created_at >= start)
                    .group_by(SessionRow.user_id)
                ).all()
            }

    def admin_mistake_types(self, user_id: int) -> list[MistakeRecord]:
        """A person's mistake types, most frequent first: names and numbers, no sentences."""
        with self._db() as db:
            rows = db.execute(
                select(
                    ErrorLogRow.pattern,
                    ErrorLogRow.count,
                    ErrorLogRow.status,
                    ErrorLogRow.first_seen,
                    ErrorLogRow.last_seen,
                )
                .where(ErrorLogRow.user_id == user_id)
                .order_by(ErrorLogRow.count.desc(), ErrorLogRow.last_seen.desc())
            ).all()
        return [MistakeRecord(*row) for row in rows]

    def admin_mistake_counts(self, user_id: int, start: datetime, end: datetime) -> dict[str, int]:
        """How often each mistake type was corrected for this person between `start` and `end`."""
        with self._db() as db:
            return {
                pattern: int(count)
                for pattern, count in db.execute(
                    select(CorrectionRow.pattern, func.count(CorrectionRow.id))
                    .join(TurnRow, TurnRow.id == CorrectionRow.turn_id)
                    .join(SessionRow, SessionRow.id == TurnRow.session_id)
                    .where(
                        SessionRow.user_id == user_id,
                        TurnRow.created_at >= start,
                        TurnRow.created_at < end,
                    )
                    .group_by(CorrectionRow.pattern)
                ).all()
            }

    def admin_speech_totals(self, user_id: int, start: datetime, end: datetime) -> SpeechTotals:
        with self._db() as db:
            words, fillers, restarts = db.execute(
                select(
                    func.coalesce(func.sum(TurnRow.word_count), 0),
                    func.coalesce(func.sum(TurnRow.filler_count), 0),
                    func.coalesce(func.sum(TurnRow.restart_count), 0),
                )
                .join(SessionRow, SessionRow.id == TurnRow.session_id)
                .where(
                    SessionRow.user_id == user_id,
                    TurnRow.role == "learner",
                    TurnRow.created_at >= start,
                    TurnRow.created_at < end,
                )
            ).one()
        return SpeechTotals(int(words), int(fillers), int(restarts))

    def admin_feedback_of(self, user_id: int, limit: int) -> list[FeedbackRecord]:
        """What this person wrote to us on purpose in the feedback form."""
        return self._list_feedback(user_id, False, limit)

    def set_disabled(self, user_id: int, disabled: bool) -> bool:
        with self._db() as db, db.begin():
            user = db.get(UserRow, user_id)
            if user is None:
                return False
            user.disabled_at = utcnow() if disabled else None
            return True

    def set_admin(self, user_id: int, is_admin: bool) -> bool:
        with self._db() as db, db.begin():
            user = db.get(UserRow, user_id)
            if user is None:
                return False
            user.is_admin = is_admin
            return True

    # --- privacy: consent, export, erase, facts, daily limit (ADR 0007, sections 4 and 6) ---

    def consent_version(self) -> int | None:
        with self._db() as db:
            row = db.get(UserProfileRow, self._uid)
            return row.consent_version if row else None

    def withdraw_consent(self) -> None:
        """Takes the consent back: routes that process the person's words refuse again."""
        with self._db() as db, db.begin():
            row = db.get(UserProfileRow, self._uid)
            if row is not None:
                row.consent_version = None
                row.consent_at = None
                row.adult_confirmed_at = None

    def record_consent(self, version: int, now: datetime) -> None:
        """Stores which notice the person accepted, and when, with the 18+ confirmation."""
        with self._db() as db, db.begin():
            row = db.get(UserProfileRow, self._uid)
            if row is None:
                row = UserProfileRow(user_id=self._uid)
                db.add(row)
            row.consent_version = version
            row.consent_at = now
            row.adult_confirmed_at = now

    def completed_turns_since(self, start: datetime) -> int:
        """Learner turns that were answered and saved since `start` (a failed turn saves
        nothing, so it never counts)."""
        with self._db() as db:
            return (
                db.scalar(
                    select(func.count(TurnRow.id))
                    .join(SessionRow, SessionRow.id == TurnRow.session_id)
                    .where(
                        SessionRow.user_id == self._uid,
                        TurnRow.role == "learner",
                        TurnRow.created_at >= start,
                    )
                )
                or 0
            )

    def sessions_started_since(self, start: datetime) -> int:
        with self._db() as db:
            return (
                db.scalar(
                    select(func.count(SessionRow.id)).where(
                        SessionRow.user_id == self._uid, SessionRow.started_at >= start
                    )
                )
                or 0
            )

    def daily_limit(self, default: int) -> int:
        """Turns allowed per day for this person: the admin's override, else the default."""
        with self._db() as db:
            user = db.get(UserRow, self._uid)
            override = user.daily_turn_limit if user else None
        return default if override is None else override

    def set_daily_limit(self, user_id: int, limit: int | None) -> bool:
        """Admin: a per-person limit (0 means no limit), or None for the server default."""
        with self._db() as db, db.begin():
            user = db.get(UserRow, user_id)
            if user is None:
                return False
            user.daily_turn_limit = limit
            return True

    def delete_fact(self, key: str) -> bool:
        with self._db() as db, db.begin():
            result = cast(
                CursorResult[Any],
                db.execute(
                    delete(LearnerFactRow).where(
                        LearnerFactRow.user_id == self._uid, LearnerFactRow.key == key
                    )
                ),
            )
            return result.rowcount == 1

    def export_data(self) -> dict[str, Any]:
        """Everything kept about this person, as plain JSON data (nothing of anyone else)."""

        def iso(moment: datetime | None) -> str | None:
            return moment.isoformat() if moment else None

        profile = self.get_profile()
        with self._db() as db:
            sessions = []
            for row in db.scalars(
                select(SessionRow)
                .where(SessionRow.user_id == self._uid)
                .order_by(SessionRow.started_at)
            ).all():
                turns = []
                for turn in row.turns:
                    turns.append(
                        {
                            "id": turn.id,
                            "at": iso(turn.created_at),
                            "role": turn.role,
                            "text": turn.text,
                            "answer_ms": turn.answer_ms,
                            "corrections": [
                                {
                                    "original": c.original,
                                    "corrected": c.corrected,
                                    "explanation": c.explanation,
                                    "pattern": c.pattern,
                                }
                                for c in turn.corrections
                            ],
                        }
                    )
                sessions.append(
                    {
                        "id": row.id,
                        "started_at": iso(row.started_at),
                        "ended_at": iso(row.ended_at),
                        "tutor_name": row.tutor_name,
                        "situation_id": row.situation_id,
                        "topic": row.topic,
                        "deleted_at": iso(row.deleted_at),
                        "summary": json.loads(row.summary_json) if row.summary_json else None,
                        "turns": turns,
                    }
                )
            facts = [
                {
                    "key": f.key,
                    "category": f.category,
                    "fact": f.fact,
                    "updated_at": iso(f.updated_at),
                }
                for f in db.scalars(
                    select(LearnerFactRow).where(LearnerFactRow.user_id == self._uid)
                ).all()
            ]
            daily_words = [
                {"day": d.day, "word": d.word, "said_at": iso(d.said_at)}
                for d in db.scalars(select(DailyWordRow).where(DailyWordRow.user_id == self._uid))
            ]
            practice_results = [
                {
                    "pattern": r.pattern,
                    "right_first": r.right_first,
                    "right_second": r.right_second,
                    "missed": r.missed,
                }
                for r in db.scalars(
                    select(PracticeResultRow).where(PracticeResultRow.user_id == self._uid)
                )
            ]
            wording_notes = [
                {"kind": n.kind, "example": n.example, "better": n.better, "at": iso(n.created_at)}
                for n in db.scalars(select(ToneNoteRow).where(ToneNoteRow.user_id == self._uid))
            ]
            errors = [
                {
                    "pattern": e.pattern,
                    "count": e.count,
                    "status": e.status,
                    "first_seen": iso(e.first_seen),
                    "last_seen": iso(e.last_seen),
                    "last_example": e.last_example,
                    "last_fix": e.last_fix,
                }
                for e in db.scalars(
                    select(ErrorLogRow).where(ErrorLogRow.user_id == self._uid)
                ).all()
            ]
            feedback = [
                {
                    "at": iso(f.created_at),
                    "session_id": f.session_id,
                    "kind": f.kind,
                    "rating": f.rating,
                    "topics": [t for t in f.topics.split(",") if t],
                    "text": f.text,
                }
                for f in db.scalars(
                    select(FeedbackRow).where(FeedbackRow.user_id == self._uid)
                ).all()
            ]
        with self._db() as db:
            activities = [
                {
                    "kind": a.kind,
                    "name": a.name,
                    "state": a.state,
                    "turn_count": a.turn_count,
                    "last_tutor_line": a.last_tutor_line,
                    "started_at": iso(a.created_at),
                    "updated_at": iso(a.updated_at),
                }
                for a in db.scalars(
                    select(ActivityRow)
                    .where(ActivityRow.user_id == self._uid)
                    .order_by(ActivityRow.created_at)
                ).all()
            ]
        plan, plan_at = self.get_plan()
        return {
            "exported_at": iso(utcnow()),
            "profile": {field: getattr(profile, field) for field in PROFILE_EXPORT_FIELDS},
            "sessions": sessions,
            "learned_facts": facts,
            "error_log": errors,
            "wording_notes": wording_notes,
            "practice_results": practice_results,
            "daily_words": daily_words,
            "feedback": feedback,
            "activities": activities,
            "plan": {
                "focus_skill": plan.focus_skill,
                "steps": [{"kind": x.kind, "title": x.title, "why": x.why} for x in plan.steps],
                "change_note": plan.change_note,
                "priority": plan.priority,
                "updated_at": iso(plan_at),
            },
        }

    def erase(self) -> list[str]:
        """Deletes the person and every row that belongs to them, in one transaction, and
        returns their session ids so the caller can delete the audio files."""
        uid = self._uid
        with self._db() as db, db.begin():
            session_ids = list(db.scalars(select(SessionRow.id).where(SessionRow.user_id == uid)))
            turn_ids = select(TurnRow.id).where(TurnRow.session_id.in_(session_ids))
            db.execute(delete(CorrectionRow).where(CorrectionRow.turn_id.in_(turn_ids)))
            db.execute(delete(TurnRow).where(TurnRow.session_id.in_(session_ids)))
            for table in (
                DailyWordRow,
                ToneNoteRow,
                ToneTipRow,
                PracticeResultRow,
                LearnerFactRow,
                ErrorLogRow,
                TurnMetricRow,
                ClaudeCallRow,
                LilyEventRow,
                FeedbackRow,
                ActivityRow,
                LearningPlanRow,
                InviteRow,
                UserTokenRow,
                UserProfileRow,
            ):
                db.execute(delete(table).where(table.user_id == uid))
            db.execute(delete(SessionRow).where(SessionRow.user_id == uid))
            db.execute(delete(UserRow).where(UserRow.id == uid))
        return session_ids

    # --- past conversations (issue 304) ---

    def _conversation(
        self, db: Session, row: SessionRow, cutoff_minutes: int, *, with_messages: bool
    ) -> Conversation:
        turns = db.execute(
            select(TurnRow.role, TurnRow.text, TurnRow.created_at, TurnRow.word_count)
            .where(TurnRow.session_id == row.id)
            .order_by(TurnRow.id)
        ).all()
        learner_turns = [t for t in turns if t.role == "learner"]
        words = {"learner": 0, "tutor": 0}
        for t in turns:
            words[t.role] = words.get(t.role, 0) + (t.word_count or 0)
        total = words["learner"] + words["tutor"]
        last_learner = learner_turns[-1].created_at if learner_turns else row.started_at
        tutor_lines = [t.text for t in turns if t.role == "tutor"]
        cutoff = _naive(utcnow()) - timedelta(minutes=cutoff_minutes)
        return Conversation(
            id=row.id,
            title=row.topic or "Free talk",
            started_at=_utc(row.started_at),
            minutes=active_minutes(_naive(row.started_at), _naive(last_learner)),
            learner_share=round(words["learner"] * 100 / total) if total else None,
            stopped_halfway=row.ended_at is None and _naive(last_learner) < cutoff,
            last_tutor_line=tutor_lines[-1][:200] if tutor_lines else None,
            situation_id=row.situation_id,
            messages=[(t.role, t.text, _utc(t.created_at)) for t in turns]
            if with_messages
            else None,
        )

    def _listed_sessions(self, cutoff_minutes: int, min_turns: int) -> Any:
        """Own, not deleted conversations that have started for real and are not running now."""
        cutoff = _naive(utcnow()) - timedelta(minutes=cutoff_minutes)
        count = (
            select(func.count(TurnRow.id))
            .where(TurnRow.session_id == SessionRow.id, TurnRow.role == "learner")
            .scalar_subquery()
        )
        last = (
            select(func.max(TurnRow.created_at))
            .where(TurnRow.session_id == SessionRow.id)
            .scalar_subquery()
        )
        return (
            select(SessionRow)
            .where(
                SessionRow.user_id == self._uid,
                SessionRow.deleted_at.is_(None),
                count >= min_turns,
                or_(SessionRow.ended_at.is_not(None), last < cutoff),
            )
            .order_by(SessionRow.started_at.desc())
        )

    def list_conversations(
        self, cutoff_minutes: int, min_turns: int, limit: int, before: datetime | None
    ) -> tuple[list[Conversation], datetime | None]:
        """Newest first, `limit` at a time. The second value is the `before` for the next page,
        or None at the end."""
        query = self._listed_sessions(cutoff_minutes, min_turns)
        if before is not None:
            query = query.where(SessionRow.started_at < _naive(before))
        with self._db() as db:
            rows = db.scalars(query.limit(limit + 1)).all()
            page = rows[:limit]
            items = [self._conversation(db, r, cutoff_minutes, with_messages=False) for r in page]
        more = len(rows) > limit
        return items, (items[-1].started_at if more and items else None)

    def get_conversation(
        self, session_id: str, cutoff_minutes: int, min_turns: int
    ) -> Conversation | None:
        with self._db() as db:
            row = db.scalar(
                self._listed_sessions(cutoff_minutes, min_turns).where(SessionRow.id == session_id)
            )
            if row is None:
                return None
            return self._conversation(db, row, cutoff_minutes, with_messages=True)

    def delete_conversation(self, session_id: str, data_dir: Path, cutoff_minutes: int) -> bool:
        """Deletes the words of one conversation: turns' text, corrections, summary, topic,
        recordings and the activity that quotes it. The row and the numbers of its turns stay, so
        the streak, counts, mistake counts and plan do not change. Notes about the learner and
        feedback they wrote stay too. False if it is not theirs, already deleted, or still
        running (an ended or cut-off one can be deleted)."""
        cutoff = _naive(utcnow()) - timedelta(minutes=cutoff_minutes)
        last = (
            select(func.max(TurnRow.created_at))
            .where(TurnRow.session_id == SessionRow.id)
            .scalar_subquery()
        )
        with self._db() as db, db.begin():
            row = db.scalar(
                select(SessionRow).where(
                    SessionRow.id == session_id,
                    SessionRow.user_id == self._uid,
                    SessionRow.deleted_at.is_(None),
                    or_(SessionRow.ended_at.is_not(None), last.is_(None), last < cutoff),
                )
            )
            if row is None:
                return False
            turn_ids = select(TurnRow.id).where(TurnRow.session_id == session_id)
            self._forget_examples(db, session_id)
            db.execute(delete(CorrectionRow).where(CorrectionRow.turn_id.in_(turn_ids)))
            db.execute(
                update(TurnRow)
                .where(TurnRow.session_id == session_id)
                .values(text="", audio_path=None)
            )
            # A finished talk stays as a count (the day's "done" number does not change), with
            # its name and last line gone; every other activity goes with the talk.
            mine = (ActivityRow.user_id == self._uid, ActivityRow.session_id == session_id)
            db.execute(
                update(ActivityRow)
                .where(*mine, ActivityRow.state == "finished")
                .values(name="", last_tutor_line=None)
            )
            db.execute(delete(ActivityRow).where(*mine, ActivityRow.state != "finished"))
            db.execute(
                delete(ToneNoteRow).where(
                    ToneNoteRow.user_id == self._uid, ToneNoteRow.session_id == session_id
                )
            )
            row.summary_json = None
            row.end_result_json = None
            row.topic = None
            row.offer_ref = row.offer_type = row.offer_title = row.offer_topic = None
            row.situation_id = None
            row.deleted_at = utcnow()
        shutil.rmtree(data_dir / "audio" / session_id, ignore_errors=True)
        return True

    def _forget_examples(self, db: Session, session_id: str) -> None:
        """Clears the quoted example and fix of every mistake kind that took them from this talk.
        Rows saved before the talk was recorded are cleared when their example appears in
        something the learner said in the talk (the safe side: it may clear one too many)."""
        said = " ".join(
            " ".join(t.split()).lower()
            for t in db.scalars(
                select(TurnRow.text).where(
                    TurnRow.session_id == session_id, TurnRow.role == "learner"
                )
            )
        )
        for r in db.scalars(select(ErrorLogRow).where(ErrorLogRow.user_id == self._uid)).all():
            mine = r.last_session_id == session_id
            old = r.last_session_id is None and bool(
                " ".join(r.last_example.split()).lower().strip(" .,!?")
                and " ".join(r.last_example.split()).lower().strip(" .,!?") in said
            )
            if mine or old:
                r.last_example = r.last_fix = ""
                r.last_session_id = None

    # --- the admin audit log (ADR 0008) ---

    def add_audit(self, action: str, user_id: int | None = None) -> None:
        """Writes one line to the audit log: the kind of action and the user id it touched."""
        with self._db() as db, db.begin():
            db.add(AdminAuditRow(action=action[:40], user_id=user_id))

    def audit_log(self, limit: int = 100) -> list[tuple[datetime, str, int | None]]:
        """Newest first: when, what and which user id."""
        with self._db() as db:
            rows = db.scalars(
                select(AdminAuditRow).order_by(AdminAuditRow.id.desc()).limit(limit)
            ).all()
            return [(_utc(r.at), r.action, r.user_id) for r in rows]

    def delete_session_audio(self, session_id: str, data_dir: Path) -> int:
        """Deletes every recording of one session (when it ends) and forgets their paths."""
        removed = 0
        with self._db() as db, db.begin():
            self._owned(db, session_id)
            for turn in db.scalars(
                select(TurnRow).where(
                    TurnRow.session_id == session_id, TurnRow.audio_path.is_not(None)
                )
            ).all():
                if turn.audio_path:
                    Path(turn.audio_path).unlink(missing_ok=True)
                    removed += 1
                turn.audio_path = None
        shutil.rmtree(data_dir / "audio" / session_id, ignore_errors=True)
        return removed

    def prune_audio(self, older_than_days: int, data_dir: Path, until_end: bool = False) -> int:
        """Deletes recordings past the retention (all people) and forgets their paths. With 0
        days (the default) every recording older than an hour goes: the hour keeps a turn that
        is being processed safe, and clears what was saved before recordings were deleted
        right after transcription. Empty session folders are removed too.

        With `until_end` (and 0 days) a recording of a session that is still open is kept, so
        the pronunciation check can use it; an open session loses its recordings after 24
        hours, and an ended one after the hour of grace."""
        grace = max(timedelta(days=older_than_days), timedelta(hours=1))
        cutoff = utcnow() - grace
        removed = 0
        query = select(TurnRow).where(TurnRow.audio_path.is_not(None), TurnRow.created_at < cutoff)
        if until_end and older_than_days == 0:
            query = (
                select(TurnRow)
                .join(SessionRow, SessionRow.id == TurnRow.session_id)
                .where(
                    TurnRow.audio_path.is_not(None),
                    TurnRow.created_at < cutoff,
                    or_(
                        SessionRow.ended_at.is_not(None),
                        TurnRow.created_at < utcnow() - timedelta(hours=24),
                    ),
                )
            )
        with self._db() as db, db.begin():
            for turn in db.scalars(query).all():
                if turn.audio_path:
                    Path(turn.audio_path).unlink(missing_ok=True)
                    removed += 1
                turn.audio_path = None
        audio_root = data_dir / "audio"
        if until_end and older_than_days == 0 and audio_root.is_dir():
            # A file no row points to (its turn failed after transcription) is not kept past a day.
            stale = utcnow().timestamp() - 24 * 3600
            for path in audio_root.glob("*/*"):
                if path.is_file() and path.stat().st_mtime < stale:
                    path.unlink(missing_ok=True)
        if audio_root.is_dir():
            for folder in audio_root.iterdir():
                if folder.is_dir():
                    try:
                        folder.rmdir()  # only succeeds when empty
                    except OSError:
                        pass
        return removed

    def prune_metrics(self, older_than_days: int) -> int:
        cutoff = utcnow() - timedelta(days=older_than_days)
        removed = 0
        with self._db() as db, db.begin():
            for table in (TurnMetricRow, ClaudeCallRow, LilyEventRow):
                result = cast(
                    CursorResult[Any],
                    db.execute(delete(table).where(table.created_at < cutoff)),
                )
                removed += result.rowcount
        return removed
