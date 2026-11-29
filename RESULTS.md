# Actual Java audit results

Website: **https://plausible.io/**. Plausible is an understandable public analytics product with product/marketing pages, accessible static HTML, and robots permission for SignalAudit. No authentication or website changes were performed.

Audit `6cdea981-bf6e-4f15-a0fc-d69f5f8a5590`, started **2026-11-28T02:43:51Z (UTC)**. Status **PARTIAL**. Runtime: Microsoft Java 21.0.9 on Windows, Spring Boot 3.5.16, Spring AI 1.1.8, PostgreSQL 17.11 in Docker; Jsoup 1.21.2; Lighthouse 13.6.0 in its isolated Linux container. This is a new Java run; earlier Python results are archived separately.

## Scope and scores

Verification configuration: 8 pages, depth 3, 40 internal destinations, 80 crawler requests maximum, 240-second deadline; `/login`, `/register`, `/docs`, `/blog` are intentional indexing exclusions. Observed **8 HTML pages, 40 destinations and 45 crawler requests**. Counts exclude browser supporting requests. Default product limits remain 25 pages/150 destinations/220 requests. Limits made the result provisional.

| View | Score | Measured groups | Check completeness | Interpretation |
|---|---:|---:|---:|---|
| Core, groups 1–5 | 83.75 | 5/5 | 93.59% | Provisional |
| Extended, groups 1–8 | 77.34375 | 8/8 | 91.92% | Provisional |

Scores use `equal-groups-1.0` and the stored `metrics-1.0` report. Later refinements report scoped Googlebot directives separately; saved reports retain their original atomic checks. They are not silently rescored.

## Eight metric groups

| Group | Score | Pass | Fail | Unknown | Advisory | N/A |
|---|---:|---:|---:|---:|---:|---:|
| Titles and descriptions | 18.75 | 3 | 13 | 1 | 0 | 0 |
| Broken internal links | 100 | 40 | 0 | 1 | 0 | 0 |
| Crawl access and indexing | 100 | 8 | 0 | 1 | 0 | 0 |
| Canonical consistency | 100 | 8 | 0 | 1 | 0 | 0 |
| Browser performance | 100 | 1 | 0 | 1 | 0 | 0 |
| Main headings | 100 | 8 | 0 | 1 | 0 | 0 |
| Image alternative text | 0 | 0 | 8 | 1 | 0 | 0 |
| Sitemap health and sampled coverage | 100 | 2 | 0 | 1 | 0 | 0 |

No confirmed 4xx/5xx was found among these forty verified destinations; that does not prove the whole website has no broken links. Controlled Java fixtures detect 403, 404, 410, 429, 500 and 503, while leaving GET-working/redirect-working links passing.

The image metric is **one atomic attribute-presence check per inspected page**: each of the eight pages had at least one missing alt attribute. Its zero score does not mean every image lacked alt text. Per-image counts and references remain in evidence; empty decorative alt text is not penalized. Metadata ranges are assignment rules, not Google ranking requirements.

## Genuine browser measurement

| Page | Lab LCP | Lab CLS | Runs | UTC timestamp |
|---|---:|---:|---:|---|
| https://plausible.io/ | 1,288 ms | 0 | 1 | 2026-11-28T02:44:17Z |

Lighthouse 13.6.0, mobile simulated throttling; full browser/device/network/CPU configuration, received bytes and requests are retained in the JSON. One homepage run qualified for this deterministic sample; no values were assigned to other pages. LCP ≤2,500 ms and CLS ≤0.1 were the interpretation thresholds. This is not field Core Web Vitals, a variability study, or an INP measurement.

## Sitemap and Gemini

Eight of eight eligible successfully audited intended-indexable canonical pages appeared in the **171 unique inspected sitemap URLs**. This is sampled coverage, not whole-site coverage. Fetch/parse evidence and source files are included in the report.

Gemini status **READY**. A real Spring AI call to **gemini-3.1-flash-lite** generated two validated actions because two measured issue groups were supplied: review page titles and improve image alternatives. One compact generation was used. Provider-reported usage: **339 input, 218 output, 557 total tokens**. Native thinking and cached-token counts were absent, so they are unavailable rather than zero. The preflight reservation was a conservative 2,194-token input estimate. No paid model or fallback was used. Google's free-tier listing does not prove this account's billing entitlement.

[Full stored JSON, including grounded actions](reports/java-plausible-live.json) · [desktop report](reports/java-ui/live-desktop.png) · [mobile report](reports/java-ui/live-mobile.png). The saved UI exposes finding IDs, affected URLs, redirect chains and referring pages.

## Limits and owner work

Static HTML can miss JavaScript-only links. Canonical, heading, alt and sitemap checks have the limits documented in [METRICS.md](docs/METRICS.md). Truncation and unverified work remain visible. No rankings, traffic, accessibility compliance or official assessment grade is promised. Owner independent checks and the demo recording are still pending.
