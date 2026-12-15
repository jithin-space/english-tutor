"""turn id and app-measured first sound on turn metrics

Revision ID: 0010
Revises: 0009
Create Date: 2026-12-13 18:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0010"
down_revision: str | Sequence[str] | None = "0009"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    with op.batch_alter_table("turn_metrics") as batch:
        batch.add_column(sa.Column("turn_id", sa.Integer(), nullable=True))
        batch.add_column(sa.Column("first_sound_ms", sa.Integer(), nullable=True))
        batch.create_index("ix_turn_metrics_turn_id", ["turn_id"])


def downgrade() -> None:
    with op.batch_alter_table("turn_metrics") as batch:
        batch.drop_index("ix_turn_metrics_turn_id")
        batch.drop_column("first_sound_ms")
        batch.drop_column("turn_id")
