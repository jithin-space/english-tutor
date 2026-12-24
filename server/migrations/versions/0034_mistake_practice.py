"""Practice of a repeated mistake: the state in the talk and the results per pattern (#202).

Revision ID: 0034
Revises: 0033
"""

import sqlalchemy as sa
from alembic import op

revision = "0034"
down_revision = "0033"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        batch.add_column(sa.Column("practice_json", sa.Text(), nullable=True))
    op.create_table(
        "practice_results",
        sa.Column("user_id", sa.Integer(), sa.ForeignKey("users.id"), primary_key=True),
        sa.Column("pattern", sa.String(64), primary_key=True),
        sa.Column("right_first", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("right_second", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("missed", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("updated_at", sa.DateTime(), nullable=False),
    )


def downgrade() -> None:
    op.drop_table("practice_results")
    with op.batch_alter_table("sessions") as batch:
        batch.drop_column("practice_json")
