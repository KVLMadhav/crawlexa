# Run Crawlexa and test it yourself

Use **PowerShell 7 (`pwsh`)**. Work in `D:\ChatGPT\AI-Marketing`. This guide covers the implemented application and explicitly identifies checks that need fixtures or remain unverified. Do not treat every requirement in the original expanded brief as an implemented feature.

The app is now **Crawlexa**, with refreshed sign-in, audit, report and workspace screens. Use the same local address and existing account. Current helper commands use Crawlexa names; aliases keep earlier commands working. New exports use the `crawlexa-` filename prefix; historical saved exports keep their original names.

## Recommended quick start on this machine — 29 November 2026

The verified native application is at **http://127.0.0.1:8099/**. This avoids the unhealthy old Docker worker while retaining the existing PostgreSQL database, accounts and browser isolation. Use this route first:

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
.\scripts\start-manual.ps1
Invoke-RestMethod -NoProxy 'http://127.0.0.1:8099/actuator/health/readiness'
.\scripts\local-login.ps1 -Port 8099
Start-Process 'http://127.0.0.1:8099/login'
```

Sign in as `owner@signal.local` using the copied password. The launcher reuses an already-healthy process. A new launch uses 8 pages / 40 destinations / 80 requests, with AI disabled by default. It does not start the old Docker web/worker or restart Docker Desktop. The original Docker port **8095 is not the recommended working address for this follow-up**.

The browser/API examples below use **8099**. Docker-specific launch instructions identify their separate **8095** port. Use `Connect-Crawlexa -UseLocalReviewAccount -BaseUrl 'http://127.0.0.1:8099'` for the API helper. Earlier Docker failures remain documented below as recovery history, not as the current successful native baseline.

To change settings or enable AI, first finish/cancel important audits, run `.\scripts\stop-local.ps1`, then launch again with the required private configuration. The stop helper checks the recorded process is a task-owned runtime JAR; it never stops the database. Native termination relies on leases for unfinished jobs, so use it after important work ends.

```powershell
# After important audits finish, for one explicit AI test:
.\scripts\stop-local.ps1
. .\scripts\configure-gemini.ps1
$env:LLM_PROVIDER_LIMITS_VERIFIED='true'  # after checking your actual free-tier/project limits
.\scripts\start-manual.ps1 -EnableAI
```

That mode defaults to one generation/day unless you already supplied a stricter/verified allowance. Existing saved advice needs no new generation. Do not repeatedly click a provider retry to diagnose infrastructure.

## 1. Understand the two launch routes

The quick start above is the verified native route: Java runs on Windows at **8099**, using the existing PostgreSQL/proxy/browser/gateway containers. No new database or project copy is created.

Docker Compose normally exposes **8095**, but its old web/worker became unhealthy during this follow-up. Docker reported a zombie worker; a recovery worker was also tried and then stopped. Neither is needed for native testing. Their failed Books/Internet runs are retained in `reports/manual-tests/observed-baselines-20261128.json`; they are superseded by the successful native captures. Unknown robots permission in those failures was not proof of a site's Disallow rule.

Compose now enables an init process for web/worker/browser. New application database connections set `idle_in_transaction_session_timeout` to 30 seconds to bound abandoned claim transactions. Docker web/worker must be recreated after the engine is healthy to receive these changes. Recreating containers can reload private environment settings, so follow the configuration instructions below before using that alternative. Do not start a second worker with different sampling limits while comparing website reports.

Troubleshoot the native route with:

```powershell
Get-Content 'D:\Codex-temp\signal-java\application.log' -Tail 50
Get-Content 'D:\Codex-temp\signal-java\application-error.log' -Tail 30
docker compose --profile performance ps
Test-NetConnection 127.0.0.1 -Port 8099
```

A running container is not enough: readiness and a login request must work, and a queued job must actually progress. Do not create repeated jobs to diagnose startup. No Docker Desktop restart or database-volume deletion is needed for the recommended route.

## 2. Build or install afresh — a different path from starting

### Native Java fallback when the Docker worker is unhealthy

The same Java application can use the existing PostgreSQL and isolated browser containers while running directly on Windows. Use port **8099** to avoid the Docker web port. Do not leave another healthy measurement worker active during a scope-comparison test; the global limits remain shared but its configuration may differ.

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
$env:JAVA_HOME='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
docker compose --profile performance start db proxy browser lab-gateway
# Stop the task-owned recovery worker if it is running and has no important active work.
docker stop --timeout 10 signal-java-worker-recovery
$env:WORKER_ENABLED='true'
$env:LLM_ENABLED='false'           # measurements first; no provider generation
$env:PERFORMANCE_ENABLED='true'
$env:PERFORMANCE_URL='http://127.0.0.1:8096'
$env:EGRESS_VERIFIED='true'        # only for the already-checked local browser setup
$env:MAX_PAGES='8'
$env:MAX_DESTINATIONS='40'
$env:MAX_REQUESTS='80'
.\scripts\start-local.ps1 -JavaHome $env:JAVA_HOME -Port 8099
.\scripts\local-login.ps1 -Port 8099
Start-Process 'http://127.0.0.1:8099/login'
```

