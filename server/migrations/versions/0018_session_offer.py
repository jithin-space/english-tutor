"""the offer Lily made in a session's greeting

Revision ID: 0018
Revises: 0017
Create Date: 2026-12-23 11:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0018"
down_revision: str | Sequence[str] | None = "0017"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None

COLUMNS = (
    ("offer_ref", 20),
    ("offer_type", 20),
    ("offer_title", 100),
    ("offer_topic", 100),
    ("offer_state", 10),
)


def upgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        for name, size in COLUMNS:
            batch.add_column(sa.Column(name, sa.String(size), nullable=True))


def downgrade() -> None:
    with op.batch_alter_table("sessions") as batch:
        for name, _ in reversed(COLUMNS):
            batch.drop_column(name)
