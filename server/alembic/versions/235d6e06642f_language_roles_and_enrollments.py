"""language roles and enrollments

Revision ID: 235d6e06642f
Revises: f446c1669e11
Create Date: 2026-11-25 19:38:40.088392

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '235d6e06642f'
down_revision: Union[str, Sequence[str], None] = 'f446c1669e11'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Language roles on profiles and per-course enrollments (WP1)."""
    op.create_table(
        "enrollment",
        sa.Column("profile_id", sa.Uuid(), nullable=False),
        sa.Column("course_id", sa.String(length=32), nullable=False),
        sa.Column("explain_lang", sa.String(length=16), nullable=False),
        sa.Column("start_level", sa.Integer(), nullable=False),
        sa.Column("placement_cefr", sa.String(length=8), nullable=True),
        sa.Column("active", sa.Boolean(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(["profile_id"], ["profile.id"], ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("profile_id", "course_id"),
    )
    # Batch mode works on PostgreSQL (plain ALTER) and SQLite (table copy).
    with op.batch_alter_table("profile") as batch:
        batch.add_column(sa.Column("translation_lang", sa.String(length=16), nullable=True))
        batch.add_column(sa.Column("pronunciation_lang", sa.String(length=16), nullable=True))
        batch.alter_column("native_lang", existing_type=sa.VARCHAR(length=8), type_=sa.String(length=16),
                           existing_nullable=False)
        batch.alter_column("ui_lang", existing_type=sa.VARCHAR(length=8), type_=sa.String(length=16),
                           existing_nullable=False)


def downgrade() -> None:
    with op.batch_alter_table("profile") as batch:
        batch.alter_column("ui_lang", existing_type=sa.String(length=16), type_=sa.VARCHAR(length=8),
                           existing_nullable=False)
        batch.alter_column("native_lang", existing_type=sa.String(length=16), type_=sa.VARCHAR(length=8),
                           existing_nullable=False)
        batch.drop_column("pronunciation_lang")
        batch.drop_column("translation_lang")
    op.drop_table("enrollment")
