"""Create a local review account and a clearly labeled fixture report for visual QA."""

import json
import secrets
from pathlib import Path

from sqlalchemy import select

from app.auth import passwords
from app.db import User, session_factory
from app.extract import extract
from app.jobs import create_audit
from app.metrics import build_report

with session_factory().begin() as db:
    user = db.scalar(select(User).where(User.email == "owner@signal.local"))
    if not user:
        password = secrets.token_urlsafe(20)
        user = User(
            email="owner@signal.local", role="admin", password_hash=passwords.hash(password)
        )
        db.add(user)
        db.flush()
        Path("D:/Codex-temp/ai-marketing/local-access.json").write_text(
            json.dumps({"email": user.email, "password": password}), encoding="utf-8"
        )
    audit = create_audit(
        db, user.id, "visual-fixture-review", {"url": "https://example.com/", "exclusions": []}
    )
    p = extract(
        audit.url,
        b'<title>A short title</title><meta name="description" content="Short description"><h1>Understand your website</h1><img src="/image.png"><link rel="canonical" href="/">',
        {},
    )
    p.update(intended=True, crawl_allowed=True, googlebot_crawl_allowed=True)
    audit.report = build_report(
        {audit.url: p},
        {},
        {audit.url: {"status": 200, "noindex": False}},
        {},
        {"files": [], "listed_urls": []},
        [
            {
                "url": audit.url,
                "lcp_ms": None,
                "cls": None,
                "error": "Fixture: browser unavailable",
                "runs": 0,
            }
        ],
        stats={"duration_seconds": 1, "requests": 1},
    )
    audit.report["scope"]["limitations"].append(
        "THIS IS A CONTROLLED TEST FIXTURE, NOT A LIVE WEBSITE AUDIT"
    )
    audit.status, audit.phase = "partial", "Controlled fixture for interface review"
    from app.db import Job

    job = db.scalar(select(Job).where(Job.audit_id == audit.id))
    job.status = "completed"
    print("Fixture report:", audit.id)
