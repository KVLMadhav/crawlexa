# Signal — AI Marketing Intelligence Assistant

Enter a public product website URL, follow a saved audit, inspect eight SEO metric
groups, and export the evidence. The first five groups retain the assignment's core
view. Scores come from Python. Optional Gemini recommendations explain stored
findings; the model cannot fetch pages, run tools, write SQL, or change scores.

This is a local working application under `D:\ChatGPT\AI-Marketing`. It has not been
publicly deployed or submitted. See [actual results](RESULTS.md), [verification](VERIFICATION.md),
[decisions](DECISIONS.md), and [AI usage](AI_USAGE.md). The expanded security/operations
request exceeds the original assignment's 4–6 hour estimate. Owner independent
verification and the demo recording remain pending.

## Start with Docker Desktop

In PowerShell:

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
Copy-Item .env.example .env    # first setup only; preserve your existing .env
docker compose up -d --build
docker compose exec web python -m app.cli create-user you@example.com --role admin
```

The CLI asks for a password privately. Open [Signal](http://localhost:8095/). There
is no public registration and no authentication bypass. For the review account
created on this machine, the protected local credential file is
`D:\Codex-temp\ai-marketing\local-access.json`; it is outside Git. Change its password
with `docker compose exec web python -m app.cli reset-password owner@signal.local`.
Do not display credentials in recordings. All app times are labeled UTC.

To enable the isolated lab, set `PERFORMANCE_ENABLED=true` in local `.env`, then:

```powershell
docker compose --profile performance up -d --build
```

Chromium stays non-root with sandboxing enabled, no host mounts, no database/provider
credentials, a dedicated internal network and public-only Squid proxy. Do not use
`--no-sandbox` or add privileged capabilities to work around a failure. Unsupported
hosts get unknown performance values. The first three deterministically ordered
audited pages are sampled, preferring the homepage then product/pricing/feature URLs.
One run per page is a variable lab snapshot, not a real-user Core Web Vitals assessment.

Stop with `docker compose stop`; restart with `docker compose up -d`. Keep volumes
to retain reports. A production configuration deliberately refuses startup until the
release blockers in VERIFICATION.md are resolved. Compose is loopback-only development.

## Development and tests

Python 3.12 is supported. Node is not needed for the web interface; the Lighthouse
container supplies Node >=22.19. Requirements are frozen in `requirements.lock`,
and the browser's npm dependencies are pinned with `package-lock.json`.

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --upgrade pip==26.3
.\.venv\Scripts\python.exe -m pip install -r requirements.lock
.\.venv\Scripts\python.exe -m pip install --no-deps -e .
.\.venv\Scripts\pytest.exe -q
.\.venv\Scripts\ruff.exe check app tests scripts
.\.venv\Scripts\ruff.exe format --check app tests scripts migrations
.\.venv\Scripts\mypy.exe app
.\.venv\Scripts\pip-audit.exe --local
```

PostgreSQL integration tests require an explicit test database URL. Each test creates
and drops its own UUID schema; application tables are never truncated. With the
verification PostgreSQL container already running on this machine:

```powershell
$env:SIGNAL_TEST_DATABASE_URL='postgresql+psycopg://signal:signal-local-only@127.0.0.1:55435/signal'
.\.venv\Scripts\pytest.exe -q
```

For a fresh isolated test database:

```powershell
docker run --name signal-test-db -e POSTGRES_USER=signal -e POSTGRES_PASSWORD=signal-local-only -e POSTGRES_DB=signal -p 127.0.0.1:55435:5432 -d postgres:17-alpine
```

The commands above intentionally skip PostgreSQL tests if no test URL is supplied.
Normal tests call neither Gemini nor arbitrary live websites. HTTP fixtures are
injected transports; no production setting permits private crawl targets. The
explicit scripts `probe_live.py` and `start_live_audit.py` are live verification work,
not normal tests. `review_ui.py` runs against the local web application and uses a
local review account; install its browser with `python -m playwright install chromium`.

For native development, use a local PostgreSQL URL in `.env`, run `alembic upgrade head`,
then run `uvicorn app.main:app --host 127.0.0.1 --port 8095 --no-access-log` and
`python -m app.worker` in separate terminals. Use `127.0.0.1` in the database URL;
the initial localhost connection was unreliable on this Windows environment.

## Enable Gemini without sharing a key

