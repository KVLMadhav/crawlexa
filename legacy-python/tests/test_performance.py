from types import SimpleNamespace
from unittest.mock import AsyncMock

import httpx

from app.config import Settings
from app.metrics import build_report
from app.performance import measure


async def test_browser_unavailable_keeps_unknowns():
    runs = await measure(["https://example.com/", "https://example.com/pricing"], Settings())
    assert len(runs) == 2 and all(r["lcp_ms"] is None and r["runs"] == 0 for r in runs)
    report = build_report({}, {}, {}, {}, {"files": []}, runs)
    assert report["groups"][4]["score"] is None
    assert report["groups"][4]["unknown_checks"] == 4


async def test_real_adapter_success_scope_and_failure(pg, monkeypatch):
    results = [
        {"url": "https://example.com/", "kind": "lab", "lcp_ms": 0, "cls": 0, "runs": 1},
        {
            "url": "https://example.com/pricing",
            "kind": "lab",
            "lcp_ms": 2800,
            "cls": 0.2,
            "runs": 1,
        },
    ]
    post = AsyncMock(
        side_effect=[
            SimpleNamespace(raise_for_status=lambda: None, json=lambda: results[0]),
            SimpleNamespace(raise_for_status=lambda: None, json=lambda: results[1]),
            httpx.ReadTimeout("browser timeout"),
        ]
    )

    class Client:
        async def __aenter__(self):
            return SimpleNamespace(post=post)

        async def __aexit__(self, *args):
            pass

    monkeypatch.setattr("app.performance.httpx.AsyncClient", lambda **kwargs: Client())
    from app import performance

    monkeypatch.setattr(performance, "engine", lambda: pg)
    runs = await measure(
        [
            "https://example.com/",
            "https://example.com/pricing",
            "https://example.com/third",
            "https://example.com/not-sampled",
        ],
        Settings(performance_enabled=True, performance_url="http://browser"),
    )
    assert len(runs) == 3 and runs[0]["lcp_ms"] == 0 and runs[2]["lcp_ms"] is None
    report = build_report({}, {}, {}, {}, {"files": []}, runs)
    group = report["groups"][4]
    assert group["score"] == 50 and group["unknown_checks"] == 2
