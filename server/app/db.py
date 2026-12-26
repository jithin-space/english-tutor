"""Database models (SQLAlchemy 2.0). Schema changes go through Alembic migrations."""

from datetime import UTC, datetime

from sqlalchemy import CheckConstraint, ForeignKey, Index, String, Text, false, true
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


def utcnow() -> datetime:
    return datetime.now(UTC)


class Base(DeclarativeBase):
    pass


OWNER_ID = 1  # the person who ran the server before accounts existed


class UserRow(Base):
    """A person who practises. `is_admin` is set for the owner; admin routes check it."""

    __tablename__ = "users"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    display_name: Mapped[str] = mapped_column(String(50))
    is_admin: Mapped[bool] = mapped_column(default=False, server_default="0")
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    disabled_at: Mapped[datetime | None]
    # Cost guard (ADR 0007); NULL means the server-wide default.
    daily_turn_limit: Mapped[int | None]


class UserTokenRow(Base):
    """One token per phone. Only the SHA-256 of the token is stored. `source` is "env" for the
    token that comes from API_TOKEN: it is replaced when API_TOKEN changes."""

    __tablename__ = "user_tokens"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    device_name: Mapped[str] = mapped_column(String(64))
    source: Mapped[str] = mapped_column(String(10), default="invite", server_default="invite")
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    last_used_at: Mapped[datetime | None]
    revoked_at: Mapped[datetime | None]


