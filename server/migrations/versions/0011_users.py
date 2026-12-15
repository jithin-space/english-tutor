"""accounts: users, tokens, invites, profiles, and user_id on every person's data

Revision ID: 0011
Revises: 0010
Create Date: 2026-12-13 20:00:00.000000

Run it with the API stopped: it is then the only process using the file. It first takes a
copy of the database with SQLite's online backup, so a restore is one file copy
(docs/deploy.md, "Accounts migration"). Everything that exists belongs to the owner, user 1.
The owner's token is added at start-up from API_TOKEN (see Store.ensure_owner_token), so the
phone that works today keeps working without pairing again.
"""

import sqlite3
from collections.abc import Sequence
from datetime import UTC, datetime
from pathlib import Path

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0011"
down_revision: str | Sequence[str] | None = "0010"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None

OWNER = 1
SIMPLE_TABLES = ("sessions", "turn_metrics", "claude_calls", "feedback")


def _backup(bind: sa.engine.Connection) -> None:
    """Copies an existing database with SQLite's online backup API (never a plain file copy:
    recent writes can still be in the WAL file). The name has the time, so it is never
    overwritten."""
    url = bind.engine.url
    if url.get_backend_name() != "sqlite" or not url.database or url.database == ":memory:":
        return
    holds_data = any(
        bind.execute(sa.text(f"SELECT EXISTS (SELECT 1 FROM {table})")).scalar()
        for table in ("sessions", "error_log", "learner_facts")
    )
    if not holds_data:
        return  # a new database: nothing to protect
    stamp = datetime.now(UTC).strftime("%Y%m%dT%H%M%S%fZ")
    target = Path(f"{url.database}.before-0011-{stamp}")
    source = sqlite3.connect(url.database)
    try:
        copy = sqlite3.connect(target)
        try:
            source.backup(copy)
        finally:
            copy.close()
    finally:
        source.close()


def _add_user_id(table: str) -> None:
    with op.batch_alter_table(table) as batch:
        batch.add_column(
            sa.Column("user_id", sa.Integer(), nullable=False, server_default=str(OWNER))
        )
        batch.create_foreign_key(f"fk_{table}_user_id", "users", ["user_id"], ["id"])
        batch.create_index(f"ix_{table}_user_id", ["user_id"])
    # No default afterwards: an insert without a user is an error, never a silent owner row.
    with op.batch_alter_table(table) as batch:
        batch.alter_column(
            "user_id", existing_type=sa.Integer(), existing_nullable=False, server_default=None
        )


def _rekey(table: str, key: str, columns: list[sa.Column]) -> None:
    """Rebuilds `table` with the primary key (user_id, key); old rows go to the owner."""
    new = f"{table}_new"
    names = ", ".join([key, *[c.name for c in columns]])
    op.create_table(
        new,
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), nullable=False),
        sa.Column(key, sa.String(length=64), nullable=False),
        *columns,
        sa.PrimaryKeyConstraint("user_id", key),
    )
    op.execute(f"INSERT INTO {new} (user_id, {names}) SELECT {OWNER}, {names} FROM {table}")
    op.drop_table(table)
    op.rename_table(new, table)


def upgrade() -> None:
    _backup(op.get_bind())
    now = datetime.now(UTC)

    users = op.create_table(
        "users",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("display_name", sa.String(length=50), nullable=False),
        sa.Column("is_admin", sa.Boolean(), server_default="0", nullable=False),
        sa.Column("created_at", sa.DateTime(), nullable=False),
        sa.Column("disabled_at", sa.DateTime(), nullable=True),
        sa.Column("daily_turn_limit", sa.Integer(), nullable=True),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_table(
        "user_tokens",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("user_id", sa.Integer(), nullable=False),
        sa.Column("token_hash", sa.String(length=64), nullable=False),
        sa.Column("device_name", sa.String(length=64), nullable=False),
        sa.Column("source", sa.String(length=10), server_default="invite", nullable=False),
        sa.Column("created_at", sa.DateTime(), nullable=False),
        sa.Column("last_used_at", sa.DateTime(), nullable=True),
        sa.Column("revoked_at", sa.DateTime(), nullable=True),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("token_hash"),
    )
    op.create_index("ix_user_tokens_user_id", "user_tokens", ["user_id"])
    op.create_table(
        "invites",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("user_id", sa.Integer(), nullable=False),
        sa.Column("code_hash", sa.String(length=64), nullable=False),
        sa.Column("created_at", sa.DateTime(), nullable=False),
        sa.Column("expires_at", sa.DateTime(), nullable=False),
        sa.Column("used_at", sa.DateTime(), nullable=True),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("code_hash"),
    )
    op.create_index("ix_invites_user_id", "invites", ["user_id"])
    profiles = op.create_table(
        "user_profiles",
        sa.Column("user_id", sa.Integer(), nullable=False),
        sa.Column("tutor_name", sa.String(length=20), nullable=True),
        sa.Column("level", sa.String(length=12), nullable=True),
        sa.Column("strictness", sa.String(length=8), nullable=True),
        sa.Column("goals", sa.Text(), nullable=True),
        sa.Column("job_domain", sa.Text(), nullable=True),
        sa.Column("native_language", sa.String(length=50), nullable=True),
        sa.Column("interests", sa.Text(), nullable=True),
        sa.Column("daily_target_minutes", sa.Integer(), nullable=True),
        sa.Column("consent_version", sa.Integer(), nullable=True),
        sa.Column("consent_at", sa.DateTime(), nullable=True),
        sa.Column("adult_confirmed_at", sa.DateTime(), nullable=True),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("user_id"),
    )

    # The owner: admin, and recorded as consented (version 0), so the app on their phone today
    # is not locked out when consent is enforced.
    op.bulk_insert(
        users,
        [{"id": OWNER, "display_name": "Owner", "is_admin": True, "created_at": now}],
    )
    op.bulk_insert(
        profiles,
        [
            {
                "user_id": OWNER,
                "consent_version": 0,
                "consent_at": now,
                "adult_confirmed_at": now,
            }
        ],
    )

    for table in SIMPLE_TABLES:
        _add_user_id(table)
    _rekey(
        "error_log",
        "pattern",
        [
            sa.Column("count", sa.Integer(), nullable=False),
            sa.Column("status", sa.String(length=10), server_default="active", nullable=False),
            sa.Column("sessions_absent", sa.Integer(), server_default="0", nullable=False),
            sa.Column("first_seen", sa.DateTime(), nullable=False),
            sa.Column("last_seen", sa.DateTime(), nullable=False),
            sa.Column("last_example", sa.Text(), nullable=False),
            sa.Column("last_fix", sa.Text(), nullable=False),
        ],
    )
    _rekey(
        "learner_facts",
        "key",
        [
            sa.Column("category", sa.String(length=20), nullable=False),
            sa.Column("fact", sa.Text(), nullable=False),
            sa.Column(
                "source_session_id",
                sa.String(length=32),
                sa.ForeignKey("sessions.id"),
                nullable=False,
            ),
            sa.Column("created_at", sa.DateTime(), nullable=False),
            sa.Column("updated_at", sa.DateTime(), nullable=False),
        ],
    )


def downgrade() -> None:
    raise NotImplementedError(
        "Accounts cannot be undone in place: other people's data would merge into one. "
        "Stop the API and restore the copy named tutor.db.before-0011-<time> "
        "(docs/deploy.md, 'Accounts migration')."
    )
