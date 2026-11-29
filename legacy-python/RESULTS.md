# Actual audit results

Website: https://plausible.io/. Plausible was selected as an understandable public analytics product with feature pages. Public access and SignalAudit robots permission were checked before selection.

Audit ID: `c48ef83f-a3f6-498b-97d4-03e7e1979e35`. Started: 2026-11-28T01:14:03.767520+00:00 (UTC). Final status: **partial**.

Application: Python 3.12.16 on Linux; PostgreSQL 17 container. fastapi 0.165.0, httpx 0.29.0, httpcore 1.0.9, beautifulsoup4 4.15.0, sqlalchemy 2.1.9, google-genai 3.6.1, psycopg 3.3.9. [Recorded runtime versions](reports/runtime-versions.json).

## Scope and configuration

Recorded settings: `{"audit_deadline_seconds": 240, "max_depth": 3, "max_destinations": 40, "max_pages": 8, "max_requests": 80, "performance_enabled": true}`.

This verification run intentionally used an eight-page, forty-destination sample. Defaults allow twenty-five pages and one hundred fifty destinations. Public marketing pages were presumed intended-indexable except /login, /register, /docs and /blog prefixes. This is a bounded sample, not a whole-site assessment.

Observed: 8 parsed HTML pages, 40 unique internal destinations, 45 crawler HTTP requests, 2217384 crawler bytes, 73.724 seconds. Browser requests are counted separately below.

| View | Score | Measured checks | Unknown | Interpretation |
|---|---:|---:|---:|---|
| core | 83.75 | 118/150 | 32 | Provisional |
| extended | 87.28 | 166/201 | 35 | Provisional |

## Eight metric groups

| Metric | Score | Pass | Fail | Unknown | Advisory | N/A |
|---|---:|---:|---:|---:|---:|---:|
| 1. Title & description | 18.75 | 3 | 13 | 1 | 0 | 0 |
| 2. Broken internal links | 100.0 | 40 | 0 | 1 | 0 | 0 |
| 3. Crawl & indexing access | 100.0 | 16 | 0 | 28 | 0 | 5 |
| 4. Canonical consistency | 100.0 | 40 | 0 | 1 | 0 | 0 |
| 5. Page loading performance | 100.0 | 6 | 0 | 1 | 0 | 0 |
| 6. Main heading clarity | 100.0 | 8 | 0 | 1 | 0 | 0 |
| 7. Image alternative text | 79.49 | 31 | 8 | 1 | 0 | 0 |
| 8. Sitemap health & coverage | 100.0 | 1 | 0 | 1 | 0 | 0 |

## Actual browser lab measurements

| Page URL | LCP (ms) | CLS | Runs | UTC timestamp |
|---|---:|---:|---:|---|
| https://plausible.io/ | 1537.5 | 0 | 1 | 2026-11-28T01:14:47.807Z |
| https://plausible.io/eu-hosted-web-analytics | 904.354 | 0 | 1 | 2026-11-28T01:14:59.994Z |
| https://plausible.io/for-ecommerce | 901.91 | 0 | 1 | 2026-11-28T01:15:09.251Z |

Lighthouse 13.6.0, Chromium 156, mobile simulated throttling: RTT 150 ms, throughput 1,638.4 Kbps and CPU slowdown multiplier 4. Complete emulation/network settings and user agents are in the JSON evidence. Interpretation uses lab LCP <=2,500 ms and CLS <=0.1. No INP was measured.

Observed browser supporting requests: 47. Observed browser received bytes: 752550. These counts are separate from crawler traffic.

Each page has one run. Values vary with network, cache, load and configuration. An earlier standalone homepage diagnostic measured LCP 3,194.05 ms and CLS 0; it is a separate run excluded from these scores. Neither run establishes stable statistics or field Core Web Vitals. Sampled performance is not applied to unmeasured pages.

## Evidence and actions

[Full structured report](reports/plausible-live.json) contains affected URLs, normalized metadata, referrers, final HTTP results, canonical declarations, images, sitemaps and timestamps. The saved application report exposes the same evidence.

Gemini status: **not_configured**. No owner-supplied key was used; no real provider recommendations were generated. The following actions are deterministic application rules:

- **Review page titles and descriptions**: Rewrite missing or out-of-range metadata using the assignment ranges. Remove duplicate declarations. 13 failing checks; 8 affected URLs.
- **Review images missing alternative attributes**: Add a useful alternative for meaningful images. Use an empty alternative for decorative images where appropriate. 8 failing checks; 8 affected URLs.

## Sitemap sampled coverage

8/8 eligible audited canonical pages were listed (100.0%). Sitemap inspection partial: False. Uncertain canonical pages excluded: 0. The denominator is the audited canonical sample, not every page on the website.

## Limitations and ownership

Scores remain provisional because limits left some discovered scope unmeasured. Unknowns are never passes; N/A and advisories do not inflate scores. Metadata ranges and the heading rule are assignment conventions, not ranking guarantees. Static extraction can miss JavaScript-only content.

Sandbox and basic egress checks passed locally after configuration fixes. Exhaustive adversarial browser egress/budget testing and independent production review remain outstanding. See [verification](VERIFICATION.md).

Real Gemini verification, owner independent code/arithmetic checks and an owner-recorded demo remain pending. These are actual app measurements, not fixture data or evidence of owner understanding.
