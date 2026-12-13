"""idempotency key on learner turns

Revision ID: 0006
Revises: 0005
Create Date: 2026-12-13 14:00:00.000000

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

# revision identifiers, used by Alembic.
revision: str = "0006"
down_revision: str | Sequence[str] | None = "0005"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    # A plain ADD COLUMN and a new index: no table rebuild. NULLs never collide, so the
    # turns saved before this change (and turns sent without a key) are unaffected.
    op.add_column("turns", sa.Column("idempotency_key", sa.String(length=64), nullable=True))
    op.create_index(
        "ux_turns_session_idempotency_key",
        "turns",
        ["session_id", "idempotency_key"],
        unique=True,
    )


def downgrade() -> None:
    op.drop_index("ux_turns_session_idempotency_key", table_name="turns")
    with op.batch_alter_table("turns") as batch:
        batch.drop_column("idempotency_key")
