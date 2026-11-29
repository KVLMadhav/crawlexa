import csv
import io
import json
import logging
import secrets
import traceback
from pathlib import Path
from typing import Literal
from uuid import uuid4

from fastapi import Depends, FastAPI, HTTPException, Query, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import HTMLResponse, JSONResponse, RedirectResponse, Response
from fastapi.staticfiles import StaticFiles
from fastapi.templating import Jinja2Templates
from pydantic import BaseModel, ConfigDict, Field, field_validator
from sqlalchemy import func, select, text
from sqlalchemy.exc import SQLAlchemyError
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.auth import (
    admin_user,
    check_login_limit,
    csrf_guard,
    current_session,
    current_user,
    new_session,
    owned,
    passwords,
)
from app.config import settings
from app.db import Audit, Control, Job, ModelCall, Session, User, engine, session_factory
from app.jobs import Conflict, Overloaded, cancel, create_audit, enqueue_recommendations
from app.network import normalize_url

log = logging.getLogger("signal.web")
ROOT = Path(__file__).parent
app = FastAPI(title="Signal SEO", version="0.1.0", docs_url="/api/docs", redoc_url=None)
app.mount("/static", StaticFiles(directory=ROOT / "static"), name="static")
templates = Jinja2Templates(directory=ROOT / "templates")


class AuditRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    url: str = Field(max_length=2048)
    exclusions: list[str] = Field(default_factory=list, max_length=10)

    @field_validator("url")
    @classmethod
    def public_url(cls, value):
        return normalize_url(value)

    @field_validator("exclusions")
    @classmethod
    def paths(cls, values):
        if any(not x.startswith("/") or len(x) > 200 for x in values):
            raise ValueError("Exclusions must be short URL path prefixes starting with /.")
        return values


class Accepted(BaseModel):
    id: str
    status: str
    status_url: str


class AuditResult(BaseModel):
    id: str
    url: str
    created: str
    updated: str
    status: str
    phase: str
    report: dict
    recommendations: dict


def serialize(audit):
    return {
        "id": audit.id,
        "url": audit.url,
        "created": audit.created.isoformat(),
        "updated": audit.updated.isoformat(),
        "status": audit.status,
        "phase": audit.phase,
        "report": audit.report,
        "recommendations": audit.recommendations,
    }


def error(request, status, code, message, *, retryable=False, details=None, retry_after=None):
    content = {
        "error": {
            "code": code,
            "message": message,
            "request_id": getattr(request.state, "request_id", ""),
            "retryable": retryable,
            "details": details,
        }
    }
    headers = {"Retry-After": str(retry_after)} if retry_after else {}
    if request.url.path.startswith("/api/") or request.url.path.startswith("/health/"):
        return JSONResponse(content, status_code=status, headers=headers)
    if status == 401:
        return RedirectResponse("/login", status_code=303)
    return templates.TemplateResponse(
        request=request,
        name="error.html",
        context={"message": message, "code": code},
        status_code=status,
        headers=headers,
    )


@app.middleware("http")
async def security(request, call_next):
    request.state.request_id = str(uuid4())
    length = request.headers.get("content-length", "0")
    if not length.isdigit() or int(length) > 10000:
        return error(request, 413, "request_too_large", "This request is too large.")
    if request.method in {"POST", "DELETE", "PUT", "PATCH"}:
        if request.headers.get("origin") not in {settings().app_origin}:
            return error(
                request, 403, "origin_denied", "Refresh the application page before trying again."
            )
        # Bound chunked input too, before any parser reads it.
        body = bytearray()
        async for chunk in request.stream():
            body.extend(chunk)
            if len(body) > 10000:
                return error(request, 413, "request_too_large", "This request is too large.")
        request._body = bytes(body)
    response = await call_next(request)
    response.headers.update(
        {
            "X-Request-ID": request.state.request_id,
            "X-Content-Type-Options": "nosniff",
            "Referrer-Policy": "same-origin",
            "X-Frame-Options": "DENY",
            "Content-Security-Policy": "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'",
            "Cache-Control": "no-store",
        }
    )
    return response


@app.exception_handler(StarletteHTTPException)
async def http_error(request, exc):
    return error(
        request,
        exc.status_code,
        {
            401: "session_expired",
            403: "access_denied",
            404: "not_found",
            409: "conflict",
            429: "rate_limited",
        }.get(exc.status_code, "request_failed"),
        str(exc.detail),
        retryable=exc.status_code == 429,
        retry_after=60 if exc.status_code == 429 else None,
    )


@app.exception_handler(RequestValidationError)
async def invalid(request, exc):
    details = [
        {"field": ".".join(str(x) for x in e["loc"]), "message": e["msg"]} for e in exc.errors()
    ]
    return error(
        request, 422, "invalid_request", "Check the website URL and settings.", details=details
    )


