# Local operations and release limits

Use `D:\ChatGPT\AI-Marketing` as the working directory and `D:\Codex-temp\signal-java` for task logs/runtime copies. Do not move work back to the old OneDrive path. The active runtime is Java; `legacy-python` is an archive.

## Services and configuration

`docker compose up -d --build` runs PostgreSQL, the Java web process and the same codebase as a worker. The web process has no Gemini credential. A worker receives it explicitly through Compose environment mapping. Default loopback ports: web 8095; PostgreSQL 55436. The performance profile adds Squid, sandboxed Chromium/Lighthouse, and a fixed-route gateway on loopback 8096. None of these helpers receives Gemini credentials.

`application.yml` explicitly maps supported variables. Settings are validated at startup. Production mode rejects missing egress attestation, insecure session cookies and the development/blank database password. This is a guard, not proof of a secure deployment. Configure actual TLS/reverse proxy/cookie behavior, unique passwords, access boundaries and reviewed egress before a production run. Current Compose is for controlled local use; remove local debugging database/gateway ports for deployment.

Operational defaults: maximum 25 HTML pages, 150 internal destinations, 220 requests, depth 3, 240 seconds/audit, absolute 12 seconds/fetch, 2 MiB wire/decompressed bodies, five redirects, eight sitemap files/depth two/2,000 URLs. DNS has two active lookup slots and four queued entries, with two-second caller waits. HTTP pooling caps eight total/two per route. Fetches per audit are sequential; two audits are admitted globally. Per-origin database reservations space requests 600 ms apart. A 429 pauses the origin, bounded to one minute; date-form Retry-After is not fully interpreted.

Database jobs use transactional claims and UUID fencing. Worker heartbeats extend 90-second leases every ten seconds. Measurement checkpoints save pages, discovered destinations, frontier and attempted work; lease recovery reuses completed pages. Requests interrupted before a checkpoint may repeat. Robots/sitemap and browser phases may be rerun after a crash; phase-level recovery is less granular than page recovery. At-least-once processing is intentional. Cancellation invalidates lease ownership; a bounded in-flight network/browser operation may finish before stopping, without permission to overwrite the saved cancellation.

Gemini jobs are separately single-flight and reserved in PostgreSQL. Local limits default to two/minute, twenty/day, 8,000 estimated input tokens/minute and 60,000 total/day. Native provider usage is recorded; uncertain reservations stay conservative and require an operator review, not automatic reset/retry. One-minute shared failure cooldown is a simple circuit policy, not a sophisticated adaptive breaker. The verification run used a one-generation daily ceiling. Actual account/project quotas and free-tier eligibility remain an owner check.

## Verify browser network isolation

```powershell
docker compose --profile performance up -d proxy browser lab-gateway
Get-Content .\scripts\verify_egress.mjs -Raw | docker exec -i signal-java-browser-1 node --input-type=module
Get-Content .\scripts\verify_sandbox.mjs -Raw | docker exec -i signal-java-browser-1 node --input-type=module
```

Observed private/loopback/metadata requests returned proxy 403, public example.com returned 200, direct public TCP was blocked, and namespace/Seccomp-BPF sandboxing was enabled. No `--no-sandbox` fallback exists. Browser subresource proxy restrictions are inherited from the fixed proxy and internal network; hostile service-worker/WebRTC/redirect/DNS-rebinding combinations still need a broader adversarial review. Do not equate this smoke check with a completed production security assessment.

The Java fetcher validates syntax and every redirect; its connection DNS resolver validates every resolved address before returning it to Apache's connection manager, preserving original host/TLS verification. Mixed private/public answer sets are rejected. System resolver caching is an operational consideration. Controlled rebinding tests against a dedicated DNS server and all platform-specific resolver forms are not yet verified.

## Health, logs, stop and restart

Liveness/readiness: `/actuator/health/liveness`, `/actuator/health/readiness`. PostgreSQL availability contributes to readiness; optional AI failure does not stop measurements. `/admin` and Actuator metrics require an admin account. Queue depth, active jobs, finished jobs and job durations have bounded labels. Full observability of every fetch byte/phase/cache outcome remains future work.

Native logs are `application.log` and `application-error.log` under the task temp folder. Compose uses `docker compose logs web worker`. Diagnostics log safe classifications/job IDs, not raw provider payloads or keys. Requests receive correlation IDs. Prompt/completion logging stays off. Do not enable SDK wire logging with secrets present.

`docker compose stop web worker` sends JVM termination and allows bounded scheduler shutdown. Completed reports and JDBC sessions survive restart. `docker compose up -d web worker` resumes workers. Force-killed measurement jobs become claimable after their lease expires. Native helper processes have a PID file in task temp; confirm it belongs to Signal before stopping it. Abrupt Windows termination relies on lease recovery rather than a fabricated graceful-shutdown guarantee.

## Backup and restore

```powershell
docker compose exec -T db pg_dump -U signal -d signal_java -Fc -f /tmp/signal.dump
docker compose cp db:/tmp/signal.dump 'D:\Codex-temp\signal-java\signal.dump'
docker compose exec -T db createdb -U signal signal_restore_review
docker compose exec -T db pg_restore -U signal -d signal_restore_review /tmp/signal.dump
docker compose exec -T db psql -U signal -d signal_restore_review -c 'select count(*) from audits;'
```

A basic restore was actually executed into `signal_java_restore` and returned one saved audit. Protect backups: they contain accounts, hashes and report evidence. Test restoration beyond row counts before production, and automate encrypted off-host retention. Never run restore over the live database without a separate explicit plan.

Reports are retained 30 days by default, with the same lifetime for their idempotency keys. Terminal old reports are cleaned hourly. Successful advice caches expire after seven days; origin/login state is pruned; reservations remain for 32 days for quota/audit purposes. Owner-authorized deletion invalidates queued work. The retention/deletion jobs need broader outage/concurrency testing; no external backup deletion is implied.

## Production release blockers

Complete adversarial egress/DNS tests, sustained multi-process crash/load/outage tests, browser isolation/subresource review, dependency/container vulnerability triage, TLS and secret lifecycle setup, off-host backup monitoring, full accessibility review and operator controls for uncertain calls. Current limited local evidence does not prove every failure path, malicious website or operational condition. Public deployment and repository publishing were not performed.
