from datetime import UTC, datetime
from functools import lru_cache
from uuid import uuid4

from sqlalchemy import (
    JSON,
    Boolean,
    DateTime,
    ForeignKey,
    Index,
    Integer,
    String,
    UniqueConstraint,
    create_engine,
)
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, sessionmaker

from app.config import settings


def now():
    return datetime.now(UTC)


def uid():
    return str(uuid4())


class Base(DeclarativeBase):
    pass


class User(Base):
    __tablename__ = "users"
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=uid)
    email: Mapped[str] = mapped_column(String(254), unique=True)
    password_hash: Mapped[str] = mapped_column(String)
    role: Mapped[str] = mapped_column(String(10), default="member")


class Session(Base):
    __tablename__ = "sessions"
    token_hash: Mapped[str] = mapped_column(String(64), primary_key=True)
    user_id: Mapped[str | None] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    csrf: Mapped[str] = mapped_column(String(64))
    expires: Mapped[datetime] = mapped_column(DateTime(timezone=True), index=True)


class Audit(Base):
    __tablename__ = "audits"
    __table_args__ = (
        UniqueConstraint("owner_id", "idempotency_key"),
        Index("audit_history", "owner_id", "created"),
    )
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=uid)
    owner_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    idempotency_key: Mapped[str] = mapped_column(String(100))
    request_hash: Mapped[str] = mapped_column(String(64))
    url: Mapped[str] = mapped_column(String(2048))
    options: Mapped[dict] = mapped_column(JSON, default=dict)
    created: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)
    updated: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)
    status: Mapped[str] = mapped_column(String(20), default="queued")
    phase: Mapped[str] = mapped_column(String(100), default="Waiting for a worker")
    cancel_requested: Mapped[bool] = mapped_column(Boolean, default=False)
    report: Mapped[dict] = mapped_column(JSON, default=dict)
    recommendations: Mapped[dict] = mapped_column(
        JSON, default=lambda: {"status": "not_configured", "actions": []}
    )


class Job(Base):
    __tablename__ = "jobs"
    __table_args__ = (
        UniqueConstraint("audit_id", "kind"),
        Index("queue_claim", "status", "lease_until", "created"),
    )
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=uid)
    audit_id: Mapped[str] = mapped_column(ForeignKey("audits.id", ondelete="CASCADE"))
    kind: Mapped[str] = mapped_column(String(20), default="audit")
    status: Mapped[str] = mapped_column(String(20), default="queued")
    token: Mapped[str | None] = mapped_column(String(36))
    lease_until: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    created: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)
    attempts: Mapped[int] = mapped_column(Integer, default=0)


class Control(Base):
    __tablename__ = "controls"
    name: Mapped[str] = mapped_column(String(150), primary_key=True)
    data: Mapped[dict] = mapped_column(JSON, default=dict)


class ModelCall(Base):
    __tablename__ = "model_calls"
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=uid)
    scope: Mapped[str] = mapped_column(String(100), index=True)
    cache_key: Mapped[str] = mapped_column(String(64), index=True)
    created: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now, index=True)
    finished: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    state: Mapped[str] = mapped_column(String(30), default="reserved")
    reserved_input: Mapped[int] = mapped_column(Integer)
    reserved_total: Mapped[int] = mapped_column(Integer)
    usage: Mapped[dict | None] = mapped_column(JSON)


class RecommendationCache(Base):
    __tablename__ = "recommendation_cache"
    key: Mapped[str] = mapped_column(String(64), primary_key=True)
    result: Mapped[dict | None] = mapped_column(JSON)
    expires: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    call_id: Mapped[str | None] = mapped_column(String(36))


@lru_cache
def engine():
    return create_engine(
        settings().database_url,
        pool_size=5,
        max_overflow=2,
        pool_pre_ping=True,
        connect_args={"connect_timeout": 5},
    )


def session_factory():
    return sessionmaker(engine(), expire_on_commit=False)
