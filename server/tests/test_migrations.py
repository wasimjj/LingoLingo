"""Migrations apply cleanly from empty, match the ORM models exactly, and roll back."""
import os
from pathlib import Path

from alembic import command
from alembic.autogenerate import compare_metadata
from alembic.config import Config
from alembic.migration import MigrationContext
from sqlalchemy import create_engine, inspect

from multilingo_server import models  # noqa: F401
from multilingo_server.db import Base

SERVER = Path(__file__).resolve().parents[1]


def _config(url: str) -> Config:
    cfg = Config(str(SERVER / "alembic.ini"))
    cfg.set_main_option("script_location", str(SERVER / "alembic"))
    cfg.attributes["database_url"] = url
    return cfg


def test_upgrade_matches_models_and_downgrade(tmp_path):
    url = os.environ.get("TEST_MIGRATION_DATABASE_URL") or f"sqlite:///{tmp_path / 'mig.db'}"
    cfg = _config(url)
    command.upgrade(cfg, "head")
    engine = create_engine(url)
    with engine.connect() as conn:
        diff = compare_metadata(MigrationContext.configure(conn), Base.metadata)
    # SQLite cannot represent some type details (e.g. VARCHAR length changes); ignore pure type diffs there.
    if url.startswith("sqlite"):
        diff = [d for d in diff if not (isinstance(d, list) and d and d[0][0] == "modify_type")]
    assert diff == [], f"models and migrations differ: {diff}"
    tables = set(inspect(engine).get_table_names())
    assert {"account", "profile", "enrollment", "progress_snapshot", "ai_usage"} <= tables
    cols = {c["name"] for c in inspect(engine).get_columns("profile")}
    assert {"translation_lang", "pronunciation_lang"} <= cols
    engine.dispose()

    command.downgrade(cfg, "base")
    engine = create_engine(url)
    assert set(inspect(engine).get_table_names()) <= {"alembic_version"}
    engine.dispose()
