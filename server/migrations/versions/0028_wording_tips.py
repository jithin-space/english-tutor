"""Wording tips: notes, tip state and the on/off setting (issue 265).

Revision ID: 0028
Revises: 0027
"""

import sqlalchemy as sa
from alembic import op

revision = "0028"
down_revision = "0027"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("user_profiles") as batch:
        batch.add_column(
            sa.Column("wording_tips", sa.Boolean(), nullable=False, server_default=sa.true())
        )
    op.create_table(
        "tone_notes",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), nullable=False),
        sa.Column("session_id", sa.String(32), nullable=False),
        sa.Column("kind", sa.String(30), nullable=False),
        sa.Column("example", sa.String(100), nullable=False),
        sa.Column("better", sa.String(100), nullable=False),
        sa.Column("created_at", sa.DateTime(), nullable=False),
    )
    op.create_index("ix_tone_notes_user_id", "tone_notes", ["user_id"])
    op.create_index("ix_tone_notes_session_id", "tone_notes", ["session_id"])
    op.create_table(
        "tone_tips",
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), primary_key=True),
        sa.Column("kind", sa.String(30), primary_key=True),
        sa.Column("shown_at", sa.DateTime()),
        sa.Column("dismissed_at", sa.DateTime()),
    )


def downgrade() -> None:
    op.drop_table("tone_tips")
    op.drop_index("ix_tone_notes_session_id", "tone_notes")
    op.drop_index("ix_tone_notes_user_id", "tone_notes")
    op.drop_table("tone_notes")
    with op.batch_alter_table("user_profiles") as batch:
        batch.drop_column("wording_tips")
