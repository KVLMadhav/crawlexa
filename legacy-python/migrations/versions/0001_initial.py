"""Initial durable application schema."""

from alembic import op
from sqlalchemy import (
    Boolean,
    Column,
    DateTime,
    ForeignKey,
    Integer,
    JSON,
    String,
    UniqueConstraint,
)

revision = "0001"
down_revision = None


def upgrade():
    op.create_table(
        "users",
        Column("id", String(36), primary_key=True),
        Column("email", String(254), unique=True, nullable=False),
        Column("password_hash", String, nullable=False),
        Column("role", String(10), nullable=False),
    )
    op.create_table(
        "sessions",
        Column("token_hash", String(64), primary_key=True),
        Column("user_id", String(36), ForeignKey("users.id", ondelete="CASCADE")),
        Column("csrf", String(64), nullable=False),
        Column("expires", DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_sessions_expires", "sessions", ["expires"])
    op.create_table(
        "audits",
        Column("id", String(36), primary_key=True),
        Column("owner_id", String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        Column("idempotency_key", String(100), nullable=False),
        Column("request_hash", String(64), nullable=False),
        Column("url", String(2048), nullable=False),
        Column("options", JSON, nullable=False),
        Column("created", DateTime(timezone=True), nullable=False),
        Column("updated", DateTime(timezone=True), nullable=False),
        Column("status", String(20), nullable=False),
        Column("phase", String(100), nullable=False),
        Column("cancel_requested", Boolean, nullable=False),
        Column("report", JSON, nullable=False),
        Column("recommendations", JSON, nullable=False),
        UniqueConstraint("owner_id", "idempotency_key"),
    )
    op.create_index("audit_history", "audits", ["owner_id", "created"])
    op.create_table(
        "jobs",
        Column("id", String(36), primary_key=True),
        Column("audit_id", String(36), ForeignKey("audits.id", ondelete="CASCADE"), nullable=False),
        Column("kind", String(20), nullable=False),
        Column("status", String(20), nullable=False),
        Column("token", String(36)),
        Column("lease_until", DateTime(timezone=True)),
        Column("created", DateTime(timezone=True), nullable=False),
        Column("attempts", Integer, nullable=False),
        UniqueConstraint("audit_id", "kind"),
    )
    op.create_index("queue_claim", "jobs", ["status", "lease_until", "created"])
    op.create_table(
        "controls",
        Column("name", String(150), primary_key=True),
        Column("data", JSON, nullable=False),
    )
    op.create_table(
        "model_calls",
        Column("id", String(36), primary_key=True),
        Column("scope", String(100), nullable=False),
        Column("cache_key", String(64), nullable=False),
        Column("created", DateTime(timezone=True), nullable=False),
        Column("finished", DateTime(timezone=True)),
        Column("state", String(30), nullable=False),
        Column("reserved_input", Integer, nullable=False),
        Column("reserved_total", Integer, nullable=False),
        Column("usage", JSON),
    )
    for col in ("scope", "cache_key", "created"):
        op.create_index(f"ix_model_calls_{col}", "model_calls", [col])
    op.create_table(
        "recommendation_cache",
        Column("key", String(64), primary_key=True),
        Column("result", JSON),
        Column("expires", DateTime(timezone=True), nullable=False),
        Column("call_id", String(36)),
    )


def downgrade():
    for name in (
        "recommendation_cache",
        "model_calls",
        "controls",
        "jobs",
        "audits",
        "sessions",
        "users",
    ):
        op.drop_table(name)