@app.exception_handler(Conflict)
async def conflict(request, exc):
    return error(request, 409, "idempotency_conflict", str(exc))


@app.exception_handler(Overloaded)
async def overloaded(request, exc):
    return error(request, 429, "capacity_reached", str(exc), retryable=True, retry_after=60)


@app.exception_handler(SQLAlchemyError)
async def database_error(request, exc):
    log.error(
        "Database unavailable request_id=%s type=%s", request.state.request_id, type(exc).__name__
    )
    return error(
        request,
        503,
        "database_unavailable",
        "Saved reports are temporarily unavailable. Please try again shortly.",
        retryable=True,
        retry_after=10,
    )


@app.exception_handler(Exception)
async def unexpected(request, exc):
    # Do not log submitted bodies, provider exception text, URLs or credentials.
    log.error(
        json.dumps(
            {
                "event": "unexpected_error",
                "request_id": request.state.request_id,
                "type": type(exc).__name__,
                "frames": [
                    {"function": f.name, "line": f.lineno}
                    for f in traceback.extract_tb(exc.__traceback__)
                ],
            }
        )
    )
    return error(
        request,
        500,
        "unexpected_error",
        "We could not finish this request. Your saved reports are preserved.",
    )


@app.get("/health/live")
def live():
    return {"status": "alive"}


@app.get("/health/ready")
def ready():
    with engine().connect() as connection:
        connection.execute(text("SELECT 1"))
        migration = connection.execute(text("SELECT version_num FROM alembic_version")).scalar()
    if migration != "0001":
        raise HTTPException(503, "Database migration required")
    return {"status": "ready", "database": "available"}


@app.get("/login", response_class=HTMLResponse)
def login_page(request: Request):
    with session_factory().begin() as db:
        token, csrf = new_session(db)
    response = templates.TemplateResponse(
        request=request, name="login.html", context={"csrf": csrf}
    )
    response.set_cookie(
        "signal_session",
        token,
        httponly=True,
        secure=settings().cookie_secure,
        samesite="lax",
        max_age=43200,
    )
    return response


@app.post("/login")
async def login(request: Request, session=Depends(current_session)):
    form = await request.form()
    if not secrets.compare_digest(str(form.get("csrf", "")), session.csrf):
        raise HTTPException(403, "Refresh the sign-in page and try again.")
    email = str(form.get("email", "")).strip().lower()[:254]
    password = str(form.get("password", ""))
    with session_factory().begin() as db:
        allowed_ip = check_login_limit(
            db, "ip:" + (request.client.host if request.client else "unknown")
        )
        allowed_email = check_login_limit(db, "email:" + email)
        allowed = allowed_ip and allowed_email
    if not allowed:
        raise HTTPException(429, "Too many sign-in attempts. Try again in ten minutes.")
    with session_factory().begin() as db:
        user = db.scalar(select(User).where(User.email == email))
        valid = bool(
            user and len(password) <= 256 and passwords.verify(password, user.password_hash)
        )
        if not valid:
            return templates.TemplateResponse(
                request=request,
                name="login.html",
                context={
                    "csrf": session.csrf,
                    "message": "The email or password did not match. Please try again.",
                },
                status_code=401,
            )
        db.delete(db.get(Session, session.token_hash))
        token, _ = new_session(db, user.id)
    response = RedirectResponse("/", status_code=303)
    response.set_cookie(
        "signal_session",
        token,
        httponly=True,
        secure=settings().cookie_secure,
        samesite="lax",
        max_age=43200,
    )
    return response


@app.post("/logout", dependencies=[Depends(csrf_guard)])
def logout(session=Depends(current_session)):
    with session_factory().begin() as db:
        db.delete(db.get(Session, session.token_hash))
    response = JSONResponse({"status": "signed_out"})
    response.delete_cookie("signal_session")
    return response


@app.get("/", response_class=HTMLResponse)
def home(
    request: Request,
    page: int = Query(1, ge=1),
    user=Depends(current_user),
    session=Depends(current_session),
):
    with session_factory()() as db:
        query = (
            select(Audit)
            .where(Audit.owner_id == user.id)
            .order_by(Audit.created.desc())
            .offset((page - 1) * 10)
            .limit(11)
        )
        audits = [serialize(a) for a in db.scalars(query)]
    return templates.TemplateResponse(
        request=request,
        name="home.html",
        context={
            "user": user,
            "csrf": session.csrf,
            "audits": audits[:10],
            "page": page,
            "has_more": len(audits) > 10,
        },
    )