This uses the same database/account/reports, not an independent project copy. It launches a runtime JAR copy so the build artifact is not locked. Check `http://127.0.0.1:8099/actuator/health/readiness` and the task-temp application logs before auditing. A healthy process on the requested port is reused; an occupied but unhealthy port produces an error. If a build is needed, use the JDK/Maven commands in section 11 first. To activate AI later, configure it privately in the shell before launching a new process. Native Spring Boot does not automatically read `.env`.

For the API helper on this port:

```powershell
. .\scripts\manual-api.ps1
Connect-Crawlexa -UseLocalReviewAccount -BaseUrl 'http://127.0.0.1:8099'
# Capture without any provider call:
.\scripts\capture-manual-baselines.ps1 -UseLocalReviewAccount -BaseUrl 'http://127.0.0.1:8099'
```

Use 8099 for the native browser/API checks below. Compose web uses 8095 after its worker is healthy.

For rebuilding changed source:

```powershell
docker compose build web worker
docker compose up -d db web worker
docker compose --profile performance up -d proxy browser lab-gateway
```

`up` can recreate changed containers and reloads configuration from your current shell/`.env`; it can therefore disable Gemini if its secret was present only in the previous container environment. Configure it privately again before recreating the worker when AI is needed. Do not overwrite your existing `.env` with `.env.example`.

On a genuinely new installation only: copy `.env.example` to `.env`, choose a PostgreSQL password before first initialization, then build/start the services. Create a private account with:

```powershell
docker compose run --rm -it web --signal.create-user=you@example.com --signal.worker=false --server.port=0
```

Use a password of 12–72 characters. Add `--signal.member` for a member account. Changing POSTGRES_PASSWORD on an existing database volume does not change its stored PostgreSQL password; do not do that as a routine testing step.

### Enable real browser measurements

The existing setup was tested with the isolated browser. If creating a new worker:

```powershell
docker compose --profile performance up -d proxy browser lab-gateway
Get-Content .\scripts\verify_egress.mjs -Raw | docker exec -i signal-java-browser-1 node --input-type=module
Get-Content .\scripts\verify_sandbox.mjs -Raw | docker exec -i signal-java-browser-1 node --input-type=module
$env:EGRESS_VERIFIED='true'       # only after the checks succeed
$env:PERFORMANCE_ENABLED='true'
# Configure Gemini first if you want to preserve AI through this recreation.
docker compose up -d --force-recreate worker
```

Expected isolation smoke checks: private/metadata URLs rejected by proxy 403, public example.com accessible, direct public TCP blocked, namespace/Seccomp sandbox enabled. Browser failure is UNKNOWN performance, not a fabricated value or zero. See OPERATIONS.md for the limits of these smoke checks.

During this follow-up, the old browser could not launch Chromium. Recreating only `browser` applied `init: true`; restarting only `lab-gateway` refreshed its cached upstream address. After those changes and repeated isolation checks, a direct real lab measurement succeeded. If you later recreate the browser and see gateway `Host is unreachable`, wait for browser health, then use `docker compose --profile performance restart lab-gateway` and check `http://127.0.0.1:8096/health`. Do this only between important lab runs. Earlier saved audits retain their original UNKNOWN values; a new measurement does not rewrite them.