class InviteRow(Base):
    """A one-time code that pairs a phone with a user. Only its SHA-256 is stored."""

    __tablename__ = "invites"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    code_hash: Mapped[str] = mapped_column(String(64), unique=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    expires_at: Mapped[datetime]
    used_at: Mapped[datetime | None]


class UserProfileRow(Base):
    """What the tutor can act on, and the consent record (ADR 0007, section 3). The profile
    routes come with a later issue; the consent columns exist from the start so the owner can
    be recorded as consented."""

    __tablename__ = "user_profiles"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    tutor_name: Mapped[str | None] = mapped_column(String(20))
    level: Mapped[str | None] = mapped_column(String(12))
    strictness: Mapped[str | None] = mapped_column(String(8))
    goals: Mapped[str | None] = mapped_column(Text)
    job_domain: Mapped[str | None] = mapped_column(Text)
    native_language: Mapped[str | None] = mapped_column(String(50))
    interests: Mapped[str | None] = mapped_column(Text)
    daily_target_minutes: Mapped[int | None]
    consent_version: Mapped[int | None]
    consent_at: Mapped[datetime | None]
    adult_confirmed_at: Mapped[datetime | None]
    age_group: Mapped[str | None] = mapped_column(String(20))
    name_sound: Mapped[str | None] = mapped_column(String(40))  # English letters the voice reads
    welcomed_at: Mapped[datetime | None]  # when the welcome flow was finished or skipped
    # Settings > Practice > Wording tips (issue 265); on unless the learner turned it off.
    wording_tips: Mapped[bool] = mapped_column(default=True, server_default=true())


def user_fk() -> Mapped[int]:
    """The `user_id` column every table that holds a person's data has."""
    return mapped_column(ForeignKey("users.id"), index=True)


class SessionRow(Base):
    __tablename__ = "sessions"

    id: Mapped[str] = mapped_column(String(32), primary_key=True)
    user_id: Mapped[int] = user_fk()
    started_at: Mapped[datetime] = mapped_column(default=utcnow)
    ended_at: Mapped[datetime | None]
    summary_json: Mapped[str | None] = mapped_column(Text)
    # The name the tutor used in this session; NULL for sessions before names existed.
    tutor_name: Mapped[str | None] = mapped_column(String(20))
    # What the learner chose to talk about ("free"), or nothing ("tutor_pick", the default).
    topic: Mapped[str | None] = mapped_column(String(100))
    # How often "Another topic" was used, capped per session (it costs a Claude call).
    topic_changes: Mapped[int] = mapped_column(default=0, server_default="0")
    topic_mode: Mapped[str] = mapped_column(
        String(12), default="tutor_pick", server_default="tutor_pick"
    )
    # How long the learner chose for this session, in minutes; NULL means no time limit.
    target_minutes: Mapped[int | None]
    # The one extension a session gets ("Keep going: 5 more minutes", issue 188): 0 or 5.
    extended_minutes: Mapped[int] = mapped_column(default=0, server_default="0")
    # The one offer Lily made in the greeting (issue #209): "a12" or "s3f9c1d2", its type and
    # title, and where it stands (offered, accepted or declined).
    offer_ref: Mapped[str | None] = mapped_column(String(20))
    offer_type: Mapped[str | None] = mapped_column(String(20))
    offer_title: Mapped[str | None] = mapped_column(String(100))
    offer_topic: Mapped[str | None] = mapped_column(String(100))
    offer_state: Mapped[str | None] = mapped_column(String(10))
    # The practice of a repeated mistake in this talk (issue 202): the pattern, the three made-up
    # sentences, where it stands and the results so far. Server-made sentences, never the
    # learner's own words.
    practice_json: Mapped[str | None] = mapped_column(Text)
    # The situation card the learner started this session from (issue 200), or NULL.
    situation_id: Mapped[str | None] = mapped_column(String(40))
    # Ending in the background (issue 291): "pending" while the summary is being made, "failed"
    # when it could not be; NULL once it is saved (and for every session before this existed).
    summary_status: Mapped[str | None] = mapped_column(String(10))
    # The whole end-of-session answer, kept so a late summary can be fetched once it is ready.
    end_result_json: Mapped[str | None] = mapped_column(Text)
    # Set when the learner deletes the conversation (issue 304). The words, summary and topic are
    # gone; the row and the numbers of its turns stay, so streaks and counts do not change.
    deleted_at: Mapped[datetime | None]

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
    answer_ms: Mapped[int | None]  # how long the spoken answer was; the audio itself is deleted
    # The app's Idempotency-Key for this request; only on the learner's turn.
    idempotency_key: Mapped[str | None] = mapped_column(String(64))
    # On a tutor turn: the reply is a goodbye and the app should end the session.
    end_session: Mapped[bool] = mapped_column(default=False, server_default=false())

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

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    pattern: Mapped[str] = mapped_column(String(64), primary_key=True)
    count: Mapped[int]
    status: Mapped[str] = mapped_column(String(10), default="active", server_default="active")
    sessions_absent: Mapped[int] = mapped_column(default=0, server_default="0")
    first_seen: Mapped[datetime]
    last_seen: Mapped[datetime]
    last_example: Mapped[str] = mapped_column(Text)
    last_fix: Mapped[str] = mapped_column(Text)
    # The talk the example came from (null for older rows): deleting that talk clears it.
    last_session_id: Mapped[str | None] = mapped_column(String(32))
    # Set when a pattern marked fixed shows up again; cleared when it is fixed again.
    returned_at: Mapped[datetime | None]


class PracticeResultRow(Base):
    """How the practice of one repeated mistake went, in counts: right at the first try, right at
    the second, missed. Shown to Lily as evidence; it never marks a mistake fixed."""

    __tablename__ = "practice_results"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    pattern: Mapped[str] = mapped_column(String(64), primary_key=True)
    right_first: Mapped[int] = mapped_column(default=0, server_default="0")
    right_second: Mapped[int] = mapped_column(default=0, server_default="0")
    missed: Mapped[int] = mapped_column(default=0, server_default="0")
    updated_at: Mapped[datetime] = mapped_column(default=utcnow)


class ToneNoteRow(Base):
    """A sentence of the learner's that was blunt for a polite setting, with a friendlier way
    (issue 265). Kept as wording tips data; a tip needs several talks with the same kind."""

    __tablename__ = "tone_notes"

    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = user_fk()
    session_id: Mapped[str] = mapped_column(String(32), index=True)
    kind: Mapped[str] = mapped_column(String(30))
    example: Mapped[str] = mapped_column(String(100))
    better: Mapped[str] = mapped_column(String(100))
    created_at: Mapped[datetime] = mapped_column(default=utcnow)


class ToneTipRow(Base):
    """When a tip of one kind was last shown, and whether the learner said "Not for me"."""

    __tablename__ = "tone_tips"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    kind: Mapped[str] = mapped_column(String(30), primary_key=True)
    shown_at: Mapped[datetime | None]
    dismissed_at: Mapped[datetime | None]


class DailyWordRow(Base):
    """One of a learner's three words for a day, and whether they said it (issue 198).
    Only the word and the day are kept, never what the learner said."""

    __tablename__ = "daily_words"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    day: Mapped[str] = mapped_column(String(10), primary_key=True)  # 2026-12-24
    word: Mapped[str] = mapped_column(String(30), primary_key=True)
    said_at: Mapped[datetime | None]
    session_id: Mapped[str | None] = mapped_column(String(32))  # the talk the word was said in


class AdminAuditRow(Base):
    """What was done on the admin page, and when. Only the kind of action and the user id it
    touched, never a name, token or any text. `user_id` is a plain column, so the log outlives
    an erased person."""

    __tablename__ = "admin_audit"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    actor: Mapped[str] = mapped_column(String(20), default="admin", server_default="admin")
    action: Mapped[str] = mapped_column(String(40))
    user_id: Mapped[int | None]


class LearnerFactRow(Base):
    """A durable fact about the learner, kept up to date across sessions."""

    __tablename__ = "learner_facts"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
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
    user_id: Mapped[int] = user_fk()
    session_id: Mapped[str] = mapped_column(String(32), index=True)
    input_kind: Mapped[str] = mapped_column(String(5))  # "audio" or "text"
    streamed: Mapped[bool]
    upload_bytes: Mapped[int | None]
    upload_ms: Mapped[int | None]  # first byte of the request until the whole upload arrived
    stt_ms: Mapped[int | None]
    tutor_ms: Mapped[int | None]
    tts_ms: Mapped[int | None]  # all sentences when streamed
    first_audio_ms: Mapped[int | None]  # streamed turns only, from the end of the upload
    # Early turns only, from the end of the upload: when Claude finished the first sentence, and
    # how long the voice took for that sentence. first_audio_ms is about their sum.
    first_sentence_ms: Mapped[int | None]
    first_sentence_tts_ms: Mapped[int | None]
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


class LilyEventRow(Base):
    """One thing Lily's rules did, counted for the admin page (issues 263 and 188): `step_dropped`
    (a plan step taken out after 3 skips), `plan_change` (the plan changed by a rule and the
    learner is told), `plain_fallback` (a failed Claude call replaced by the plain rule),
    `extended` (a talk got its 5 extra minutes), `hard_stop` (a turn refused at 3 times the chosen
    length). A kind and a time, never any text. Kept METRICS_RETENTION_DAYS days, like
    turn_metrics."""

    __tablename__ = "lily_events"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    user_id: Mapped[int] = user_fk()
    kind: Mapped[str] = mapped_column(String(20))


class ClaudeCallRow(Base):
    """Tokens of one Claude call (a turn, the greeting or the summary). Never learner text.
    Kept METRICS_RETENTION_DAYS days, like turn_metrics. `session_id` is a plain column."""

    __tablename__ = "claude_calls"

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, index=True)
    user_id: Mapped[int] = user_fk()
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
    user_id: Mapped[int] = user_fk()
    session_id: Mapped[str | None] = mapped_column(String(32), unique=True)
    kind: Mapped[str] = mapped_column(String(8))  # bug, idea, tutor or other
    rating: Mapped[int | None]  # 1 to 5
    # What the feedback is about: up to 3 of voice, conversation, design, speed, problem, idea,
    # comma separated; empty when none was chosen.
    topics: Mapped[str] = mapped_column(String(60), default="", server_default="")
    text: Mapped[str | None] = mapped_column(Text)
    app_version: Mapped[str | None] = mapped_column(String(32))
    device_model: Mapped[str | None] = mapped_column(String(64))
    network: Mapped[str | None] = mapped_column(String(16))
    read_at: Mapped[datetime | None]


