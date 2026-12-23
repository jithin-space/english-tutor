"""age group and the welcome-done marker on the learner profile

Revision ID: 0014
Revises: 0013
Create Date: 2026-12-22 17:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0014"
down_revision: str | Sequence[str] | None = "0013"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    # Both stay empty for people who already exist. An empty welcomed_at means the app shows the
    # welcome flow once, so an existing install sees it once after the update (wanted: the owner
    # tests that flow). It is not backfilled.
    with op.batch_alter_table("user_profiles") as batch:
        batch.add_column(sa.Column("age_group", sa.String(length=20), nullable=True))
        batch.add_column(sa.Column("welcomed_at", sa.DateTime(), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("user_profiles") as batch:
        batch.drop_column("welcomed_at")
        batch.drop_column("age_group")
