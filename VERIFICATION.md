# Executed verification — Java implementation

## Hosted demo login follow-up — 29 November 2026

Added first-account creation from private host configuration and a Render Blueprint for a browser-only demonstration. Existing database accounts are never reset. No public hosted URL has been created by these local changes.

Targeted checks passed: **2 database configuration unit tests and 5 real PostgreSQL/security integration scenarios**, zero failures/errors/skips. The integration selection includes first-owner BCrypt storage and actual form authentication, concurrent first-start serialization, invalid credentials, mounted-secret removal after setup, existing session/CSRF/ownership enforcement, and optional-AI startup. The database configuration tests verify hosted host/port/name expansion, the prepared local default, and explicit JDBC URL precedence.

Commands: `mvnw.cmd -B -ntp spotless:apply -Dtest=DatabaseConfigurationTest test`; `mvnw.cmd -B -ntp "-Dit.test=PostgresIT#bootstrap*+apiEnforcesSessionsCsrfAndOwnership+freshMigrationsAndOptionalAiStartup" failsafe:integration-test failsafe:verify`. The integration database was a separate Testcontainers PostgreSQL instance; the user's accounts and saved audits were not changed. `docker compose config --quiet` passed. `render.yaml` passed JSON Schema validation against the official `https://render.com/schema/render.yaml.json` schema using Ajv 8. Schema validation is not a successful cloud deployment, and the complete older 108-test suite was not rerun for this change.

Original run: 28 November 2026; manual-testing follow-up: 29 November 2026 IST. Project: `D:\ChatGPT\AI-Marketing`. Logs: `D:\Codex-temp\signal-java`. No production-readiness or 100% coverage claim is made. Earlier Python verification belongs to `legacy-python/VERIFICATION.md` and is not evidence that the Java code passed.

## Crawlexa branding and interface — 29 November 2026

The product is now **Crawlexa**. The interface uses an evergreen/lime identity with a new SVG logo/favicon, redesigned sign-in and audit workspace, refreshed report/operations screens and consistent page titles. Downloads use `crawlexa-<audit-id>`. The API title and crawler identity are Crawlexa; new HTTP crawls identify as `CrawlexaAudit/1.0`. Historical exports retain their actual original data. Database/package/runtime identifiers remain compatible with the existing installation; no database/account migration was needed. Manual helpers expose Crawlexa names and retain aliases for earlier commands.

Final command: `.\mvnw.cmd -B -ntp spotless:apply verify '-Dsignal.browser=true'`. **BUILD SUCCESS, 90 unit/provider + 18 PostgreSQL/integration/browser = 108 tests, zero failures/errors/skips**, 1 minute 28 seconds, finished **29 November 12:31:01 IST**. Log: `D:\Codex-temp\signal-java\crawlexa-verified-handoff.log`. Browser assertions check Crawlexa login/home/report titles and download naming in addition to the existing journey. Desktop and 390px mobile login/report/history screenshots were inspected. Visual review caught an offscreen skip-link appearing in a full-page screenshot; it was clipped while unfocused and remains available on keyboard focus.

Earlier attempts are retained in task logs: Docker Desktop was initially unavailable; after starting it, an HTML assertion still expected the previous homepage heading. That assertion was updated to the Crawlexa page title before the successful final run. The complete passing pipeline used the final source/assets.

The rebuilt native app was started at **http://127.0.0.1:8099/**. Authenticated home, operations and saved report pages returned 200 with Crawlexa titles; SVG favicon returned 200; saved CSV download had a `crawlexa-` filename. The preserved Plausible report retained core 83.75. No new live crawl or Gemini generation was used for this branding work; the provider ledger still contained one reservation. Existing local accounts and saved reports remain available.

## Manual-testing follow-up

The full command below was rerun after adding the pooled PostgreSQL idle-transaction limit. **BUILD SUCCESS: 90 unit/provider + 18 PostgreSQL/integration/browser = 108 tests, zero failures, errors or skips.** The new integration scenario asserts `SHOW idle_in_transaction_session_timeout` is `30s`. Machine-readable suite counts are in `reports/java-test-summary.json`. Log: `D:\Codex-temp\signal-java\manual-guide-verification.log`; duration 22 minutes 26 seconds; finished 28 November 18:43:53 IST. That elapsed time includes a slow/interrupted local Docker session and is not a test-performance benchmark. Later Hikari teardown messages do not change the recorded test assertions or successful build outcome. The original 107-test result below remains historical evidence.

The unhealthy Docker web/worker prompted a native Java recovery using the **same existing PostgreSQL/account/report data**, at **http://127.0.0.1:8099/**. Readiness returned UP, and the launcher reused the healthy process without duplication. Six manual PowerShell helpers parsed successfully. Java tests preceded the final documentation/helper edits; those edits did not alter Java application behavior.

On 29 November IST, eight native API checks all matched expected statuses: invalid scheme 422; loopback 422; missing submission key 400; missing CSRF 403; unknown audit 404; malformed UUID 400; unsupported export 422; no session 401. See `reports/manual-api-checks-20261129.json`. The older `reports/manual-api-checks.json` contains two no-response results from unhealthy Docker and is retained history.

