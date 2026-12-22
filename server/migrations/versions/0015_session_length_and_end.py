"""session length chosen at the start, and the goodbye flag on a tutor turn

Revision ID: 0015
Revises: 0014
Create Date: 2026-12-22 18:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0015"
down_revision: str | Sequence[str] | None = "0014"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.add_column(sa.Column("target_minutes", sa.Integer(), nullable=True))
    with op.batch_alter_table("turns") as batch:
        batch.add_column(
            sa.Column("end_session", sa.Boolean(), nullable=False, server_default=sa.false())
        )


def downgrade() -> None:
    with op.batch_alter_table("turns") as batch:
        batch.drop_column("end_session")
    with op.batch_alter_table("sessions") as batch:
        batch.drop_column("target_minutes")
