"""Database models (SQLAlchemy 2.0). Schema changes go through Alembic migrations."""

from datetime import UTC, datetime

from sqlalchemy import CheckConstraint, ForeignKey, Index, String, Text
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


def utcnow() -> datetime:
    return datetime.now(UTC)


class Base(DeclarativeBase):
    pass


class SessionRow(Base):
    __tablename__ = "sessions"

    id: Mapped[str] = mapped_column(String(32), primary_key=True)
    started_at: Mapped[datetime] = mapped_column(default=utcnow)
    ended_at: Mapped[datetime | None]
    summary_json: Mapped[str | None] = mapped_column(Text)
    # The name the tutor used in this session; NULL for sessions before names existed.
    tutor_name: Mapped[str | None] = mapped_column(String(20))

    turns: Mapped[list["TurnRow"]] = relationship(back_populates="session", order_by="TurnRow.id")


class TurnRow(Base):
    __tablename__ = "turns"
    __table_args__ = (
        CheckConstraint("role IN ('learner', 'tutor')", name="ck_turns_role"),
        # A retry of the same request (same key) must not save the learner's turn twice.
        Index("ux_turns_session_idempotency_key", "session_id", "idempotency_key", unique=True),
    )

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    session_id: Mapped[str] = mapped_column(ForeignKey("sessions.id"), index=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    role: Mapped[str] = mapped_column(String(10))
    text: Mapped[str] = mapped_column(Text)
    audio_path: Mapped[str | None] = mapped_column(Text)
    # Speaking measures, filled in for every turn; clarity only for the learner.
    word_count: Mapped[int | None]
    filler_count: Mapped[int | None]
    restart_count: Mapped[int | None]
    clarity: Mapped[str | None] = mapped_column(String(10))
    # The app's Idempotency-Key for this request; only on the learner's turn.
    idempotency_key: Mapped[str | None] = mapped_column(String(64))

    session: Mapped[SessionRow] = relationship(back_populates="turns")
    corrections: Mapped[list["CorrectionRow"]] = relationship(back_populates="turn")


class CorrectionRow(Base):
    __tablename__ = "corrections"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    turn_id: Mapped[int] = mapped_column(ForeignKey("turns.id"), index=True)
    original: Mapped[str] = mapped_column(Text)
    corrected: Mapped[str] = mapped_column(Text)
    explanation: Mapped[str] = mapped_column(Text)
    pattern: Mapped[str] = mapped_column(String(64))

    turn: Mapped[TurnRow] = relationship(back_populates="corrections")


class ErrorLogRow(Base):
    """One row per error pattern, counted once per session it appears in.

    A pattern absent for FIXED_AFTER_SESSIONS sessions in a row is marked
    "fixed"; it becomes "active" again if it returns."""

    __tablename__ = "error_log"

    pattern: Mapped[str] = mapped_column(String(64), primary_key=True)
    count: Mapped[int]
    status: Mapped[str] = mapped_column(String(10), default="active", server_default="active")
    sessions_absent: Mapped[int] = mapped_column(default=0, server_default="0")
    first_seen: Mapped[datetime]
    last_seen: Mapped[datetime]
    last_example: Mapped[str] = mapped_column(Text)
    last_fix: Mapped[str] = mapped_column(Text)


class LearnerFactRow(Base):
    """A durable fact about the learner, kept up to date across sessions."""

    __tablename__ = "learner_facts"

    key: Mapped[str] = mapped_column(String(64), primary_key=True)
    category: Mapped[str] = mapped_column(String(20))
    fact: Mapped[str] = mapped_column(Text)
    source_session_id: Mapped[str] = mapped_column(ForeignKey("sessions.id"))
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    updated_at: Mapped[datetime] = mapped_column(default=utcnow)


class TurnMetricRow(Base):
    """How one learner turn went: timings, tokens and any error. Never learner text.

    Rows are kept METRICS_RETENTION_DAYS days (see docs/deploy.md). `session_id` is a plain
    column, not a foreign key: a metric must be saved even when the turn itself failed."""

    __tablename__ = "turn_metrics"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    session_id: Mapped[str] = mapped_column(String(32), index=True)
    input_kind: Mapped[str] = mapped_column(String(5))  # "audio" or "text"
    streamed: Mapped[bool]
    upload_bytes: Mapped[int | None]
    upload_ms: Mapped[int | None]  # first byte of the request until the whole upload arrived
    stt_ms: Mapped[int | None]
    tutor_ms: Mapped[int | None]
    tts_ms: Mapped[int | None]  # all sentences when streamed
    first_audio_ms: Mapped[int | None]  # streamed turns only, from the end of the upload
    turn_id: Mapped[int | None] = mapped_column(index=True)  # the learner turn, once it exists
    first_sound_ms: Mapped[int | None]  # app-reported: button release to first sound played
    total_ms: Mapped[int | None]  # server time, from the end of the upload
    model: Mapped[str | None] = mapped_column(String(64))
    input_tokens: Mapped[int | None]
    cache_read_tokens: Mapped[int | None]
    cache_write_tokens: Mapped[int | None]
    output_tokens: Mapped[int | None]
    error_stage: Mapped[str | None] = mapped_column(String(10))  # upload, stt, tutor or tts
    error_code: Mapped[int | None]  # the HTTP status, or NULL when only audio failed
    error_name: Mapped[str | None] = mapped_column(String(32))  # e.g. tutor_timeout
    app_version: Mapped[str | None] = mapped_column(String(32))
    network: Mapped[str | None] = mapped_column(String(16))


class ClaudeCallRow(Base):
    """Tokens of one Claude call (a turn, the greeting or the summary). Never learner text.
    Kept METRICS_RETENTION_DAYS days, like turn_metrics. `session_id` is a plain column."""

    __tablename__ = "claude_calls"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    session_id: Mapped[str] = mapped_column(String(32), index=True)
    call: Mapped[str] = mapped_column(String(10))
    model: Mapped[str] = mapped_column(String(64))
    input_tokens: Mapped[int]
    cache_read_tokens: Mapped[int]
    cache_write_tokens: Mapped[int]
    output_tokens: Mapped[int]
    ms: Mapped[int | None]


class FeedbackRow(Base):
    """What the learner said about a session or about the app. Never conversation text; the
    free text is what the person typed in the feedback form. A session has at most one row:
    sending again replaces it. `session_id` is a plain column, like in the metrics tables, so
    feedback outlives pruned metrics."""

    __tablename__ = "feedback"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    session_id: Mapped[str | None] = mapped_column(String(32), unique=True)
    kind: Mapped[str] = mapped_column(String(8))  # bug, idea, tutor or other
    rating: Mapped[int | None]  # 1 to 5, session feedback only
    text: Mapped[str | None] = mapped_column(Text)
    app_version: Mapped[str | None] = mapped_column(String(32))
    device_model: Mapped[str | None] = mapped_column(String(64))
    network: Mapped[str | None] = mapped_column(String(16))
    read_at: Mapped[datetime | None]
