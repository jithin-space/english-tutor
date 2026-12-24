"""Counts of what Lily's rules did, for the admin page: kind and time only (#263).

Revision ID: 0032
Revises: 0031
"""

import sqlalchemy as sa
from alembic import op

revision = "0032"
down_revision = "0031"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "lily_events",
        sa.Column("id", sa.Integer(), primary_key=True, autoincrement=True),
        sa.Column("created_at", sa.DateTime(), nullable=False),
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("kind", sa.String(20), nullable=False),
    )
    op.create_index("ix_lily_events_created_at", "lily_events", ["created_at"])
    op.create_index("ix_lily_events_user_id", "lily_events", ["user_id"])


def downgrade() -> None:
    op.drop_table("lily_events")
