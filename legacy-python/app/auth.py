import hashlib
import secrets
from datetime import timedelta

from fastapi import Depends, HTTPException, Request
from pwdlib import PasswordHash
from sqlalchemy import text

from app.db import Control, Session, User, now, session_factory

passwords = PasswordHash.recommended()


def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()


def new_session(db, user_id=None):
    token, csrf = secrets.token_urlsafe(32), secrets.token_urlsafe(32)
    db.add(
        Session(
            token_hash=digest(token),
            user_id=user_id,
            csrf=csrf,
            expires=now() + timedelta(hours=12),
        )
    )
    return token, csrf


def current_session(request: Request):
    token = request.cookies.get("signal_session", "")
    with session_factory()() as db:
        session = db.get(Session, digest(token))
        if session and session.expires > now():
            return session
    raise HTTPException(401, "Your session has expired. Sign in again to continue.")


def current_user(session=Depends(current_session)):
    with session_factory()() as db:
        user = db.get(User, session.user_id) if session.user_id else None
        if user:
            return user
    raise HTTPException(401, "Sign in to access your audits.")


def csrf_guard(request: Request, session=Depends(current_session)):
    supplied = request.headers.get("x-csrf-token", "")
    if not supplied or not secrets.compare_digest(supplied, session.csrf):
        raise HTTPException(403, "The security token has expired. Refresh the page and try again.")


def admin_user(user=Depends(current_user)):
    if user.role != "admin":
        raise HTTPException(403, "This page is for workspace administrators.")
    return user


def owned(db, audit_id, user):
    from app.db import Audit

    audit = db.get(Audit, audit_id)
    if not audit or (audit.owner_id != user.id and user.role != "admin"):
        raise HTTPException(404, "This report is unavailable in your account.")
    return audit


def check_login_limit(db, key):
    db.execute(text("SELECT pg_advisory_xact_lock(9483724)"))
    control_key = "login:" + digest(key)
    control = db.get(Control, control_key)
    current = now()
    if not control:
        control = Control(name=control_key, data={})
        db.add(control)
    data = control.data
    if data.get("until", "") > current.isoformat() and data.get("count", 0) >= 5:
        return False
    count = data.get("count", 0) + 1 if data.get("until", "") > current.isoformat() else 1
    control.data = {"count": count, "until": (current + timedelta(minutes=10)).isoformat()}
    return True
