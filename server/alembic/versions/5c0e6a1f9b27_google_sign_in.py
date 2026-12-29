"""google sign-in

Revision ID: 5c0e6a1f9b27
Revises: 93dd616236c8
Create Date: 2026-12-27 13:30:00

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa

revision: str = '5c0e6a1f9b27'
down_revision: Union[str, Sequence[str], None] = '93dd616236c8'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    with op.batch_alter_table('account') as t:
        t.add_column(sa.Column('google_sub', sa.String(length=255), nullable=True))
        t.create_unique_constraint('uq_account_google_sub', ['google_sub'])


def downgrade() -> None:
    with op.batch_alter_table('account') as t:
        t.drop_constraint('uq_account_google_sub', type_='unique')
        t.drop_column('google_sub')