### Enable Gemini privately, only when testing AI

```powershell
. .\scripts\configure-gemini.ps1
# Check this project's actual free-tier/model allowances in AI Studio first.
$env:LLM_PROVIDER_LIMITS_VERIFIED='true'
docker compose up -d --force-recreate worker
```

The dot followed by a space matters: `. .\scripts\configure-gemini.ps1` keeps the environment in your current shell. Use the secure prompt; never add the key to commands, browser code, source or test screenshots. The supported allow-listed model is `gemini-3.1-flash-lite`; there is no paid fallback. Fresh generation uses quota. The existing verification worker had a conservative **one-generation/day** ceiling; QUOTA_LIMIT can therefore be the correct result. Do not delete reservations to bypass it. The provider accounting day resets at midnight Pacific, not midnight India time. Recorded saved advice can be viewed without generation.

## 3. Website examples and expected outputs

Open [MANUAL_EXPECTED_RESULTS.md](MANUAL_EXPECTED_RESULTS.md) before running a website. It contains measured eight-group scores, exact report IDs, request counts, evidence to inspect and saved JSON links for:

- **Books to Scrape:** `https://books.toscrape.com/` — metadata, relative links, H1, images and sampling limits. Homepage title `All products | Books to Scrape - Sandbox` has 40 code points; H1 is `All products`.
- **The Internet:** `https://the-internet.herokuapp.com/status_codes` — confirmed 404/500 destinations with their referring page. The title `The Internet` has 12 code points and fails this project's title range. The visible Status Codes heading is not an H1.
- **Plausible:** `https://plausible.io/` — canonical/sitemap evidence and missing image-alt findings. The historical report also preserves real Gemini advice and a successful lab measurement.

The new native measurements use **8 pages / 40 destinations / 80 maximum requests**, depth 3, **no entered exclusions**, AI not requested. The historical Plausible reference used exclusions `/login, /register, /docs, /blog`; compare its own stored configuration. Scores are bounded-sample observations, not promises for a future crawl or whole-site conclusions. `PARTIAL` is a useful terminal report, distinct from `FAILED / NO_HTML_MEASURED`.

To save your own three-site comparison (no Gemini generation):

```powershell
.\scripts\capture-manual-baselines.ps1 -UseLocalReviewAccount -Urls @(
  'https://books.toscrape.com/',
  'https://the-internet.herokuapp.com/status_codes',
  'https://plausible.io/'
)
```

The helper runs sequentially and saves full JSON plus `summary.json` under `reports/manual-tests/<UTC timestamp>`. It persists the submission key and audit ID before waiting. A timeout does not justify submitting the same job with a new key. Use `-ResumeAuditIds @('<saved-id>') -Urls @()` to resume polling/export without creating new work. Performance failure stays UNKNOWN with a null score and an error reason; it never becomes an invented zero/100.

### Stable negative input examples

| Input | Expected behavior |
|---|---|
| `file:///private`, `ftp://example.org/` | API 422 invalid input; no audit job created |
| `http://127.0.0.1/`, `http://localhost/` | API 422 unsafe/private destination; no crawl |
| `http://169.254.169.254/` | API 422 metadata/link-local address blocked |
| `https://example.org:8443/` | API 422 nonstandard port rejected |
| `https://user:password@example.org/` | API 422 embedded credentials rejected |
| `https://manual-signal-test.invalid/` | Usually accepted as a syntactically valid URL, then asynchronous failure/unknown evidence and NO_HTML_MEASURED if no HTML was obtained; not a successful perfect audit |

Browser HTML validation may reject malformed input before any HTTP request. Use the API helper below to distinguish browser validation from server validation. DNS/platform errors are not confirmed HTTP broken links.

## 4. Main browser journey — record PASS / FAIL / NOT TESTED

Use a new test audit for changes, cancellation and deletion; preserve the saved Plausible reference. In DevTools → Network, filter by `/api/v1/audits` to inspect requests.

