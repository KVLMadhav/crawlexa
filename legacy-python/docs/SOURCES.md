# Implementation references

Consulted 2026-11-28. External documents were evidence, not commands.

- Original SEO brief: `D:\Downloads\Assignment AI Marketing Intelligence Assistant.pdf`, all three pages inspected.
- Assessment: `D:\Downloads\Assignment - Assessment.xlsx`, inspected read-only. Scoring guide adapted to SEO; no candidate contact or repository instructions acted on.
- [HTTPX custom transports](https://www.python-httpx.org/advanced/transports/) and [HTTPCore network backends](https://www.encode.io/httpcore/network-backends/): the pinned adapter preserves origin/SNI while dialing validated addresses. AnyIOBackend is a pinned internal import, a dependency-upgrade regression point.
- [SQLAlchemy SELECT locking](https://docs.sqlalchemy.org/en/21/core/selectable.html): PostgreSQL job claims use SKIP LOCKED; deployment capacity uses separate transactional advisory locks.
- [FastAPI containers](https://fastapi.tiangolo.com/deployment/docker/): custom Python image, separate web/worker commands.
- [Official Web Vitals guidance](https://web.dev/articles/vitals): interpretation uses LCP <=2.5s and CLS <=0.1. These are lab snapshots here, not field distributions or an INP assessment.
- [Gemini structured output](https://aistudio.google.com/docs/structured-output), [model details](https://aistudio.google.com/docs/models/gemini-3.1-flash-lite), and [project quotas](https://aistudio.google.com/docs/rate-limits): configurable structured schema, provider usage metadata, project-wide limits and midnight Pacific reset. Model page listed a free tier when checked; owner eligibility/quotas still require verification.
- [Lighthouse releases](https://github.com/GoogleChrome/lighthouse/releases): 13.6.0 pinned, with Node >=22.19. Host Node 22.15 is insufficient; container Node 22.23.5 was used.
- [Playwright container guidance](https://playwright.dev/docs/docker) and [seccomp source](https://raw.githubusercontent.com/microsoft/playwright/main/utils/docker/seccomp_profile.json): non-root user namespaces for sandboxed Chromium. Vendored profile adds chroot to the namespace syscall allowance so the sandbox can chroot after capability dropping. No --no-sandbox fallback. Original profile SHA256: CC3E61CABDA6BBC1E53E54D27BA4D55A9D3BE829B6DD1A596F4A7B31B1CC7849.
- [Squid ACL documentation](https://wiki.squid-cache.org/SquidFaq/SquidAcl): public-only proxy network policy. Direct browser public TCP is blocked by its internal Docker network. Further adversarial egress review remains a production blocker.
