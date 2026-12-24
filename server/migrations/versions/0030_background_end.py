"""Ending a session in the background: the summary status and the saved answer (issue 291).

Revision ID: 0030
Revises: 0029
"""

import sqlalchemy as sa
from alembic import op

revision = "0030"
down_revision = "0029"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.add_column(sa.Column("summary_status", sa.String(10), nullable=True))
        batch.add_column(sa.Column("end_result_json", sa.Text(), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.drop_column("end_result_json")
        batch.drop_column("summary_status")