| ID | Action | Expected result |
|---|---|---|
| UI01 | Sign in with correct account | Audit home and recent history open |
| UI02 | Use an incorrect password once | Clear generic login failure; no account/session granted |
| UI03 | Open report URL in private/incognito window | Login required; API requires authentication |
| UI04 | Leave URL empty, then enter malformed text | Visible/browser validation; no created job |
| UI05 | Submit a public test URL once | One POST returns 202 with durable ID/Location; browser opens its report |
| UI06 | Refresh while queued/running | Same audit ID; no extra audit creation POST |
| UI07 | Watch progress | Actual stage/counts change; no invented percentage |
| UI08 | Open each of the eight metric groups | Summary counts and expandable observed evidence |
| UI09 | Select Needs attention, Unverified, Advisory, Passed | Only the matching check status appears inside groups; totals/scoring do not change |
| UI10 | Expand Inspect evidence | Finding ID, affected page and supporting data are readable; untrusted strings stay text |
| UI11 | If a group has >25 matching checks, click Show more | Additional check rows appear without another crawl |
| UI12 | Export JSON and CSV | Downloads open, identify the same audit; JSON has report/metrics/links; CSV has finding_id, metric, status, severity, url, message, evidence |
| UI13 | Compare page/UI counts with export | Same saved evidence; exports do not call Gemini |
| UI14 | Go home and reopen a saved report | History order newest first; opening does not crawl again |
| UI15 | Click Fresh audit | New ID/new intended submission, same website; it is additional work |
| UI16 | Cancel a queued/running test audit | CANCELLED; useful previously checkpointed evidence remains; late worker writes do not change it back to completed |
| UI17 | Temporarily set DevTools network Offline while polling, then Online | Clear reconnect feedback; saved ID survives; no duplicate creation; refresh if needed |
| UI18 | Use 390px viewport and keyboard Tab/Shift+Tab/Enter | No horizontal page overflow; labels, visible focus, expandable summaries and controls usable |
| UI19 | Open Manage this saved report, type wrong confirmation | Deletion does not occur |
| UI20 | Type DELETE on a disposable test report and delete | Report removed from history; previous URL/API no longer gives access |
| UI21 | Sign out | Protected pages require authentication again |

Do not judge a cancellation race by a test that finished before you clicked. To guarantee a queued state for manual cancellation, see the worker controls below. History pagination needs more than twenty saved audits; do not create that many real-site audits just for pagination.

## 5. Verify every metric independently

Use View page source / DevTools for static HTML. The app does not discover every browser-generated link or element.

| Group | Your independent check | Correct interpretation |
|---|---|---|
| 1 Metadata | Compare stored title/description text, declaration counts and character counts with source | Title 30–60; description 70–160 inclusive. Entity decoding + whitespace collapse + code-point count. Empty/duplicate/out-of-range fail. These are assignment conventions. |
| 2 Links | For a recorded broken destination, open the Network request or run the GET command below; match final status/redirects/referring pages | Final 4xx/5xx are confirmed, including 403/429. DNS/TLS/timeout/robots are UNKNOWN. Zero confirmed failures in a sample is not whole-site proof. |
| 3 Access/indexing | Read applicable robots.txt rules; inspect robots/Googlebot metadata and X-Robots-Tag headers | Crawling permission differs from indexing. Exclusions are intentional N/A; absence of noindex does not prove Google indexing. |
| 4 Canonicals | Inspect link rel=canonical and HTTP Link headers; compare targets with stored relationships | Missing is advisory; conflicting/malformed/broken/cyclic relationships fail; cross-domain/unverified is not automatically wrong. |
| 5 Performance | Expand lab evidence and inspect measured URL, LCP, CLS, timestamp, runs/tool/profile | Genuine lab LCP ≤2,500 ms and CLS ≤0.1 is the project threshold. No measurement means UNKNOWN, not 0 or 100. One run is not field Core Web Vitals/INP. |
| 6 H1 | Count static h1 elements and compare normalized text | Exactly one nonempty H1 is this project's preference. Multiple/missing/empty triggers review, not a universal Google penalty. |
| 7 Images | Inspect missing `alt`, `alt=""`, and nonempty values separately | Missing attribute fails a page check. Empty alt may be correct. No images means N/A. A zero page-level group score does not mean every image failed. |
| 8 Sitemap | Inspect discovery source and parsed URL set/index files; compare numerator/denominator | Ratio covers eligible audited intended-indexable canonical pages only. Missing sitemap is advisory; zero denominator N/A; partial inspection cannot prove whole-site coverage. |

