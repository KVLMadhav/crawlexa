import argparse
import getpass
import secrets
from datetime import timedelta

from sqlalchemy import delete, select

from app.auth import passwords
from app.config import settings
from app.db import Audit, ModelCall, Session, User, now, session_factory


def main():
    parser = argparse.ArgumentParser(description="Signal workspace administration")
    commands = parser.add_subparsers(dest="command", required=True)
    user = commands.add_parser(
        "create-user", help="Create a member or administrator; password is prompted privately"
    )
    user.add_argument("email")
    user.add_argument("--role", choices=["admin", "member"], default="member")
    reset = commands.add_parser(
        "reset-password", help="Set a new password and revoke existing sessions"
    )
    reset.add_argument("email")
    resolve = commands.add_parser(
        "resolve-call", help="Close an uncertain reservation only after provider review"
    )
    resolve.add_argument("call_id")
    resolve.add_argument("--reason", required=True)
    resolve.add_argument("--confirm-provider-reviewed", action="store_true", required=True)
    commands.add_parser(
        "cleanup",
        help="Delete finished audits older than configured retention and expired sessions",
    )
    commands.add_parser("secret", help="Generate a session configuration secret")
    args = parser.parse_args()
    if args.command == "secret":
        print(secrets.token_urlsafe(48))
        return
    with session_factory().begin() as db:
        if args.command == "resolve-call":
            call = db.get(ModelCall, args.call_id)
            if not call or call.state not in {"uncertain", "reserved"}:
                parser.error("Only an uncertain or unresolved call can be reconciled")
            if len(args.reason.strip()) < 12:
                parser.error("Record a specific review reason of at least twelve characters")
            call.state = "reviewed_unknown"
            call.finished = now()
            # Unknown token usage still uses the original conservative reservation for this day.
            call.usage = {"review_reason": args.reason[:500], "usage_status": "unavailable"}
            print(
                "Concurrency hold closed. Conservative daily token reservation retained. No generation was dispatched."
            )
            return
        if args.command in {"create-user", "reset-password"}:
            email = args.email.lower().strip()
            if "@" not in email or len(email) > 254:
                parser.error("Use a valid email address")
            existing = db.scalar(select(User).where(User.email == email))
            if existing and args.command == "create-user":
                parser.error("This user already exists")
            if not existing and args.command == "reset-password":
                parser.error("This user does not exist")
            password = getpass.getpass("Password (at least 12 characters): ")
            if not 12 <= len(password) <= 256:
                parser.error("Password must contain between 12 and 256 characters")
            if getpass.getpass("Confirm password: ") != password:
                parser.error("Passwords do not match")
            if existing:
                existing.password_hash = passwords.hash(password)
                db.execute(delete(Session).where(Session.user_id == existing.id))
                print("Password changed; existing sessions revoked.")
            else:
                db.add(User(email=email, role=args.role, password_hash=passwords.hash(password)))
                print("User created.")
        elif args.command == "cleanup":
            audits = db.execute(
                delete(Audit).where(
                    Audit.created < now() - timedelta(days=settings().retention_days),
                    Audit.status.notin_(["queued", "running"]),
                )
            )
            db.execute(delete(Session).where(Session.expires < now()))
            print(f"Removed {audits.rowcount} expired reports.")


if __name__ == "__main__":
    main()