class ActivityRow(Base):
    """Where the learner stopped: a named topic or role-play of one session (issue #207).

    `open` is a running or cut-off session; one that has not been touched for the cut-off time
    counts as unfinished when read. Only the tutor's last line is kept as text, for a recap.
    `session_id` is a plain column, so the row outlives pruning of the session."""

    __tablename__ = "activities"
    __table_args__ = (
        CheckConstraint("kind IN ('topic', 'roleplay')", name="ck_activities_kind"),
        CheckConstraint(
            "state IN ('open', 'unfinished', 'finished', 'declined')", name="ck_activities_state"
        ),
    )

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    user_id: Mapped[int] = user_fk()
    session_id: Mapped[str | None] = mapped_column(String(32), index=True)
    kind: Mapped[str] = mapped_column(String(10))
    name: Mapped[str] = mapped_column(String(100))
    state: Mapped[str] = mapped_column(String(10), default="open", server_default="open")
    turn_count: Mapped[int] = mapped_column(default=0, server_default="0")
    last_tutor_line: Mapped[str | None] = mapped_column(String(300))
    created_at: Mapped[datetime] = mapped_column(default=utcnow)
    updated_at: Mapped[datetime] = mapped_column(default=utcnow)


class LearningPlanRow(Base):
    """Lily's small plan for one learner (issue #208): this week's focus and up to 3 next steps,
    kept as JSON. The goal is read from the profile, not copied here. Steps hold only titles
    made by the server's rules, never conversation text."""

    __tablename__ = "learning_plans"

    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), primary_key=True)
    focus_skill: Mapped[str | None] = mapped_column(String(100))
    steps_json: Mapped[str] = mapped_column(Text, default="[]", server_default="[]")
    dropped_json: Mapped[str] = mapped_column(Text, default="[]", server_default="[]")
    # The focus was set by the learner by talking; it stays until they change it.
    focus_pinned: Mapped[bool] = mapped_column(default=False, server_default=false())
    change_note: Mapped[str | None] = mapped_column(String(200))
    # Which skill area leads and why (issue 253): area, challenger, scores, since, reason. Only
    # area names, numbers and the server's own sentence, never learner text.
    priority_json: Mapped[str | None] = mapped_column(Text)
    updated_at: Mapped[datetime] = mapped_column(default=utcnow)