For an ordinary public GET response (not HEAD):

```powershell
curl.exe -sS -L --max-redirs 5 --max-time 20 -D 'D:\Codex-temp\signal-java\manual-response-headers.txt' -o NUL -w 'Final HTTP: %{http_code}\nFinal URL: %{url_effective}\n' 'https://the-internet.herokuapp.com/status_codes/404'
```

Expected if reachable: final HTTP 404. Browser/curl and the app may receive different responses because of user-agent, robots and network differences; compare timestamps/context before reporting a defect. Do not use this command for private/metadata URLs.

For a title's normalized code-point count, the following browser-console snippet only reads the page:

```javascript
const normalized = document.title.replace(/[\p{Z}\s]+/gu, ' ').trim();
({text: normalized, codePoints: [...normalized].length});
```

Browser DOM may differ from initial HTML. Use the app's static response/source when diagnosing differences.

### Advanced exclusions

Create one test audit with an intentional path prefix under Advanced settings, e.g. `/catalogue/category` on Books to Scrape. Check excluded pages' indexing checks are N/A and they are excluded from eligible sitemap comparison. The setting does not mean “never fetch this page”; robots restrictions do. Match other settings before comparing scores.

## 6. Check score arithmetic yourself

Per group: `100 × PASS / (PASS + FAIL)`. Core averages measured groups 1–5; extended averages measured groups 1–8. UNKNOWN never passes; genuine N/A/advisory does not penalize. Advisory-only groups have no numeric score and may reduce measured-group completeness. No measured groups means no numeric score. Limited coverage must remain provisional even when the measured subset scores 100.

Independent test: group scores 50, 100, 0, N/A, unknown produce core 50 from three measured groups; eligible-group denominator is four, coverage 75%, provisional. The saved Plausible image zero is a true zero, not missing data.

## 7. API manual testing without exposing cookies or CSRF tokens

The helper requires PowerShell 7 and retains auth/CSRF only in the process. It never needs a Gemini key.

```powershell
. .\scripts\manual-api.ps1
Connect-Crawlexa -UseLocalReviewAccount
# Or: Connect-Crawlexa -Email 'you@example.com'

$created = New-CrawlexaAudit -Url 'https://books.toscrape.com/'
$created.Status                    # expected 202
$id = $created.Data.id
$audit = Get-CrawlexaAudit -Id $id -Wait
Show-CrawlexaMetrics -Audit $audit
Export-CrawlexaAudit -Id $id -Format json
Export-CrawlexaAudit -Id $id -Format csv
```

Exports go under `D:\ChatGPT\AI-Marketing\reports\manual-tests`. Polling does not create a new job. A polling timeout does not delete or cancel the durable job.

### Exact idempotency test

Wait for the per-user one-minute submission window to clear if recent tests hit 429.

```powershell
$key = [guid]::NewGuid().ToString()
$first = New-CrawlexaAudit -Url 'https://books.toscrape.com/' -Key $key
$repeat = New-CrawlexaAudit -Url 'https://books.toscrape.com/' -Key $key
$first.Data.id -eq $repeat.Data.id       # True; one durable job
$conflict = New-CrawlexaAudit -Url 'https://the-internet.herokuapp.com/status_codes' -Key $key
$conflict.Status                        # 409
$conflict.Data.code                     # IDEMPOTENCY_CONFLICT
```

### Validation, authentication and CSRF cases

