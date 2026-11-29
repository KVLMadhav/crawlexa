"""Explicit real-site audit through the running authenticated API; not a normal test."""

import json
import time
from pathlib import Path

import httpx
from bs4 import BeautifulSoup

access = json.loads(Path("D:/Codex-temp/ai-marketing/local-access.json").read_text())
with httpx.Client(base_url="http://localhost:8095", follow_redirects=True, timeout=15) as client:
    page = BeautifulSoup(client.get("/login").text, "html.parser")
    csrf = page.find("input", {"name": "csrf"})["value"]
    response = client.post(
        "/login", data={**access, "csrf": csrf}, headers={"Origin": "http://localhost:8095"}
    )
    response.raise_for_status()
    csrf = BeautifulSoup(response.text, "html.parser").find("meta", {"name": "csrf-token"})[
        "content"
    ]
    client.headers.update({"Origin": "http://localhost:8095", "X-CSRF-Token": csrf})
    response = client.post(
        "/api/v1/audits",
        json={
            "url": "https://plausible.io/",
            "exclusions": ["/login", "/register", "/docs", "/blog"],
        },
        headers={"Idempotency-Key": "plausible-full-metric-review-v2"},
    )
    response.raise_for_status()
    audit_id = response.json()["id"]
    Path("D:/Codex-temp/ai-marketing/live-audit-id.txt").write_text(audit_id)
    print("Real audit:", audit_id, flush=True)
    deadline = time.monotonic() + 330
    last = None
    while time.monotonic() < deadline:
        response = client.get(f"/api/v1/audits/{audit_id}")
        response.raise_for_status()
        audit = response.json()
        if audit["phase"] != last:
            print(audit["phase"], flush=True)
            last = audit["phase"]
        if audit["status"] not in {"queued", "running"}:
            Path("D:/Codex-temp/ai-marketing/finished-live-audit.json").write_text(
                json.dumps(audit, ensure_ascii=False), encoding="utf-8"
            )
            print("Finished:", audit["status"], flush=True)
            break
        time.sleep(2)
    else:
        raise SystemExit("Audit did not finish before the review deadline")
