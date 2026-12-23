"""the learner's own plan focus stays until they change it

Revision ID: 0019
Revises: 0018
Create Date: 2026-12-23 13:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0019"
down_revision: str | Sequence[str] | None = "0018"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    with op.batch_alter_table("learning_plans") as batch:
        batch.add_column(
            sa.Column("focus_pinned", sa.Boolean(), nullable=False, server_default=sa.false())
        )


def downgrade() -> None:
    with op.batch_alter_table("learning_plans") as batch:
        batch.drop_column("focus_pinned")