@app.get("/audits/{audit_id}", response_class=HTMLResponse)
def audit_page(
    audit_id: str, request: Request, user=Depends(current_user), session=Depends(current_session)
):
    with session_factory()() as db:
        audit = serialize(owned(db, audit_id, user))
    return templates.TemplateResponse(
        request=request,
        name="audit.html",
        context={"user": user, "csrf": session.csrf, "audit": audit},
    )


@app.post(
    "/api/v1/audits", status_code=202, response_model=Accepted, dependencies=[Depends(csrf_guard)]
)
def submit(payload: AuditRequest, request: Request, user=Depends(current_user)):
    key = request.headers.get("Idempotency-Key", "")
    if not 8 <= len(key) <= 100:
        raise HTTPException(
            422, "Provide an Idempotency-Key between eight and one hundred characters."
        )
    with session_factory().begin() as db:
        audit = create_audit(db, user.id, key, payload.model_dump())
        return {"id": audit.id, "status": audit.status, "status_url": "/api/v1/audits/" + audit.id}


@app.get("/api/v1/audits/{audit_id}", response_model=AuditResult)
def result(audit_id: str, user=Depends(current_user)):
    with session_factory()() as db:
        return serialize(owned(db, audit_id, user))


@app.post("/api/v1/audits/{audit_id}/cancel", dependencies=[Depends(csrf_guard)])
def cancel_audit(audit_id: str, user=Depends(current_user)):
    with session_factory().begin() as db:
        audit = owned(db, audit_id, user)
        if audit.status not in {"queued", "running"}:
            raise HTTPException(409, "This audit has already finished.")
        cancel(db, audit)
    return {"status": "cancellation_requested"}


@app.post(
    "/api/v1/audits/{audit_id}/recommendations", status_code=202, dependencies=[Depends(csrf_guard)]
)
def retry_recommendations(audit_id: str, user=Depends(current_user)):
    with session_factory().begin() as db:
        enqueue_recommendations(db, owned(db, audit_id, user))
    return {"status": "queued"}


def csv_cell(value):
    value = str(value) if value is not None else ""
    return "'" + value if value.lstrip().startswith(("=", "+", "-", "@", "\t", "\r")) else value


@app.get("/api/v1/audits/{audit_id}/export")
def export(audit_id: str, format: Literal["json", "csv"] = "json", user=Depends(current_user)):
    with session_factory()() as db:
        audit = serialize(owned(db, audit_id, user))
    if format == "json":
        content, media = json.dumps(audit, indent=2, ensure_ascii=False), "application/json"
    else:
        output = io.StringIO(newline="")
        writer = csv.writer(output)
        writer.writerow(["metric", "finding_id", "status", "check", "url", "evidence"])
        for group in audit["report"].get("groups", []):
            for check in group["checks"]:
                writer.writerow(
                    [
                        csv_cell(v)
                        for v in [
                            group["name"],
                            check["id"],
                            check["status"],
                            check["title"],
                            check["url"],
                            json.dumps(check["detail"], ensure_ascii=False),
                        ]
                    ]
                )
        content, media = output.getvalue(), "text/csv; charset=utf-8"
    return Response(
        content,
        media_type=media,
        headers={"Content-Disposition": f'attachment; filename="signal-{audit_id}.{format}"'},
    )


@app.delete("/api/v1/audits/{audit_id}", dependencies=[Depends(csrf_guard)])
def delete_audit(audit_id: str, user=Depends(current_user)):
    with session_factory().begin() as db:
        audit = owned(db, audit_id, user)
        if audit.status in {"running", "queued"}:
            raise HTTPException(
                409, "Cancel the audit and wait for it to finish before deleting it."
            )
        db.delete(audit)
    return {"status": "deleted"}


@app.get("/admin", response_class=HTMLResponse)
def administration(request: Request, user=Depends(admin_user), session=Depends(current_session)):
    config = settings()
    with session_factory()() as db:
        queue = dict(db.execute(select(Job.status, func.count()).group_by(Job.status)).all())
        calls = list(db.scalars(select(ModelCall).order_by(ModelCall.created.desc()).limit(100)))
        heartbeat = db.get(Control, "worker-heartbeat")
        circuit = db.get(Control, "gemini-circuit")
    return templates.TemplateResponse(
        request=request,
        name="admin.html",
        context={
            "user": user,
            "csrf": session.csrf,
            "queue": queue,
            "calls": calls,
            "heartbeat": heartbeat.data if heartbeat else None,
            "circuit": circuit.data if circuit else None,
            "llm_enabled": config.llm_enabled,
            "limits": {
                "requests_day": config.llm_requests_per_day,
                "tokens_day": config.llm_total_tokens_per_day,
            },
            "pool_status": engine().pool.status(),
        },
    )
