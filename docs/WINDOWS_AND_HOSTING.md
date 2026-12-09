# Crawlexa: Windows workstation, hosting and Gemini notes

> This is the previous top-level README, kept for its machine-specific detail (the author's Windows `D:` workspace, PowerShell helpers, Render hosting, Gemini setup and design notes). Start with the [main README](../README.md). Relative links below were written for the repository root.

A Java application that audits public product websites, stores page-level SEO evidence, calculates transparent scores, and optionally asks Gemini to explain measured issues. The first five metric groups preserve the assignment core; three more extend it.

**Project:** `D:\ChatGPT\AI-Marketing`. **Verified local interface (29 November):** http://127.0.0.1:8099/. Nothing has been published. The previous Python application and its evidence are preserved in `legacy-python/`; they are not part of the Java build or runtime.

## Browser-only demonstration — no PowerShell during the demo

The real email/password login page is included in this repository. GitHub stores the source; GitHub Pages cannot run this Spring Boot application or PostgreSQL. For a shareable link, deploy the application once to a Java/Docker host. During your presentation, open that host's URL, enter your email and chosen password, and use the audit interface entirely in the browser.

### Hosted link from GitHub using Render

[Deploy Crawlexa from its GitHub repository](https://render.com/deploy?repo=https://github.com/KVLMadhav/crawlexa)

1. Push this version, including `render.yaml`, to your GitHub repository.
2. Sign in at [Render](https://dashboard.render.com/), choose **New → Blueprint**, and connect that repository. Select the branch containing these changes.
3. Review the proposed web service and PostgreSQL database. The blueprint explicitly requests free plans. Enter **CRAWLEXA_ADMIN_EMAIL** and **CRAWLEXA_ADMIN_PASSWORD** privately when prompted. Choose a password of at least 12 characters and no more than 72 UTF-8 bytes. These values are your Crawlexa login, not your GitHub password.
4. Deploy and wait for the service health check to pass. Open the actual URL Render assigns, ending with `/login`. No public URL has been created by merely adding this file.
5. Sign in using the exact email and password you chose in step 3. Save the URL as a browser bookmark for the presentation.

The application creates the first administrator only when the database has no accounts. It stores a BCrypt hash. Restarts, redeploys and later bootstrap setting changes never reset an existing account or password. Remove the bootstrap password setting after the first successful login. The existing local `owner@signal.local` account is not copied to a new hosted database; choose your own hosted login. A native/other-host deployment may use **CRAWLEXA_ADMIN_PASSWORD_FILE** to read a mounted private secret instead of a password environment variable.

This blueprint runs the web interface and measurement worker together, with an 8-page/40-destination/80-request sample. It leaves Gemini and isolated browser performance disabled. Performance remains unverified; this hosting option does not provide the separate sandboxed Lighthouse service or copy local historical reports. For Gemini later, use the host's private Environment settings for `GEMINI_API_KEY`, `GEMINI_MODEL=gemini-3.1-flash-lite`, `LLM_ENABLED=true` and `LLM_PROVIDER_LIMITS_VERIFIED=true` after checking your actual provider allowances, then redeploy. No API key belongs in GitHub.

Render's [free services](https://render.com/docs/free) can sleep after inactivity, and its free PostgreSQL databases expire after 30 days. Open the site before presenting and preserve needed exports. Review the platform's current limits and resource summary before creating resources. The hosted configuration is a bounded development demo with secure cookies; the production release gates in `docs/OPERATIONS.md` still apply.

Before recording, sign in once and check one audit progresses. Then the demo is simply **open link → sign in → audit → inspect evidence → export**. Saved reports remain in PostgreSQL while its database is retained. GitHub source does not include your database or private login credentials.

## Start on this machine

For the feature checklist and API commands, see [the manual testing guide](docs/MANUAL_TESTING.md). The [dated website outputs](docs/MANUAL_EXPECTED_RESULTS.md) contain measured scores for three sites and links to their full exports.

Open PowerShell 7 with Docker Desktop running. The prepared local account is `owner@signal.local`:

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
.\scripts\start-manual.ps1
Invoke-RestMethod -NoProxy 'http://127.0.0.1:8099/actuator/health/readiness'
.\scripts\local-login.ps1 -Port 8099
Start-Process 'http://127.0.0.1:8099/login'
```

Paste the copied password. The launcher reuses a healthy process; a new process uses the existing database, an 8-page/40-destination/80-request sample and AI disabled by default. It avoids the unhealthy old Docker web/worker on port 8095. The protected account file is local to this Windows user, under `D:\Codex-temp\signal-java`; it is not a portable credential or a repository file. For your own account, use the user-creation command below. Docker Compose remains an alternative after its worker is repaired; its default web port is 8095.

## Build and test

Use **JDK 21**, Maven Wrapper 3.9.11, Docker Desktop, and installed Microsoft Edge for the browser test. This machine has a task-local Microsoft JDK at the path shown below; another machine should set `JAVA_HOME` to its own JDK 21 installation.

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
$env:JAVA_HOME='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
.\mvnw.cmd test                              # unit + controlled HTTP/provider fixtures
.\mvnw.cmd verify '-Dsignal.browser=true'     # PostgreSQL + concurrency + real UI tests
```

`verify` without `signal.browser=true` explicitly skips the browser scenario. PostgreSQL tests require Docker and fail if unavailable; H2 is not substituted. Normal tests never call Gemini or arbitrary websites. Failsafe uses Testcontainers PostgreSQL 17. Spotless and JaCoCo run in `verify`; after source edits run `.\mvnw.cmd spotless:apply` if formatting checks fail. Detailed evidence and earlier failures are in [VERIFICATION.md](VERIFICATION.md).

## Run with Docker Compose

Do not overwrite an existing `.env`. For a new installation copy `.env.example`, choose a PostgreSQL password, and leave Gemini disabled until configured.

```powershell
docker compose up -d --build
docker compose run --rm -it web --signal.create-user=you@example.com --signal.worker=false --server.port=0
```

The command asks for a private password of 12–72 characters. Add `--signal.member` to create a member. There is no public registration. Admins see deployment operations; reports remain owner-scoped even for admins. Passwords use BCrypt strength 12 and sessions persist in PostgreSQL. Mutations require CSRF tokens.

For genuine browser measurements:

```powershell
docker compose --profile performance up -d proxy browser lab-gateway
# Run the egress/sandbox checks in docs/OPERATIONS.md before enabling this:
$env:EGRESS_VERIFIED='true'
$env:PERFORMANCE_ENABLED='true'
docker compose --profile performance up -d --force-recreate worker
```

The browser has an internal network, a public-only Squid proxy, no application secrets, a non-root user, enabled Chromium sandbox, dropped capabilities and resource limits. The loopback lab gateway only forwards the fixed `/health` and `/measure` routes. Production still needs the adversarial release review described below.

## Native Java development

```powershell
docker compose up -d db
$env:DATABASE_URL='jdbc:postgresql://127.0.0.1:55436/signal_java'
# Match POSTGRES_PASSWORD if you changed the Compose database password.
.\scripts\create-user.ps1 -Email you@example.com -JavaHome $env:JAVA_HOME
.\scripts\start-local.ps1 -JavaHome $env:JAVA_HOME
```

The helper runs a copy of the built JAR under `D:\Codex-temp\signal-java`, preventing Windows from locking Maven's build artifact. Do not run native and Compose web processes on the same port. Native Spring Boot reads environment variables, **not `.env` automatically**. Compose loads `.env` and explicitly maps its values. Flyway applies migrations at startup.

## Configure Gemini privately

The supplied credential was successfully checked and used for one authorized generation. It was not stored in source, Git, frontend code, screenshots, or logs. Because it appeared in chat, replace it for continued use through private local configuration.

```powershell
. .\scripts\configure-gemini.ps1  # secure input; environment for this shell only
# Confirm your project's free-tier eligibility and actual model quotas in AI Studio.
$env:LLM_PROVIDER_LIMITS_VERIFIED='true'
docker compose up -d --force-recreate worker
```

Selected model: **`gemini-3.1-flash-lite`**. Google's pricing documentation lists a free tier. Actual project entitlements/billing must be checked in AI Studio; a successful model call does not prove the account cannot be billed. The application has an explicit free-model allow-list and **no paid fallback**. `gemini-4-carbon` exists, but its API is paid-only and it was not used.

Normal calls use Spring AI `ChatClient` → `GoogleGenAiChatModel` → the official Java SDK. The pasted Interactions API example is not copied into this chat-model integration. Stable pinned versions: Java 21, Spring Boot 3.5.16, Spring AI BOM 1.1.8, Google GenAI SDK 1.37.0 via that BOM. The full combination compiled and a real structured generation succeeded.

AI is optional at startup. Blank key/model or disabled configuration preserves deterministic auditing. Advice is requested explicitly after measurement, without recrawling. One generation per request, no automatic retries, no tools/grounding/embeddings/agent loops. Both Spring and SDK retry layers allow one attempt. Findings are grouped in Java; the payload contains code-authored descriptions and IDs, never page HTML or credentials. Bean Validation, action counts, finding ownership, lengths and invented URL/numeric-text guards validate output. Semantic prose still deserves human review.

Defaults: one active generation, two attempts/minute, twenty/day, 8,000 estimated input tokens/minute, 60,000 total/day; input ≤3,000 conservative token estimate, output ≤1,000. These are local ceilings, not Google entitlements. UTF-8 byte counts plus overhead are conservative estimates, not an exact tokenizer. Actual input/output/total and native usage metadata are saved when available; absent thinking/cache counts stay unavailable. Daily accounting resets at midnight America/Los_Angeles. A shared cooldown follows failures. Uncertain accepted calls retain reservations and are not automatically retried. Validated advice caches for seven days by evidence/model/prompt/schema/metric/scoring versions. Views, exports, polling and cache hits generate nothing.

## Architecture and durable execution

One modular Java application runs as a web process and a worker process. Spring MVC/Thymeleaf handle the interface; JDBC makes PostgreSQL locking explicit. Separate classes own URL policy, fetching, robots, extraction, sitemaps, metrics, scoring, browser measurement and AI. No JPA entity graph is needed for these report/checkpoint documents and explicit queue operations.

Audit creation commits the job before returning 202. `Idempotency-Key` is unique per user; a canonical body hash distinguishes retries from conflicting submissions. Keys live for the retained audit's lifetime (default 30 days), independently of the seven-day recommendation cache. The browser preserves an intended submission key across network retries. A fresh audit uses a new key.

Workers claim with `FOR UPDATE SKIP LOCKED`, lease UUIDs and 90-second expiry. Heartbeats, fenced writes, durable page/frontier checkpoints and cancellation protect recovery. Expired measurement work can resume; expired recommendation work becomes uncertain. PostgreSQL coordinates two active measurement jobs, one AI job, one browser lease, twenty queued jobs and per-origin request spacing across JVMs. Fetches within an audit are deliberately sequential—below the requested maximum of four—to favor politeness and easy reasoning. Browser and network work do not hold queue transactions open.

Defaults: 25 HTML pages, depth 3, 150 unique internal destinations, 220 requests including robots/redirects/sitemaps, 240-second audit deadline, 12-second absolute fetch deadline, five redirects, 2 MiB compressed/decompressed body limit. System DNS resolution uses bounded admission and a two-second wait; cancelled native resolver calls may finish later within its fixed executor. See [operations](docs/OPERATIONS.md) for configuration, backup, retention and production limits.

## Metrics and scoring

Full atomic definitions, status rules, denominators and limitations: [docs/METRICS.md](docs/METRICS.md). Measurements come from Java; Gemini cannot alter them. Code-point counts follow HTML entity decoding and collapsed Unicode whitespace, with no NFC normalization. Title 30–60 and description 70–160 inclusive are assignment conventions.

Core groups: metadata, broken internal links, crawl/indexing access, canonical consistency, browser loading performance. Extended groups: H1 clarity, image alt attributes, sitemap health/sampled coverage. Each group score is `100 × passing scored checks / (passing + failing scored checks)`. Groups have equal weight in the core/extended averages. Advisories and N/A do not penalize; unknowns never pass. Zero remains zero. No measured groups gives no score. Completeness and provisional status remain beside every score; limited scope cannot become an unqualified perfect score. Broken-link metric success requires zero confirmed final 4xx/5xx; its score also discloses the fraction of verified destinations working.

## API

Signed-in session and CSRF header are required for mutations. The HTML meta tags expose the session's CSRF token/header name. [OpenAPI contract](src/main/resources/openapi.yaml) is served at `/api/v1/openapi.yaml` after login.

```http
POST /api/v1/audits
Idempotency-Key: 772c6999-abfa-4d45-90e5-953e9f9202de
Content-Type: application/json
X-CSRF-TOKEN: <session token>

{"url":"https://plausible.io/","exclusions":["/login","/register"]}
```

Returns 202 with `id`, `statusUrl` and `Location`. Poll `GET /api/v1/audits/{id}` for actual stage, status and available report. Use `POST .../cancel`, `POST .../recommendations`, `GET .../export?format=json|csv`, `DELETE ...`, and paginated `GET /api/v1/audits?page=0`. UUIDs do not grant access. Errors expose stable safe codes, correlation IDs and retryability. CSV cells guard spreadsheet formulas. Liveness/readiness are `/actuator/health/liveness` and `/actuator/health/readiness`; metrics/admin routes require an admin session. No env endpoint is exposed.

## Handoff and limits

See [real results](RESULTS.md), [executed verification](VERIFICATION.md), [decisions](DECISIONS.md), [AI usage](AI_USAGE.md), [beginner lessons](docs/LEARNING.md), [demo outline](docs/DEMO.md), and [quality checklist](docs/OWNER_CHECKLIST.md).

This is a local verified assignment project, not a production-readiness certification. Remaining release work includes adversarial DNS/browser egress review, broader recovery/load/exception testing, formal accessibility review, image/toolchain vulnerability review, deployment TLS/backup automation, and operator controls for uncertain AI reservations. The expanded request exceeds the brief's 4–6 hour estimate. Owner independent exercises and a 2–5 minute recording remain pending. No official score or owner understanding is fabricated.

The Crawlexa interface uses an evergreen and lime identity across sign-in, audits, reports and workspace operations. Existing local accounts and saved reports remain available at http://127.0.0.1:8099/. The existing review login is still `owner@signal.local`; retrieve its private password with `scripts/local-login.ps1 -Port 8099`. Internal database/package/runtime identifiers remain compatible with the existing installation.