Native workflow evidence in `reports/manual-workflow-checks-20261129.json` establishes same-key/same-body creation returns the same ID (both 202), changed-body reuse returns 409, cancellation returns 200 with final CANCELLED, and JSON/CSV exports agree. The CSV contained 108 finding rows, matching report checks; independent core arithmetic matched 83.33333333333333.

Three real native website audits completed and their full JSON was saved in `reports/manual-tests/20261128-201409`. The directory is UTC; capture time was 29 November IST. Books, The Internet and Plausible each measured eight HTML pages and forty destinations. The Internet's measured errors include 404/500 with `/status_codes` as referrer and two 401 auth demonstrations. All captures are PARTIAL/provisional; performance could not launch Chromium, so LCP/CLS remain null and no performance score is fabricated. Full tables and report links: [docs/MANUAL_EXPECTED_RESULTS.md](docs/MANUAL_EXPECTED_RESULTS.md). No fresh Gemini generation was requested.

The current launcher, feature checklist, API examples, AI test configuration and explicit limits are in [docs/MANUAL_TESTING.md](docs/MANUAL_TESTING.md). The owner's manual record is intentionally blank/NOT TESTED until the owner performs it.

After those captures, the task-owned browser was recreated with init enabled and its gateway restarted. Egress/sandbox smoke checks passed again. A direct isolated Plausible lab request then completed one run: LCP 4,757.933 ms, CLS 0, Lighthouse 13.6.0, `2026-11-28T20:24:39.472Z`. Evidence: `reports/manual-tests/performance-recovery-20261129.json`. This is a separate measured result, not a rewrite of earlier audit evidence. Docker Desktop and other projects' containers were not restarted.

The complete recovered application path then passed in a fresh Plausible audit `13122b1e-bf64-401a-89e9-2053f4e96297`: eight pages, forty destinations, forty-five crawler requests; genuine homepage lab **LCP 2,307.875 ms, CLS 0, one run**; all eight metric groups scored; core 83.75 and extended 77.34375, still provisional because the scope is bounded. JSON: `reports/manual-tests/20261128-202643/signal-13122b1e-bf64-401a-89e9-2053f4e96297.json`. AI was NOT_REQUESTED, and the provider reservation count remained one. This is the final recommended Plausible reference in the manual-output table; earlier failed/unavailable samples remain preserved.

## Final build pipeline

```powershell
$env:JAVA_HOME='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
.\mvnw.cmd -B -ntp spotless:apply verify '-Dsignal.browser=true'
```

**BUILD SUCCESS**, 1 minute 27 seconds for the recorded run. **90 unit/controlled-provider tests + 17 PostgreSQL/integration/browser scenarios = 107 tests, zero failures, zero errors, zero skips.** The final command included the browser scenario. Routine `verify` without its opt-in skips that scenario, and requires a truthful skip report. `test` alone omits Failsafe integration tests. JaCoCo generated `target/site/jacoco/index.html`; coverage was used as diagnostic evidence, not an arbitrary claimed 100% target. Spotless verified all 35 Java source files. JaCoCo recorded 1,250/1,596 covered lines (78.3%) and 556/941 covered branches (59.1%); the remaining branches include important exception/operational paths and are not represented as verified.

Recorded log: `verified-handoff.log`. Reproducible sources: `src/test/java/com/signal`. JDK 21.0.9; Spring Boot 3.5.16; Spring AI 1.1.8; Testcontainers 1.21.3; PostgreSQL 17.11; Playwright Java 1.57.0 using installed Microsoft Edge. Tests use real PostgreSQL, not H2. No normal test used a live Gemini key or an arbitrary public website.

## What the tests establish

| Area | Executed evidence |
|---|---|
| Metadata | Title 29/30/60/61; description 69/70/160/161; whitespace/entities/code points; empty/duplicate declarations; base URI resolution |
| Link verification | GET 200, 403, 404, 410, 429, 500, 503; HEAD-unsupported fixture remains GET-working; redirects to working/broken; loops/limit; unsafe scheme redirects; DNS/TLS/timeout/IO classifications; policy-blocked fetches |
| Actual crawler assembly | Root and second-page links persist all referrers for the same 404; working redirects remain WORKING; 403/404/410/500 detected; robots-prohibited destination remains unverified |
| Safe networking | Private/reserved/metadata/mapped IPv6 checks; actual production connection resolver rejects loopback; bounded compressed/decompressed bodies; gzip sitemap magic |
| Other metrics | robots longest-match/wildcards/unknown; scoped headers; H1/alt distinctions; canonical cycles/broken targets; XML URL sets/indexes/namespaces/XXE/malformed/bounded traversal; zero sitemap denominator |
| Scoring | Independent equal-group arithmetic, true zero/null, unknown/N/A, advisory exclusion and provisional perfect samples |
| PostgreSQL jobs | Fresh V1/V2 migrations; eight simultaneous duplicate submissions create one job; conflicting body 409; keys user-scoped; competing workers get unique claims and global capacity two; expired leases recover checkpoints and reject stale writers; cancellation fences writes |
| AI service | Disabled configuration preserves measurements; grounded cached success; invalid finding references rejected; rate-limit/cooldown; prompt excludes attacker text; no generation on report views/exports; expired AI leases become uncertain |
| Actual Spring AI/SDK adapter | Local MockWebServer structured reply parses with provider usage; outbound wire request carries responseJsonSchema and no grounding; 429 produces exactly one HTTP request across Spring and SDK retry layers |
| Security/API | Required session, CSRF rejection, cross-owner report/export/cancel rejection, safe invalid-input problem/correlation, escaped templates and restrictive CSP |
| UI | Real browser sign-in, malformed URL, queued report, eight groups, failure filtering, expanded 404 evidence, CSV download, fresh audit/cancel and history; 1440px desktop and 390px mobile; no page overflow or JavaScript errors |

