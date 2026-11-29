import os
from uuid import uuid4

import pytest
from sqlalchemy import create_engine, text


@pytest.fixture
def pg(monkeypatch):
    """Every PostgreSQL test owns a throwaway schema, never truncates real application data."""
    from app.config import settings
    from app.db import Base, engine

    url = os.environ.get("SIGNAL_TEST_DATABASE_URL")
    if not url:
        pytest.skip(
            "Set SIGNAL_TEST_DATABASE_URL to explicitly authorize PostgreSQL integration tests"
        )
    schema = "test_" + uuid4().hex
    bootstrap = create_engine(url, connect_args={"connect_timeout": 5})
    with bootstrap.begin() as db:
        db.execute(text(f'CREATE SCHEMA "{schema}"'))
    test_engine = create_engine(
        url, connect_args={"options": f"-csearch_path={schema}", "connect_timeout": 5}, pool_size=10
    )
    Base.metadata.create_all(test_engine)
    monkeypatch.setattr("app.db.engine", lambda: test_engine)
    monkeypatch.setattr("app.main.engine", lambda: test_engine)
    monkeypatch.setenv("DEPLOYMENT_MODE", "test")
    settings.cache_clear()
    yield test_engine
    test_engine.dispose()
    with bootstrap.begin() as db:
        # Name generated locally from UUID; never interpolated user input.
        db.execute(text(f'DROP SCHEMA "{schema}" CASCADE'))
    bootstrap.dispose()
    settings.cache_clear()
    engine.cache_clear()
