"""error name on turn metrics

Revision ID: 0008
Revises: 0007
Create Date: 2026-12-13 16:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0008"
down_revision: str | Sequence[str] | None = "0007"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column("turn_metrics", sa.Column("error_name", sa.String(length=32), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("turn_metrics") as batch:
        batch.drop_column("error_name")