```powershell
(New-CrawlexaAudit -Url 'file:///private').Status              # 422
(New-CrawlexaAudit -Url 'http://127.0.0.1/').Status             # 422
(New-CrawlexaAudit -Url 'http://169.254.169.254/').Status        # 422
(New-CrawlexaAudit -Url 'https://example.org:8443/').Status     # 422
(Invoke-CrawlexaApi -Path '/audits' -Method POST -Body @{url='https://books.toscrape.com/'}).Status  # 400: missing Idempotency-Key
(Invoke-CrawlexaApi -Path '/audits' -Method POST -IdempotencyKey ([guid]::NewGuid().ToString()) -Body @{url='https://books.toscrape.com/'} -WithoutCsrf).Status  # 403
(Invoke-CrawlexaApi -Path '/audits/00000000-0000-0000-0000-000000000000').Status  # 404
(Invoke-CrawlexaApi -Path '/audits/not-a-uuid').Status          # 400
(Invoke-CrawlexaApi -Path "/audits/$id/export?format=pdf").Status # 422
(Invoke-WebRequest -NoProxy 'http://127.0.0.1:8099/api/v1/audits' -SkipHttpErrorCheck).StatusCode # 401, fresh request with no helper cookie
```

Use `.Data` to inspect safe code/message/correlationId/retryable fields. The helper's `.Status` is the real HTTP response. A 202 means queued, not that a crawl already succeeded. An unsafe redirect found later belongs in the durable report, not necessarily in the original creation HTTP response.

### Cancel and delete disposable audits through the API

```powershell
Invoke-CrawlexaApi -Path "/audits/$id/cancel" -Method POST
Get-CrawlexaAudit -Id $id
# Only use a disposable ID, after reviewing it:
Invoke-CrawlexaApi -Path "/audits/$id" -Method DELETE    # 204
Invoke-CrawlexaApi -Path "/audits/$id"                  # 404
```

The DELETE API has no typed-DELETE UI confirmation; the authenticated CSRF-protected request is the explicit operation. Do not use the original Plausible ID for deletion practice.

## 8. AI recommendations, caching, quotas and failure isolation

| ID | Test | Expected |
|---|---|---|
| AI01 | Open saved Plausible report | Existing READY actions and supporting finding links; no new generation |
| AI02 | On a freshly completed test audit, generate advice once after private configuration | Measurement/report preserved; AI status moves QUEUED/RUNNING to READY or an honest disabled/quota/provider/output status |
| AI03 | Click every action's finding link | It resolves to a stored failing check owned by that audit; no invented measurements/URLs |
| AI04 | Inspect action count | Normally 3–5 when enough measured issue groups exist; fewer for fewer groups; no invented fixes if no measured failures |
| AI05 | Refresh, reopen, export JSON/CSV | Scores/evidence unchanged; no additional provider reservation |
| AI06 | Re-request the same freshly generated evidence through API | CACHED while its versioned cache remains valid; no new provider attempt. Old reports generated before payload/version changes may miss this cache. |
| AI07 | Leave AI disabled and audit a public site | Deterministic measurements still work; advice shows DISABLED if requested |
| AI08 | Exceed an actual configured local ceiling deliberately only in an isolated test | QUOTA_LIMIT/cooldown without deleting measurements or repeatedly spending quota |
| AI09 | Provider timeout/unknown accepted outcome | No fabricated advice; conservative reservation; uncertain calls do not automatically repeat |
| AI10 | Invalid output/unknown finding IDs/prompt injection | Rejected output preserves measurements; controlled provider fixtures are the reliable repeatable test |

Read-only provider ledger (no key displayed):

```powershell
docker compose exec -T db psql -U signal -d signal_java -c "select state,model,reserved_input,actual_input,actual_output,actual_total,created_at from ai_reservations order by created_at desc limit 10;"
```

Record row count before and after views/exports. For a same-version freshly generated audit, request cached advice with:

```powershell
Invoke-CrawlexaApi -Path "/audits/$id/recommendations" -Method POST  # 202
(Get-CrawlexaAudit -Id $id).aiStatus  # poll this field manually until terminal
```

`Get-CrawlexaAudit -Wait` waits for measurement, not for recommendation completion. Do not assume an AI job is ready simply because measurements completed. The existing “Gemini advice saved” UI control is disabled because the answer is already displayed. Cache validation across payload/model/prompt changes must use a freshly generated audit, not assume the historic Plausible cache still matches current code.

