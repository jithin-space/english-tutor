"""Which talk a mistake's quoted example came from, so deleting the talk can clear it.

Revision ID: 0035
Revises: 0034
"""

import sqlalchemy as sa
from alembic import op

revision = "0035"
down_revision = "0034"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("error_log") as batch:
        batch.add_column(sa.Column("last_session_id", sa.String(32), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("error_log") as batch:
        batch.drop_column("last_session_id")
