import hashlib
import json
from datetime import timedelta

from sqlalchemy import func, or_, select, text, update

from app.config import settings
from app.db import Audit, Job, now, session_factory, uid


class Conflict(ValueError):
    pass


class Overloaded(ValueError):
    pass


class LostLease(Exception):
    pass


class Cancelled(Exception):
    pass


def capacity_lock(db):
    db.execute(text("SELECT pg_advisory_xact_lock(9483721)"))


def create_audit(db, owner: str, key: str, request: dict):
    digest = hashlib.sha256(json.dumps(request, sort_keys=True).encode()).hexdigest()
    capacity_lock(db)
    existing = db.scalar(select(Audit).where(Audit.owner_id == owner, Audit.idempotency_key == key))
    if existing:
        if existing.request_hash != digest:
            raise Conflict(
                "That submission key belongs to a different request. Start a fresh audit."
            )
        return existing
    queued = db.scalar(select(func.count()).select_from(Job).where(Job.status == "queued")) or 0
    if queued >= settings().max_queued_jobs:
        raise Overloaded("The audit queue is full. Please try again shortly.")
    recent = (
        db.scalar(
            select(func.count())
            .select_from(Audit)
            .where(Audit.owner_id == owner, Audit.created > now() - timedelta(minutes=1))
        )
        or 0
    )
    if recent >= 3:
        raise Overloaded(
            "You have started three audits this minute. Please wait before starting another."
        )
    audit = Audit(
        owner_id=owner,
        idempotency_key=key,
        request_hash=digest,
        url=request["url"],
        options=request,
    )
    db.add(audit)
    db.flush()
    db.add(Job(audit_id=audit.id))
    db.flush()
    return audit


def claim():
    with session_factory().begin() as db:
        capacity_lock(db)
        active = (
            db.scalar(
                select(func.count())
                .select_from(Job)
                .where(Job.status == "running", Job.lease_until > now())
            )
            or 0
        )
        if active >= settings().max_active_audits:
            return None
        job = db.scalar(
            select(Job)
            .where(
                or_(Job.status == "queued", (Job.status == "running") & (Job.lease_until < now()))
            )
            .order_by(Job.created)
            .with_for_update(skip_locked=True)
            .limit(1)
        )
        if not job:
            return None
        if job.attempts >= 3:
            job.status = "failed"
            audit = db.get(Audit, job.audit_id)
            if job.kind == "audit":
                audit.status = "partial" if audit.report else "failed"
                audit.phase = "Worker recovery limit reached; available evidence is preserved"
            else:
                audit.recommendations = {"status": "uncertain", "actions": []}
            return None
        job.status, job.token = "running", uid()
        job.lease_until = now() + timedelta(seconds=45)
        job.attempts += 1
        return {"id": job.id, "audit_id": job.audit_id, "token": job.token, "kind": job.kind}


def checkpoint(
    claimed: dict,
    phase: str | None = None,
    report: dict | None = None,
    *,
    finish: str | None = None,
    recommendations: dict | None = None,
):
    with session_factory().begin() as db:
        job = db.scalar(select(Job).where(Job.id == claimed["id"]).with_for_update())
        if (
            not job
            or job.token != claimed["token"]
            or job.status != "running"
            or job.lease_until < now()
        ):
            raise LostLease()
        audit = db.get(Audit, job.audit_id)
        if audit.cancel_requested and not finish:
            raise Cancelled()
        job.lease_until = now() + timedelta(seconds=45)
        audit.updated = now()
        if phase:
            audit.phase = phase
        if report is not None:
            if job.attempts > 1 and audit.report.get("scope", {}).get(
                "parsed_pages", 0
            ) > report.get("scope", {}).get("parsed_pages", 0):
                report = {
                    **audit.report,
                    "scope": {
                        **audit.report.get("scope", {}),
                        "recovery": "Earlier measurements retained while replacement worker recovers",
                    },
                }
                for key in ("core", "extended"):
                    if key in report:
                        report[key] = {**report[key], "provisional": True}
            audit.report = report
        if recommendations is not None:
            audit.recommendations = recommendations
        if finish:
            if audit.cancel_requested and finish in {"completed", "partial"}:
                finish = "cancelled"
            job.status = finish
            if job.kind == "audit":
                audit.status = finish
        elif job.kind == "audit":
            audit.status = "running"


def enqueue_recommendations(db, audit):
    capacity_lock(db)
    job = db.scalar(select(Job).where(Job.audit_id == audit.id, Job.kind == "recommendations"))
    if job and job.status in {"queued", "running"}:
        return
    if not audit.report.get("groups"):
        raise Conflict("Wait for measured findings before requesting advice.")
    if audit.status in {"queued", "running"}:
        raise Conflict("Wait for measurement to finish before requesting advice.")
    audit.cancel_requested = False
    if job:
        job.status, job.attempts = "queued", 0
    else:
        if (
            db.scalar(select(func.count()).select_from(Job).where(Job.status == "queued")) or 0
        ) >= settings().max_queued_jobs:
            raise Overloaded("The queue is full. Try again shortly.")
        db.add(Job(audit_id=audit.id, kind="recommendations"))
    audit.recommendations = {"status": "queued", "actions": []}


def cancel(db, audit):
    audit.cancel_requested = True
    if audit.status == "queued":
        audit.status, audit.phase = "cancelled", "Cancelled before the audit started"
    db.execute(
        update(Job)
        .where(Job.audit_id == audit.id, Job.status == "queued")
        .values(status="cancelled")
    )