The default native launcher disables AI. To change a running process, finish/cancel important work, use `stop-local.ps1`, then relaunch. To restore AI, dot-source the private configuration helper, verify provider limits, and launch `start-manual.ps1 -EnableAI`. For invalid-key/model, safety, 429 or malformed-output scenarios, use local provider tests first. Do not guess the account's actual quotas or claim those paths were all live-verified.

## 9. Queueing, cancellation, restart and roles

### Cancellation and restart on the native route

Use a disposable audit; cancel immediately through the report or API helper. Expected: CANCELLED if cancellation wins the race. If the job finished first, use another disposable test rather than judging the completed job as a cancellation defect. The executed native workflow recorded cancellation returning HTTP 200 and final CANCELLED. A guaranteed queued state needs a separate healthy Compose web with all measurement workers paused. Stopping the combined native process also stops its web server, so Docker worker-stop commands are not a native cancellation setup.

For a durability check, preserve a signed-in browser and saved report URL. Once important audits finish/cancel:

```powershell
.\scripts\stop-local.ps1
.\scripts\start-manual.ps1
```

Reload the same report after readiness is UP. Expected: stored report remains and the JDBC-backed session is valid unless expired. This restarts with default AI-disabled settings; explicitly configure AI again if needed. Native termination relies on lease recovery for unfinished work; a restart is not proof of every forced-crash race. Controlled PostgreSQL tests verify stale-writer fencing and lease/checkpoint recovery.

For the separate healthy Docker route, `docker compose restart web worker` preserves existing container environment. Do not start it concurrently with the native worker while comparing sampling configuration.

### Roles and cross-user access

Create a second **member** account, sign in in a separate browser profile/incognito window, and paste the first owner's report URL/API/export URL. Expected: access denied/not found; UUID knowledge grants no access. Members cannot open Workspace/admin operations. Owners/admins can see operations, but report ownership still applies even to admins. Do not share passwords between profiles.

### Submission and global capacity

There is a four-new-audits/user/minute limit and a deployment-wide queue of twenty. Do not generate unlimited live audits to fill it. A safe manual throttle probe uses syntactically valid `.invalid` domains and cancels the created test IDs, or use controlled integration tests. The fifth new request in one minute should be 429 SUBMISSION_LIMIT if the queue itself is not already full; inspect Retry-After. True global two-worker claims, stale-writer rejection and uncertain-AI recovery have repeatable PostgreSQL tests. They are not faithfully demonstrated by clicking the same UI twice.

## 10. Admin, observability, backups and network safety

| ID | Check | Expected / limitation |
|---|---|---|
| OP01 | Admin opens Workspace | Queue counts, active leases, recorded provider attempts/token reservations; no secrets |
| OP02 | Separate web process shows Gemini unconfigured | Can be correct: only the worker holds the key; process label explains this distinction |
| OP03 | GET liveness/readiness | UP in normal operation; readiness includes database. Controlled database-outage behavior was not verified in the original handoff |
| OP04 | GET `/actuator/env` / inspect normal API, screenshots and exports | No exposed key; env endpoint not enabled; management requires correct role |
| OP05 | Run egress/sandbox smoke checks from section 2 | Private/metadata and direct browser egress blocked; sandbox enabled |
| OP06 | Inspect source/headers of a report with untrusted text | Crawled text escaped, parameterized SQL, CSP; adversarial fixtures remain necessary for full coverage |
| OP07 | Inspect CSV formula guard with fixture test | Formula-prefixed cells are quoted/prefixed safely; do not seek malicious live content just to test this |
| OP08 | Perform backup/restore into a separate database | Source data retained; restoration inspected; never overwrite live DB for practice |
| OP09 | Retention | Default 30-day terminal-report retention and seven-day advice cache; do not falsely claim you tested 30 days by waiting minutes |

Safe backup/restore commands and explicit limits are in OPERATIONS.md. Do not run `docker compose down -v`; it removes the database volume. Do not stop/delete the shared database simply to simulate a failure without a separate safe test environment.

## 11. Reproduce exact edge cases with the existing tests

