# Verification and remaining work

Local evidence recorded on 2026-11-28. This is an engineering status report, not an
official evaluation score or a claim of production readiness.

## Checks actually run

| Check | Result and scope |
|---|---|
| pytest with explicit PostgreSQL test URL | Final rectification rerun: 56 passed in 69.87 seconds. An earlier run passed in 19.41 seconds; elapsed time varied. No live Gemini or arbitrary-site calls in normal tests. |
| PostgreSQL correctness | Dedicated disposable schemas tested idempotency races, body conflicts, distinct intended requests, concurrent claims, SKIP LOCKED, active capacity, lease recovery/fencing, cancellation, ownership, CSRF and CSV export escaping. Separate Python processes also tested same-intent creation. |
| Metric/security fixtures | Boundary lengths, duplicate/empty tags, entities/Unicode, base URLs, link referrers, HTTP errors/timeouts/redirects, directives, canonicals, headings, alt attributes, sitemaps, XML/gzip limits, sampled coverage, unknown/N/A/zero arithmetic, DNS answers and private redirects. |
| Gemini mocks | Grounded schema validation, rejected finding IDs/claims, blank key, usage metadata, cache, atomic reservations, single-flight and uncertainty holds. These do not prove real provider access. |
| Real authenticated audit | Plausible audit c48ef83f-a3f6-498b-97d4-03e7e1979e35: 8 HTML pages, 40 destinations, 45 crawler requests, 73.724 seconds. Core 83.75 and extended 87.28; both provisional. See RESULTS.md and raw JSON. |
| Real Lighthouse | Three successful one-run mobile lab samples. LCP 1537.5, 904.354 and 901.91 ms; CLS 0 for each. Not field data or stable statistics. |
| Real browser UI | Sign-in, saved reports, eight groups, basic keyboard focus, admin access, desktop 1440px/tablet 768px/mobile 390px, no horizontal page overflow, no JavaScript errors in the exercised flow. Screenshots under reports/screenshots. |
| Chromium sandbox | chrome://sandbox reported namespace, PID/network namespaces, Seccomp-BPF and TSYNC enabled for the non-root container. No --no-sandbox fallback. |
| Basic network egress | Proxy returned 403 for loopback, private, metadata, IPv6 loopback and mapped loopback; public example.com returned 200. Direct browser-container public TCP was blocked. This is not exhaustive adversarial assurance. |
| Compose/migrations | Fresh Compose database migrated to 0001; web readiness became healthy; web, worker, database, proxy and browser started locally. PostgreSQL 17.11. |
| Basic restore | pg_dump custom-format backup excluding sessions restored with pg_restore --exit-on-error into a separately named empty database. The restored snapshot contained 3 audits and 1 user, matching the source snapshot. No replacement of the running database. |
| Dependency scan | Initial local scan found vulnerabilities in old pip 24.0. After upgrade to pip 26.3, pip-audit --local reported no known vulnerabilities. This does not audit every container OS package or prove application security. |
| Static checks | Ruff lint and format checks passed; mypy reported no issues in 17 application source files. |
| Latest image refresh | Rectification-time Buildx/Compose rebuild attempts stalled before completing. Task-owned build clients were stopped; Docker Desktop and running services were left intact. Exact current source-to-image synchronization is not verified. Earlier live/UI evidence remains valid for the image exercised then. |

The verification log files are retained under `D:\Codex-temp\ai-marketing`. Public
results and representative screenshots are in this repository. Private credentials,
sessions and database backups are not committed.

## Reproduce the final checks

From `D:\ChatGPT\AI-Marketing`, using the environment created in README.md:

```powershell
$env:SIGNAL_TEST_DATABASE_URL='postgresql+psycopg://signal:signal-local-only@127.0.0.1:55435/signal'
.\.venv\Scripts\pytest.exe -q
.\.venv\Scripts\ruff.exe check app tests scripts
.\.venv\Scripts\ruff.exe format --check app tests scripts migrations
.\.venv\Scripts\mypy.exe app
.\.venv\Scripts\pip-audit.exe --local
```

The explicit test URL is required for PostgreSQL tests. Without it those checks are
skipped, not verified. The test database must be reachable; tests isolate their own
UUID schemas and never truncate application tables.

## Acceptance status

| Area | Status | Practical limit |
|---|---|---|
| Deterministic metrics, scores, API and saved reports | Verified locally for recorded fixtures and live sample | Bounded HTML scope; partial coverage stays provisional. |
| Durable jobs and transactional idempotency | Verified locally for exercised races and lease recovery | Full process-termination/failover fault matrix not completed. |
| Gemini adapter, caching and budget controls | Implemented; mocked behavior verified | Real owner-key request, account quota/model confirmation and all provider error variants still pending. |
| Interface design | Verified locally for exercised viewports/flow | Full screen-reader, zoom, contrast automation and every error/reconnect state not exhaustively reviewed. |
| Security | Implemented with targeted local checks | Exhaustive browser worker/OOPIF/WebRTC egress and aggregate-budget tests need independent review. Production startup intentionally blocked. |
| Operations | Migration/startup/basic restore verified locally | Formal graceful-shutdown, worker-kill recovery, sustained-load profiling, alerting and automated quota/cache-ledger retention remain incomplete. |
| Reproducibility | Python/npm dependencies locked | Base-image digests and OS snapshot packages not fully pinned for identical future rebuilds. |
| Owner decisions and independent verification | Requires owner action | Complete docs/OWNER_CHECKLIST.md; do not substitute generated claims. |
| Recorded owner demo | Requires owner action | Outline exists; genuine 2–5 minute recording does not. |
| Public deployment | Not performed | No publication or production release authorized. |

The 73.724-second live sample is one observed run, not a throughput benchmark. No
claim of superiority over another repository's runtime follows from these checks.