Screenshots: `reports/java-ui/login-desktop.png`, `home-desktop.png`, `progress-desktop.png`, `report-desktop.png`, `report-mobile.png`, `history-mobile.png`. Fixture screenshots are labeled separately from the real Plausible report. Visual inspection led to removing a duplicate HTTPS field hint and restricting skip-link display to keyboard-visible focus.

## Separate live and operational checks

- **Credential:** authorized read-only model listing returned HTTP 200 and listed Flash-Lite and Carbon. The key never entered repository files or provider logs.
- **Real Java audit:** Plausible, eight pages, forty destinations, forty-five requests; genuine isolated Lighthouse homepage LCP 1,288 ms, CLS 0, one run. Stored report is provisional. Full results: RESULTS.md and `reports/java-plausible-live.json`.
- **Real Spring AI generation:** one successful Flash-Lite call, validated two actions, provider usage 339 input / 218 output / 557 total; unknown thinking/cache counts retained as absent. No Carbon generation or paid fallback.
- **Browser egress:** six private/mapped/metadata targets blocked by proxy 403; public example.com returned 200; direct public TCP blocked. Logs: `egress.log`. Browser sandbox inspection reported namespace/PID/network/Seccomp-BPF enabled, without no-sandbox fallback (`sandbox.log`). This smoke check is not a complete hostile-subresource/DNS-rebinding assessment.
- **Backup/restore:** pg_dump custom archive restored into separate `signal_java_restore`, then `select count(*) from audits` returned one. Backup is local/protected task output, not tracked source.
- **Small local read benchmark:** 50 sequential authenticated requests alternating a saved report and one-row history; all 50 returned 200. Median **27.90 ms**, p95 **104.75 ms**, 3,056,300 response bytes total. Client and Docker ran on the same Windows laptop (Intel i5-10300H, 4 cores/8 logical processors), web/worker memory limits 768 MiB each. This is loopback read latency, not crawl throughput, concurrency capacity, an SLA or a representative production benchmark. JSON: `reports/java-local-benchmark.json`. No additional provider reservation was created.
- **Compose:** Java 21 web/worker images built successfully; real PostgreSQL and isolated browser/proxy/gateway containers ran. Maven's Docker packaging step deliberately skips tests because the complete host pipeline runs Testcontainers/browser checks separately. Do not count that packaging step as another test pass.
- **Recreation/session durability:** web and worker were recreated with the final images; readiness returned UP, the previously authenticated JDBC-backed session still returned HTTP 200, and the saved audit was present. Running crawl defaults were checked as 25 pages, 150 destinations and 220 requests.
- **Outage test not executed:** automatic approval review rejected the command to stop the local database for a readiness/liveness outage check, with the stated reason “blocked by policy.” No database stop occurred. Readiness now explicitly includes the database indicator and was verified UP during normal operation; behavior during that intended outage remains unverified.

## Genuine failures encountered and corrected

- An early wrapper invocation was misparsed by PowerShell; quoting the Maven property fixed it.
- Initial full Spring startup failed because a fetcher with multiple constructors lacked explicit injection. Unit compilation alone did not find it; integration startup did.
- Browser setup attempted unnecessary downloads; a thread dump identified the installer wait. Browser download skipping and installed Edge resolved it.
- A running JAR prevented Windows packaging rename. The local helper now launches a copied runtime JAR; the build was rerun after stopping the old process.
- A provider fixture assertion expected responseSchema, while the supported SDK serialized responseJsonSchema. The observed request corrected the assertion.
- Formatting checks detected edits made after a format pass. The final unmodified pipeline included formatting and passed.

## Limits of this evidence

Not fully verified: hostile DNS rebinding across every outbound path; browser service-worker/WebRTC/subresource bypass combinations; process-kill recovery under sustained multi-JVM load; all database deadlock/outage/resource-cleanup branches; all provider invalid-key/model/safety/block/uncertain-acceptance paths; exact provider quota resets under a controlled clock; pathological robots/HTML/HTTP-header cases; formal accessibility audits; automated off-host backup monitoring; full dependency/container vulnerability triage. Some states are implemented but not exhaustively proven. The real performance sample has one run, so no variability or field assessment is claimed. Production release remains gated on the review in docs/OPERATIONS.md. Owner understanding/exercises, the demo recording and public publishing remain pending.
