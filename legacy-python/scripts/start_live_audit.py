"""Create one explicit real audit; the normal worker does the work."""

from pathlib import Path

from sqlalchemy import select

from app.db import User, session_factory
from app.jobs import create_audit

with session_factory().begin() as db:
    owner = db.scalar(select(User).where(User.email == "owner@signal.local"))
    audit = create_audit(
        db,
        owner.id,
        "plausible-live-verification-v1",
        {"url": "https://plausible.io/", "exclusions": ["/login", "/register", "/docs", "/blog"]},
    )
    Path("D:/Codex-temp/ai-marketing/live-audit-id.txt").write_text(audit.id)
    print("Created real audit", audit.id)
