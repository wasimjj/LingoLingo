"""Relational schema for Milestone 1: accounts, profiles, consent, sync and AI usage.

Content tables (levels, vocabulary, scenarios) arrive in Milestone 2. See docs/DATABASE_DESIGN.md.
"""
from __future__ import annotations

import uuid
from datetime import datetime, timezone

from sqlalchemy import (
    BigInteger, Boolean, DateTime, ForeignKey, Index, Integer, String, UniqueConstraint, Uuid,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from .db import Base, JsonType


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


class Account(Base):
    __tablename__ = "account"
    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    email: Mapped[str] = mapped_column(String(320), unique=True, index=True)
    password_hash: Mapped[str] = mapped_column(String(255))
    google_sub: Mapped[str | None] = mapped_column(String(255), unique=True, nullable=True)  # Google's id for the person
    role: Mapped[str] = mapped_column(String(16), default="user")
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    deleted_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    profiles: Mapped[list[Profile]] = relationship(back_populates="account", cascade="all, delete-orphan")


class Profile(Base):
    __tablename__ = "profile"
    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    account_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("account.id", ondelete="CASCADE"), index=True)
    display_name: Mapped[str] = mapped_column(String(60))
    kind: Mapped[str] = mapped_column(String(8), default="adult")  # adult | child
    # Language roles are independent (see docs/TECHNICAL_ARCHITECTURE.md §8). Codes are BCP 47 from
    # content/languages.yaml. NULL translation/pronunciation language means "same as native".
    native_lang: Mapped[str] = mapped_column(String(16), default="en")
    ui_lang: Mapped[str] = mapped_column(String(16), default="en")
    translation_lang: Mapped[str | None] = mapped_column(String(16), nullable=True)
    pronunciation_lang: Mapped[str | None] = mapped_column(String(16), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    account: Mapped[Account] = relationship(back_populates="profiles")
    enrollments: Mapped[list[Enrollment]] = relationship(back_populates="profile", cascade="all, delete-orphan")


class Enrollment(Base):
    """A profile learning one course (= one learning language), explained in a chosen language."""
    __tablename__ = "enrollment"
    profile_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("profile.id", ondelete="CASCADE"), primary_key=True)
    course_id: Mapped[str] = mapped_column(String(32), primary_key=True)
    explain_lang: Mapped[str] = mapped_column(String(16))
    start_level: Mapped[int] = mapped_column(Integer, default=1)
    placement_cefr: Mapped[str | None] = mapped_column(String(8), nullable=True)
    active: Mapped[bool] = mapped_column(Boolean, default=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, onupdate=utcnow)
    profile: Mapped[Profile] = relationship(back_populates="enrollments")


class Consent(Base):
    __tablename__ = "consent"
    profile_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("profile.id", ondelete="CASCADE"), primary_key=True)
    kind: Mapped[str] = mapped_column(String(32), primary_key=True)  # voice_scoring | voice_retention | analytics | ai_chat
    granted: Mapped[bool] = mapped_column(Boolean)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, onupdate=utcnow)


class RefreshToken(Base):
    __tablename__ = "refresh_token"
    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    account_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("account.id", ondelete="CASCADE"), index=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    family_id: Mapped[uuid.UUID] = mapped_column(Uuid, index=True)  # rotation chain; reuse revokes the family
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    revoked_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)


class ProgressSnapshot(Base):
    """Milestone-1 sync: one versioned progress document per profile (see docs/DATABASE_DESIGN.md §4)."""
    __tablename__ = "progress_snapshot"
    profile_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("profile.id", ondelete="CASCADE"), primary_key=True)
    version: Mapped[int] = mapped_column(Integer, default=0)
    schema: Mapped[str] = mapped_column(String(32))
    data: Mapped[dict] = mapped_column(JsonType)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)


class ProgressRecord(Base):
    """Granular, mergeable progress (M2). One row per (profile, kind, key).

    Conflict rule: the change with the later client timestamp wins (last-writer-wins per record);
    deletions are kept as tombstones so they propagate instead of being resurrected. Append-only kinds
    (e.g. XP events) use unique keys, so they never conflict. `seq` orders changes for incremental pulls.
    """
    __tablename__ = "progress_record"
    profile_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("profile.id", ondelete="CASCADE"), primary_key=True)
    kind: Mapped[str] = mapped_column(String(32), primary_key=True)
    key: Mapped[str] = mapped_column(String(160), primary_key=True)
    data: Mapped[dict] = mapped_column(JsonType)
    deleted: Mapped[bool] = mapped_column(Boolean, default=False)
    client_ts: Mapped[int] = mapped_column(BigInteger)          # ms since epoch, from the device that wrote it
    seq: Mapped[int] = mapped_column(BigInteger)                 # server order, for "changes since"
    __table_args__ = (Index("ix_progress_record_profile_seq", "profile_id", "seq"),)


class SyncCounter(Base):
    """Monotonic per-profile change counter used to assign ProgressRecord.seq."""
    __tablename__ = "sync_counter"
    profile_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("profile.id", ondelete="CASCADE"), primary_key=True)
    value: Mapped[int] = mapped_column(BigInteger, default=0)


class AiUsage(Base):
    __tablename__ = "ai_usage"
    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    account_id: Mapped[uuid.UUID | None] = mapped_column(ForeignKey("account.id", ondelete="SET NULL"), nullable=True)
    at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    provider: Mapped[str] = mapped_column(String(32))
    model: Mapped[str] = mapped_column(String(128))
    purpose: Mapped[str] = mapped_column(String(32))
    input_tokens: Mapped[int] = mapped_column(Integer, default=0)
    cached_input_tokens: Mapped[int] = mapped_column(Integer, default=0)
    output_tokens: Mapped[int] = mapped_column(Integer, default=0)
    latency_ms: Mapped[int] = mapped_column(Integer, default=0)
    ok: Mapped[bool] = mapped_column(Boolean, default=True)
    __table_args__ = (Index("ix_ai_usage_account_at", "account_id", "at"),)


class ContentPackRecord(Base):
    __tablename__ = "content_pack"
    id: Mapped[str] = mapped_column(String(64), primary_key=True)  # e.g. fr-stage01
    course_id: Mapped[str] = mapped_column(String(16))
    version: Mapped[int] = mapped_column(Integer)
    sha256: Mapped[str] = mapped_column(String(64))
    size_bytes: Mapped[int] = mapped_column(Integer)
    published_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    __table_args__ = (UniqueConstraint("course_id", "id"),)