1. Obtain an API key from [Google AI Studio](https://aistudio.google.com/).
2. Confirm a model that supports structured output and a free tier for your account.
   `gemini-3.1-flash-lite` was listed with those capabilities when implementation docs
   were checked. Availability and your actual quotas must be confirmed in AI Studio.
3. Put the key in local server `.env` as `GEMINI_API_KEY=...`. Never paste it in chat,
   commit it, or provide it to browser tests. Compose injects it only into the worker.
4. Set `GEMINI_MODEL`, lower the ceilings to your verified provider limits, set
   `LLM_PROVIDER_LIMITS_VERIFIED=true`, then `LLM_ENABLED=true`.
5. Recreate processes: `docker compose up -d --force-recreate worker web`.
6. Open a completed audit and explicitly request recommendations once. Confirm a
   validated result and provider usage in Workspace. This live provider step is
   **not yet verified** with an owner-supplied key.

Default ceilings: one generation at a time, two attempts/minute, twenty/day,
8,000 reserved input tokens/minute and 60,000 total/day. Each request is bounded to
3,000 conservative input tokens including schema/system overhead and 1,000 output
tokens including model reasoning where applicable. The app estimates conservatively
from UTF-8 bytes rather than claiming exact tokenizer counts. Provider-reported input,
output, thinking, cached and total usage are retained when returned. Missing usage is
unknown, not zero. The provider day uses America/Los_Angeles, including DST.

Reservations and single-flight coordination use PostgreSQL. Successful validated
advice is cached seven days by workspace, sanitized evidence hash, model, prompt,
schema and metric/scoring versions. Views, exports, polling and cache hits do not
generate. No automatic provider retry occurs. Network/worker uncertainty retains
capacity and blocks further generation until an administrator verifies the outcome;
see [operations](docs/OPERATIONS.md). A missing key never prevents measurement.

## Architecture and API

`config → web/auth → durable jobs → safe fetcher → robots/crawl/extraction → metrics →
scoring → stored report → optional Gemini explanations`. Web and worker share small
Python modules; PostgreSQL stores users, sessions, reports, queue state, quotas and
advice cache. The isolated browser service contains neither database nor AI secrets.

The HTTP adapter revalidates DNS answers at the socket boundary and dials an exact
public IP while preserving hostname TLS verification. Redirects, canonical targets,
robots and sitemaps use the same path. A pinned HTTPCore internal backend import is
covered by regression tests and must be reviewed on dependency upgrades.

The API is asynchronous: creation returns HTTP 202 immediately, then GET retrieves
structured JSON. Sign in first; use the server-side session cookie, exact app Origin,
and CSRF token from the HTML meta element for mutations. Interactive schemas are at
[/api/docs](http://localhost:8095/api/docs). Browser console example after sign-in:

```javascript
const csrf = document.querySelector('meta[name="csrf-token"]').content;
const created = await fetch('/api/v1/audits', {
  method: 'POST', headers: {'Content-Type':'application/json',
    'X-CSRF-Token':csrf, 'Idempotency-Key':crypto.randomUUID()},
  body: JSON.stringify({url:'https://plausible.io/', exclusions:['/login']})
}).then(r => r.json());
await fetch(created.status_url).then(r => r.json());
```

Endpoints: POST `/api/v1/audits`; GET `/api/v1/audits/{id}`; POST `.../cancel`;
POST `.../recommendations`; GET `.../export?format=json|csv`; DELETE `.../{id}`;
GET `/health/live` and `/health/ready`. Errors have a stable code, safe message,
request ID, retryable flag and optional validation details. Overload includes Retry-After.
Owners or admins can access reports/exports; IDs alone do not authorize access.

An Idempotency-Key is unique per user/audit-create operation. Same key/body reuses
the ID; changed body returns 409. Keys last as long as the retained report (30 days
by default), and deletion ends the guarantee for that key. A fresh intended audit
uses a new key. This differs from recommendation caching. Queued work is bounded;
claims use SKIP LOCKED, 45-second leases and ten-second heartbeats. Replacement
claims change a fencing token. Execution is at-least-once, never exactly-once external AI.

## Metric and score rules

See [the pre-implementation measurement contract](docs/PLAN.md) for all atomic checks,
aggregation, N/A rules, assumptions and worked examples. Core uses groups 1–5;
extended uses 1–8 with equal group weights. Metadata has two checks per page but
one group weight. Unknowns reduce completeness, advisories and N/A are excluded,
and an entirely unmeasurable report has no score. A sparse report is provisional.
Scores describe the sampled convention checks, not predicted traffic or rankings.

Sitemap coverage compares only audited, intended-indexable pages whose canonical
relationships were established, deduplicated by canonical target. Missing/uncertain
canonical mappings are excluded and disclosed. A zero denominator is N/A. Incomplete
sitemap inspection is partial. No claim of Google's selected canonical or indexing.

HTML is parsed without JavaScript execution; only supported `<img>` elements count.
Empty alt may be decorative; nonempty text is not proof of quality. Missing sitemaps
and canonicals are advisory. Robots denies fetching; noindex controls observed indexing
directives, not proof of search inclusion/removal. HTTP 403 and 429 remain confirmed
4xx destination results with context. URLs retain meaningful queries and path case.

See [operations](docs/OPERATIONS.md), [beginner exercises](docs/LEARNING.md),
[demo outline](docs/DEMO.md), and [checked sources](docs/SOURCES.md).

To finish your own submission, follow [the owner checklist](docs/OWNER_CHECKLIST.md).
Start with extraction, metric checks and scoring; learn the worker and deployment
after that. Keep owner-completed evidence distinct from assisted engineering checks.

RESULTS.md is generated from a saved API export, without spending another crawl or
Gemini request. To reproduce it using an authenticated JSON export you saved:

```powershell
.\.venv\Scripts\python.exe scripts\export_results.py --input 'D:\path\audit.json' --runtime reports\runtime-versions.json
```
