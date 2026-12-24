"""Three words for today: the words picked for each learner's day and which were said (#198).

Revision ID: 0029
Revises: 0028
"""

import sqlalchemy as sa
from alembic import op

revision = "0029"
down_revision = "0028"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "daily_words",
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), primary_key=True),
        sa.Column("day", sa.String(10), primary_key=True),
        sa.Column("word", sa.String(30), primary_key=True),
        sa.Column("said_at", sa.DateTime()),
        sa.Column("session_id", sa.String(32)),
    )


def downgrade() -> None:
    op.drop_table("daily_words")
