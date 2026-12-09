# Crawlexa

**A Java website-audit service that crawls a public site within strict limits, stores page-level SEO evidence, scores it with transparent rules, and can ask Gemini to explain only the issues it actually measured.**

![Java 21](https://img.shields.io/badge/Java-21-orange) ![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F) ![Spring AI 1.1](https://img.shields.io/badge/Spring_AI-1.1-6DB33F) ![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-blue) ![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)

![Crawlexa home: start an audit from a URL](reports/java-ui/home-desktop.png)

## What it does

Give Crawlexa a URL. A background worker crawls a bounded sample of the site (by default 25 pages, depth 3, 220 requests, 240 seconds), respecting `robots.txt` and spacing requests per origin. It records evidence for every check, scores eight metric groups, and shows a report you can drill into and export as JSON or CSV. Gemini advice is optional, requested explicitly after measurement, and cannot change a single number.

| Metric group | What is checked |
|---|---|
| Titles and descriptions | Presence and length (title 30 to 60, description 70 to 160 code points) |
| Broken internal links | Confirmed final 4xx/5xx among verified internal destinations |
| Crawl access and indexing | `robots.txt`, meta robots and `X-Robots-Tag` |
| Canonical consistency | Canonical tags against the fetched URL |
| Browser performance | Lab LCP and CLS from an isolated Lighthouse container (optional) |
| Main headings | One clear H1 per page |
| Image alternative text | Missing `alt` attributes (empty decorative `alt` is not penalized) |
| Sitemap health | Sitemap fetch/parse, and sampled coverage of audited pages |

Each group scores `100 × passing / (passing + failing)` checks; unknowns never pass, and every score is shown with its completeness. Full definitions: [docs/METRICS.md](docs/METRICS.md).

## A real result

An audit of `https://plausible.io/` on 2026-11-28 (8-page verification sample, so the scores are marked provisional):

| View | Score | Groups measured | Check completeness |
|---|---:|---:|---:|
| Core, groups 1 to 5 | 83.75 | 5/5 | 93.59% |
| Extended, groups 1 to 8 | 77.34 | 8/8 | 91.92% |

Titles/descriptions scored 18.75 and image alt text 0 (every inspected page had at least one image without `alt`); the other six groups scored 100. Homepage lab LCP was 1,288 ms with CLS 0. Gemini (`gemini-3.1-flash-lite`) produced two validated actions using 557 tokens. Details, caveats and the full stored JSON: [RESULTS.md](RESULTS.md).

<p>
  <img src="reports/java-ui/report-desktop.png" alt="Audit report with scores and findings" width="68%">
  <img src="reports/java-ui/live-mobile.png" alt="Live audit on a 390px mobile screen" width="28%">
</p>

## How it is built

One modular Spring Boot application runs as a **web** process (Spring MVC, Thymeleaf, Spring Security) and a **worker** process. PostgreSQL is the queue and the source of truth; JDBC keeps locking explicit.

- **Durable jobs:** creating an audit commits it before returning `202`; an `Idempotency-Key` makes retries safe. Workers claim jobs with `FOR UPDATE SKIP LOCKED`, lease UUIDs with heartbeats and fenced writes, and checkpoint pages and the crawl frontier so expired work can resume.
- **Safe fetching:** URL policy blocks private and loopback targets, DNS resolution is bounded, redirects (5), body size (2 MiB) and per-fetch deadlines (12 s) are capped.
- **Isolated browser:** Lighthouse runs in a separate container on an internal network behind a public-only Squid proxy, with no application secrets, a non-root user and dropped capabilities.
- **Guarded AI:** Spring AI `ChatClient` with Gemini; a free-model allow-list with no paid fallback, one attempt per request, local rate and token ceilings, and output validation against finding IDs (no invented URLs or numbers). Advice is cached for seven days per evidence version.
- **Accounts:** no public registration. BCrypt passwords, sessions in PostgreSQL, CSRF on every mutation, reports scoped to their owner.

Design decisions are recorded in [DECISIONS.md](DECISIONS.md); configuration, backups and production limits in [docs/OPERATIONS.md](docs/OPERATIONS.md).

## Run it

Needs Docker with Compose. From the repository root:

```sh
cp .env.example .env
# Set POSTGRES_PASSWORD, plus CRAWLEXA_ADMIN_EMAIL and CRAWLEXA_ADMIN_PASSWORD (12 to 72 characters).
# The first administrator is created only when the database has no accounts.
docker compose up -d --build db web worker
```

Open http://127.0.0.1:8095/login and sign in with the administrator you chose. To add more users:

```sh
docker compose run --rm -it web --signal.create-user=you@example.com --signal.worker=false --server.port=0
```

Add `--signal.member` to create a non-admin member. Gemini and browser performance stay off until you configure them; see [docs/OPERATIONS.md](docs/OPERATIONS.md) for the egress and sandbox checks required before `PERFORMANCE_ENABLED=true`, and [docs/WINDOWS_AND_HOSTING.md](docs/WINDOWS_AND_HOSTING.md) for Gemini setup, the native Windows workflow and a Render Blueprint (`render.yaml`) for a hosted demo.

> **Known issue:** in the author's last Windows session the Compose `web`/`worker` pair became unhealthy and the verified demo ran the same JAR natively instead. Compose itself validates (`docker compose config --quiet`), but the full Compose stack has not been re-verified since. If the worker misbehaves, follow the native steps in [docs/WINDOWS_AND_HOSTING.md](docs/WINDOWS_AND_HOSTING.md).

## API

All routes need a signed-in session; mutations also need the CSRF header. The [OpenAPI contract](src/main/resources/openapi.yaml) is served at `/api/v1/openapi.yaml` after login.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/audits` | Start an audit (`Idempotency-Key` required), returns `202` |
| GET | `/api/v1/audits/{id}` | Stage, status and report |
| GET | `/api/v1/audits?page=0` | Your audits, paginated |
| POST | `/api/v1/audits/{id}/cancel` | Cancel |
| POST | `/api/v1/audits/{id}/recommendations` | Ask Gemini to explain measured issues |
| GET | `/api/v1/audits/{id}/export?format=json\|csv` | Export (CSV guards against spreadsheet formulas) |
| DELETE | `/api/v1/audits/{id}` | Delete |

Health: `/actuator/health/liveness` and `/actuator/health/readiness`.

## Tests

With JDK 21 and Docker (the integration tests use Testcontainers PostgreSQL 17; H2 is never substituted):

```sh
./mvnw test                               # unit tests and controlled HTTP/provider fixtures
./mvnw verify -Dsignal.browser=true       # plus PostgreSQL, concurrency and real-browser UI tests
```

Normal tests never call Gemini or real websites. Spotless and JaCoCo run in `verify`.

## Verification status

| Check | Status |
|---|---|
| Full suite: 90 unit/provider + 18 PostgreSQL/integration/browser tests | PASS, 108 tests, 0 failures, run locally on Windows on 2026-11-29 ([VERIFICATION.md](VERIFICATION.md)) |
| Live audit of plausible.io with Lighthouse and one real Gemini call | PASS, 2026-11-28 ([RESULTS.md](RESULTS.md)) |
| Eight negative API checks (bad scheme, loopback, missing key, missing CSRF, unknown ID, bad UUID, bad export, no session) | PASS, 2026-11-29 |
| Continuous integration | None: there is no GitHub Actions workflow, so results above are from the author's machine |
| Compose `web`/`worker` stack end to end | NOT RE-VERIFIED (see known issue) |
| Hosted Render deployment | NOT DEPLOYED (the blueprint passes schema validation only) |

## Limitations

This is a verified assignment project, not a production-readiness certification. Still open: adversarial DNS and browser-egress review, broader recovery, load and exception testing, a formal accessibility review, image and toolchain vulnerability review, TLS and backup automation, and operator controls for uncertain AI reservations. Fetches inside one audit are deliberately sequential. Performance is a single lab run per qualifying page, not field Core Web Vitals.

## More

[Results](RESULTS.md) · [Verification](VERIFICATION.md) · [Decisions](DECISIONS.md) · [AI usage](AI_USAGE.md) · [Metrics](docs/METRICS.md) · [Operations](docs/OPERATIONS.md) · [Manual testing](docs/MANUAL_TESTING.md) · [Demo outline](docs/DEMO.md) · [Learning notes](docs/LEARNING.md)

An earlier Python version and its evidence are kept in [legacy-python/](legacy-python/); it is not part of the Java build.
