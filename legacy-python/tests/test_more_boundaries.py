import asyncio
import socket
from concurrent.futures import ProcessPoolExecutor
from multiprocessing import get_context
from unittest.mock import AsyncMock

import httpx
import pytest
from sqlalchemy import text

from app.config import Settings
from app.db import User, session_factory
from app.jobs import create_audit
from app.network import FetchError, SafeFetcher, resolve_public, retry_after_seconds
from app.robots import Robots
from app.sitemaps import inspect_sitemaps


async def test_resolver_rejects_any_private_answer(monkeypatch):
    answers = [
        (socket.AF_INET, socket.SOCK_STREAM, 6, "", ("8.8.8.8", 443)),
        (socket.AF_INET, socket.SOCK_STREAM, 6, "", ("10.0.0.1", 443)),
    ]
    monkeypatch.setattr(asyncio.get_running_loop(), "getaddrinfo", AsyncMock(return_value=answers))
    with pytest.raises(FetchError):
        await resolve_public("rebind.example", 443)


async def test_robots_access_failure_noindex_is_not_inferred(monkeypatch):
    transport = httpx.MockTransport(
        lambda r: httpx.Response(503, stream=httpx.ByteStream(b"unavailable"))
    )
    f = SafeFetcher(Settings(), transport=transport)
    robots = Robots(f)
    assert await robots.allowed("https://example.com/private") is None
    assert (await robots.load("https://example.com/"))["policy"] == "unknown"
    await f.close()


async def test_sitemap_depth_and_files_are_bounded(monkeypatch):
    async def no_delay(*args):
        pass

    monkeypatch.setattr("app.network.asyncio.sleep", no_delay)

    def respond(request):
        if request.url.path == "/robots.txt":
            return httpx.Response(404, stream=httpx.ByteStream(b""))
        body = (
            b"<sitemapindex>"
            + b"".join(
                f"<sitemap><loc>https://example.com/{i}-{request.url.path.count('x')}x.xml</loc></sitemap>".encode()
                for i in range(15)
            )
            + b"</sitemapindex>"
        )
        return httpx.Response(200, stream=httpx.ByteStream(body))

    f = SafeFetcher(Settings(), transport=httpx.MockTransport(respond))
    sitemap = await inspect_sitemaps("https://example.com/", Robots(f), f)
    assert sitemap["file_count"] <= 8 and sitemap["truncated"]
    assert max(item["depth"] for item in sitemap["files"]) <= 2
    await f.close()


def test_retry_after_parsing():
    assert retry_after_seconds("120") == 120
    assert retry_after_seconds("not-a-date") is None
    assert retry_after_seconds("Wed, 21 Oct 2015 07:28:00 GMT") == 0


def process_submission(args):
    """Separate Python process and pool, sharing only PostgreSQL state."""
    from sqlalchemy import create_engine

    import app.db

    url, schema, owner = args
    db_engine = create_engine(
        url, connect_args={"options": f"-csearch_path={schema}", "connect_timeout": 5}
    )
    app.db.engine = lambda: db_engine
    try:
        with app.db.session_factory().begin() as db:
            return create_audit(
                db,
                owner,
                "same-multiprocess-intent",
                {"url": "https://example.com/", "exclusions": []},
            ).id
    finally:
        db_engine.dispose()


def test_idempotency_between_separate_processes(pg):
    with session_factory().begin() as db:
        user = User(
            email="multiprocess@example.test", role="member", password_hash="not-used-in-this-test"
        )
        db.add(user)
        db.flush()
        owner = user.id
    with pg.connect() as connection:
        schema = connection.execute(text("SELECT current_schema()")).scalar()
    args = (pg.url.render_as_string(hide_password=False), schema, owner)
    with ProcessPoolExecutor(max_workers=3, mp_context=get_context("spawn")) as pool:
        ids = list(pool.map(process_submission, [args] * 3))
    assert len(set(ids)) == 1
