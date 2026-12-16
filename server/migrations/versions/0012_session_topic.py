"""the topic the learner chose for a session

Revision ID: 0012
Revises: 0011
Create Date: 2026-12-15 15:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0012"
down_revision: str | Sequence[str] | None = "0011"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.add_column(sa.Column("topic", sa.String(length=100), nullable=True))
        batch.add_column(
            sa.Column(
                "topic_mode", sa.String(length=12), nullable=False, server_default="tutor_pick"
            )
        )


def downgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.drop_column("topic_mode")
        batch.drop_column("topic")
