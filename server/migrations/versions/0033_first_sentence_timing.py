"""Store the split of the first sound: Claude until the first sentence, and the voice for it.

Revision ID: 0033
Revises: 0032
"""

import sqlalchemy as sa
from alembic import op

revision = "0033"
down_revision = "0032"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("turn_metrics") as batch:
        batch.add_column(sa.Column("first_sentence_ms", sa.Integer(), nullable=True))
        batch.add_column(sa.Column("first_sentence_tts_ms", sa.Integer(), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("turn_metrics") as batch:
        batch.drop_column("first_sentence_tts_ms")
        batch.drop_column("first_sentence_ms")
