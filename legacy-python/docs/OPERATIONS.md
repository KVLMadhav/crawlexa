# Local operations

Compose starts the database, applies Alembic migration 0001, then starts web and
worker. The database uses a durable volume. Run a second worker with
`docker compose up -d --scale worker=2` if needed; PostgreSQL still caps active jobs
at two. Do not scale the credential-free browser service without retaining the
database session-lock coordination in the measurement adapter.

Liveness means the web process responds. Readiness checks the database and expected
migration; Gemini availability is deliberately independent. Workspace shows queue
states, recent model attempts, conservative reservations, provider usage when known,
worker heartbeat and pool pressure. HTTP polling backs off and stops while the page
is hidden. There is no full monitoring/alerting stack or promised availability SLA.

Leases last 45 seconds and extend every ten seconds. A stopped worker's job can be
reclaimed only after expiry, with a new fencing token. Stale writes fail. Reports are
snapshot replacements under the fenced job transaction; audit and job uniqueness
prevent duplicate records. When a replacement temporarily has less evidence, earlier
measurements are retained and marked provisional. Cancellation is checked between
fetches and by heartbeat. A generation already accepted by Gemini cannot be undone.

Provider reservations are acquired transactionally before dispatch. No generation
retry is automatic. Calls unresolved after 90 seconds become uncertain, keep their
capacity and block new generations across the workspace. After reviewing the Google
project's usage and confirming the request is no longer in flight, an administrator
may run:

```powershell
docker compose exec web python -m app.cli resolve-call CALL_ID --reason "Provider review completed; usage unavailable" --confirm-provider-reviewed
```

This is a local trusted-operator CLI, not a user API. It closes the concurrency hold,
records the reason and retains conservative daily tokens/attempts until the provider
day expires. It does not trigger a retry. The user must explicitly request advice again.
Do not clear rows or rotate keys to circumvent provider quotas. All workers/keys for
the same Google project must share this database and `LLM_PROJECT_SCOPE`.

`docker compose exec web python -m app.cli cleanup` removes finished reports older
than retention and expired sessions. Report deletion is authorized and requires typed
confirmation in the UI. Active reports must be cancelled and settled first. Quota
ledger/cache retention is separate; automatic pruning of old quota/cache rows remains
unimplemented, so administrators must monitor database growth.

## Backup and restore

Backups include password hashes and audit URLs. Keep them outside Git, restrict file
permissions, and use encrypted storage. `.env` and provider keys are not database rows;
back them up separately using the owner's secret store. Sessions should not be restored
for production use. Commands below use PostgreSQL tools inside the database container,
avoiding PowerShell binary-output corruption:

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
docker compose exec -T db pg_dump -U signal -Fc --exclude-table-data=sessions -f /tmp/signal-backup.dump signal
$dbContainer = docker compose ps -q db
docker cp "${dbContainer}:/tmp/signal-backup.dump" 'D:\Codex-temp\signal-backup.dump'
icacls 'D:\Codex-temp\signal-backup.dump' /inheritance:r /grant:r "$($env:USERNAME):(R,W)"
```

Test a restore in a separately named empty database before replacing anything:

```powershell
docker compose exec -T db createdb -U signal signal_restore_check
docker compose exec -T db pg_restore -U signal --no-owner --exit-on-error -d signal_restore_check /tmp/signal-backup.dump
docker compose exec -T db psql -U signal -d signal_restore_check -c 'SELECT count(*) FROM audits;'
```

Do not restore over a running database. During a real recovery stop web/worker,
restore to a new database, point DATABASE_URL to it, revoke restored sessions, inspect
jobs/model-call uncertainty, run readiness and verify an owned report before reopening.
Restore testing and its actual evidence are recorded in VERIFICATION.md.

## Network boundaries and limits

HTTP requests have explicit timeout, byte, redirect and request limits; unexpected
HTTP compression is rejected instead of decompressed without a bound. Sitemap gzip
has a separate decompression ceiling and no trailing concatenated members. XML DTDs,
entities and external resolution are disabled. Robots 404/410 allows crawl; 401/403
denies it; transient/malformed robots is unknown and content is not fetched. Requests
honor integer Crawl-delay and Retry-After within the audit deadline. Each audit fetches
sequentially; the two-worker deployment provides at most two requests to one origin.
Shared spacing prevents each process independently ignoring the origin's delay.

The isolated lab has separate observed caps: 180 requests, 25 MiB received, 70 seconds,
1.5 GiB memory, two CPUs and 192 processes. Measurement service concurrency is one,
and PostgreSQL's session lock covers multiple workers. The main navigation is restricted
to the already approved URL; extra redirects fail closed. All network egress uses the
proxy; direct public TCP was tested blocked. CDP counters are not a proof that every
worker/OOPIF/WebRTC channel has been exhaustively budget-tested. Broader adversarial
testing and an independent egress review are required before production release.

No host filesystem or secret mounts exist in the browser service. The copied seccomp
profile permits user namespace creation plus sandbox chroot; Docker capabilities stay
dropped, no-new-privileges stays on, and Chrome's sandbox remains enabled. Squid IPv4
rules intentionally cover mapped IPv4 destinations; blocking the whole mapped range
would also block normal public IPv4 traffic in Squid.

OS image tags and apt packages can change on rebuild. Python/npm dependencies are
locked, and verified container versions are recorded, but fully reproducible OS
rebuilds still require snapshot repositories and pinned base-image digests.
