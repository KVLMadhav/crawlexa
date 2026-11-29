from concurrent.futures import ThreadPoolExecutor
from datetime import timedelta

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import func, select

from app.auth import new_session, passwords
from app.db import Audit, Job, User, now, session_factory
from app.jobs import Cancelled, Conflict, LostLease, cancel, checkpoint, claim, create_audit
from app.main import app

pytestmark = pytest.mark.postgres


def user(db, email="owner@example.test", role="member"):
    obj = User(email=email, role=role, password_hash=passwords.hash("test-password-only"))
    db.add(obj)
    db.flush()
    return obj


def submission(owner, key, url="https://example.com/"):
    with session_factory().begin() as db:
        return create_audit(db, owner, key, {"url": url, "exclusions": []}).id


def test_simultaneous_idempotency_body_conflict_and_distinct_intent(pg):
    with session_factory().begin() as db:
        owner = user(db).id
    with ThreadPoolExecutor(max_workers=6) as executor:
        ids = list(executor.map(lambda _: submission(owner, "same-intended-request"), range(6)))
    assert len(set(ids)) == 1
    with pytest.raises(Conflict):
        submission(owner, "same-intended-request", "https://example.com/another")
    assert submission(owner, "explicit-fresh-request") != ids[0]
    with session_factory()() as db:
        assert db.scalar(select(func.count()).select_from(Audit)) == 2
        assert db.scalar(select(func.count()).select_from(Job)) == 2


def test_workers_claim_different_jobs_global_capacity_and_fence(pg):
    with session_factory().begin() as db:
        owner = user(db).id
    submission(owner, "request-one")
    submission(owner, "request-two")
    submission(owner, "request-three")
    with ThreadPoolExecutor(max_workers=3) as executor:
        claimed = list(executor.map(lambda _: claim(), range(3)))
    live = [c for c in claimed if c]
    assert len(live) == 2 and live[0]["id"] != live[1]["id"]
    old = live[0]
    with session_factory().begin() as db:
        db.get(Job, old["id"]).lease_until = now() - timedelta(seconds=1)
    recovered = claim()
    assert recovered["id"] == old["id"] and recovered["token"] != old["token"]
    with pytest.raises(LostLease):
        checkpoint(old, report={"corrupted": True})
    checkpoint(recovered, report={"valid": True}, finish="partial")
    with session_factory()() as db:
        assert db.get(Audit, old["audit_id"]).report == {"valid": True}


def test_skip_locked_does_not_claim_held_row(pg):
    with session_factory().begin() as db:
        owner = user(db).id
    first = submission(owner, "first-request")
    second = submission(owner, "second-request")
    with session_factory().begin() as locked:
        locked.scalar(select(Job).where(Job.audit_id == first).with_for_update())
        claimed = claim()
        assert claimed["audit_id"] == second


def test_cancel_and_idempotent_checkpoint_preserve_evidence(pg):
    with session_factory().begin() as db:
        owner = user(db).id
    audit_id = submission(owner, "cancel-request")
    work = claim()
    checkpoint(work, report={"measurements": ["one"]})
    checkpoint(work, report={"measurements": ["one"]})
    with session_factory().begin() as db:
        cancel(db, db.get(Audit, audit_id))
    with pytest.raises(Cancelled):
        checkpoint(work)
    checkpoint(work, finish="cancelled")
    with session_factory()() as db:
        assert db.get(Audit, audit_id).report == {"measurements": ["one"]}


def authenticated_client(db, owner):
    token, csrf = new_session(db, owner)
    client = TestClient(app)
    client.cookies.set("signal_session", token)
    client.headers.update({"Origin": "http://localhost:8095", "X-CSRF-Token": csrf})
    return client


def test_api_ownership_csrf_errors_exports_and_no_llm_on_view(pg, monkeypatch):
    with session_factory().begin() as db:
        owner = user(db).id
        other = user(db, "other@example.test").id
        client = authenticated_client(db, owner)
        stranger = authenticated_client(db, other)
    monkeypatch.setattr(
        "app.ai.recommend", lambda *args: pytest.fail("Report views must not generate")
    )
    created = client.post(
        "/api/v1/audits",
        json={"url": "https://example.com/"},
        headers={"Idempotency-Key": "api-request-one"},
    )
    assert created.status_code == 202, created.text
    audit_id = created.json()["id"]
    assert client.get(f"/api/v1/audits/{audit_id}").status_code == 200
    assert stranger.get(f"/api/v1/audits/{audit_id}").status_code == 404
    assert stranger.get(f"/api/v1/audits/{audit_id}/export").status_code == 404
    assert stranger.post(f"/api/v1/audits/{audit_id}/cancel").status_code == 404
    response = client.post(f"/api/v1/audits/{audit_id}/cancel", headers={"X-CSRF-Token": "wrong"})
    assert response.status_code == 403
    invalid = client.post(
        "/api/v1/audits",
        json={"url": "http://127.0.0.1"},
        headers={"Idempotency-Key": "api-bad-request"},
    )
    assert invalid.status_code == 422 and invalid.json()["error"]["request_id"]
    with session_factory().begin() as db:
        audit = db.get(Audit, audit_id)
        audit.status = "partial"
        audit.report = {
            "groups": [
                {
                    "name": "=HYPERLINK(bad)",
                    "checks": [
                        {
                            "id": "1",
                            "status": "fail",
                            "title": "+danger",
                            "url": "https://example.com",
                            "detail": None,
                        }
                    ],
                }
            ]
        }
    csv = client.get(f"/api/v1/audits/{audit_id}/export?format=csv")
    assert "'=HYPERLINK" in csv.text and "'+danger" in csv.text
    assert "signal_session" not in client.get(f"/api/v1/audits/{audit_id}/export").text
    assert client.get("/admin").status_code == 403


def test_login_and_rendered_empty_history(pg):
    with session_factory().begin() as db:
        user(db)
    client = TestClient(app)
    login = client.get("/login")
    import re

    csrf = re.search('name="csrf" value="([^"]+)"', login.text).group(1)
    result = client.post(
        "/login",
        data={"email": "owner@example.test", "password": "test-password-only", "csrf": csrf},
        headers={"Origin": "http://localhost:8095"},
    )
    assert result.status_code == 200 and "Your first report starts here" in result.text
    assert (
        "HttpOnly" in login.headers["set-cookie"] and "SameSite=lax" in login.headers["set-cookie"]
    )


def test_cancel_queued_job_is_never_claimed(pg):
    with session_factory().begin() as db:
        owner = user(db).id
    audit_id = submission(owner, "queued-cancel-request")
    with session_factory().begin() as db:
        cancel(db, db.get(Audit, audit_id))
    assert claim() is None