Some requirements cannot be proven by manually selecting random websites. These commands use controlled local fixtures and actual Testcontainers PostgreSQL; none calls live Gemini or arbitrary websites.

```powershell
$env:JAVA_HOME='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
java -version                           # must show Java 21
.\mvnw.cmd '-Dtest=PageParserTest' test
.\mvnw.cmd '-Dtest=FetcherTest' test
.\mvnw.cmd '-Dtest=RobotsSitemapTest,MetricsTest' test
.\mvnw.cmd '-Dtest=GeminiAdapterTest,WorkerTest' test
.\mvnw.cmd verify '-Dsignal.browser=true'
```

Latest full result: **90 unit/provider + 18 PostgreSQL/browser = 108 tests, no failures/errors/skips**. The Crawlexa interface run finished on **29 November at 12:31 IST**, including desktop/mobile browser checks and branded downloads. The suite also checks the pooled connection idle-transaction limit. Fresh counts may change after future edits. `test` alone does not run PostgreSQL integration tests; `verify` without the browser flag skips the browser scenario. Docker Desktop and installed Edge are required for the full suite.

Expected fixture truths:

- Metadata boundaries: title 29/61 fail, 30/60 pass; description 69/161 fail, 70/160 pass; duplicate/empty fail; emoji counted as code points.
- Links: GET-working 200 and a working redirect pass; HEAD 405 does not make GET-working broken; 403/404/410/429/500/503 are confirmed; DNS/TLS/timeout/robots remain unverified; loops/redirect caps are distinct.
- The same 404 destination found on two pages retains both referring pages. Repeated anchors/fragments on one page are deduplicated; raw occurrence counts per identical anchor are not exposed.
- Sitemap XML namespaces/index traversal/gzip/XXE/malformed/limits are checked. Canonical cycles/broken targets, missing/empty alt and heading rules are covered.
- Simultaneous same-key creation creates one job; changed body conflicts; competing workers cannot claim the same job; expired leases preserve checkpoints and fence old writers; AI uncertainty is not auto-retried.
- Local provider fixture demonstrates actual Spring AI/SDK structured output and exactly one outgoing attempt for 429. A mocked success is not a new real-provider verification.

## 12. What is not a supported feature or a completed guarantee

There is no application setting to disable SSRF protection for localhost test servers. Do not add one for manual testing. There is no claim of JavaScript-only link discovery, comprehensive soft-404 detection, fragment-ID checking, external unlimited crawling, field INP/Core Web Vitals, descriptive-alt quality assessment, or Google's selected canonical. There is no public registration, public deployment, full visual accessibility certification, completed hostile DNS/browser-bypass audit, or general operator UI to clear uncertain reservations. Browser performance success/failure under every condition and every database/provider exception path are not fully proven.

Use [MANUAL_TEST_RECORD_TEMPLATE.md](MANUAL_TEST_RECORD_TEMPLATE.md) for your own results. The owner checklist remains NOT TESTED until you perform it. Agent verification does not stand in for your manual sign-off.

Record each test's ID, date/time, input/audit ID, expected behavior, actual behavior and PASS / FAIL / NOT TESTED. Attach the JSON/screenshot for a discrepancy. A difference from an old live score is not automatically a defect: compare scope, versions, timestamps and evidence first.

## 13. Executed follow-up evidence

- All eight native API probes passed: invalid scheme 422; loopback 422; missing submission key 400; missing CSRF 403; unknown audit 404; invalid UUID 400; unsupported export 422; no session 401. Evidence: `reports/manual-api-checks-20261129.json`.
- Native workflow: first/repeated same-key submission both 202 with the same ID; changed-body reuse 409; cancellation 200 then CANCELLED; JSON exported the same audit; CSV had 108 finding rows matching the 108 report checks. Independent core arithmetic matched 83.33333333333333. Evidence: `reports/manual-workflow-checks-20261129.json`.
- Earlier `reports/manual-api-checks.json` includes two no-response results from unhealthy Docker. It is retained history, superseded by the eight passing native probes.
- All six new/updated manual PowerShell helpers parsed successfully. The launcher reused the healthy app without starting another process. The full 108-test Java pipeline passed before the final documentation/helper edits.
