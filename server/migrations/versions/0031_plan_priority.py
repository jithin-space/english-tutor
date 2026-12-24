"""Lily sets the priority per learner: which skill area leads, and why (issue 253).

Revision ID: 0031
Revises: 0030
"""

import sqlalchemy as sa
from alembic import op

revision = "0031"
down_revision = "0030"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("learning_plans") as batch:
        batch.add_column(sa.Column("priority_json", sa.Text(), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("learning_plans") as batch:
        batch.drop_column("priority_json")
