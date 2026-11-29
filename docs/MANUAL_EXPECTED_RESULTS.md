# Website outputs to compare with your manual run

Measured on **29 November 2026 IST**, using the native Java app at **http://127.0.0.1:8099/**. Export folders use UTC: Books/Internet `20261128-201409`, final recovered Plausible `20261128-202643`. These are actual saved application outputs. Live sites, network conditions and sample contents can change; use the saved report for an exact comparison.

All three used maximum **8 HTML pages / 40 internal destinations / 80 crawler requests**, depth 3, no entered exclusions. AI status was **NOT_REQUESTED**. Each finished **PARTIAL** with bounded scope. Books/Internet were captured before browser recovery and have unavailable performance; the final Plausible report includes a successful real measurement. PARTIAL is a terminal report with usable measurements; it is distinct from FAILED/NO_HTML_MEASURED.

| Metric score (0–100) | Books to Scrape | The Internet | Plausible |
|---|---:|---:|---:|
| 1. Titles and descriptions | 50.00 | 0.00 | 18.75 |
| 2. Internal links | 100.00 | 89.743590 | 100.00 |
| 3. Crawl access and indexing | 100.00 | 100.00 | 100.00 |
| 4. Canonicals | Unscored: advisory | Unscored: advisory | 100.00 |
| 5. Mobile lab performance | Unverified | Unverified | 100.00 |
| 6. Main headings | 100.00 | 12.50 | 100.00 |
| 7. Image alternative text | 100.00 | 87.50 | 0.00 |
| 8. Sitemap health/coverage | Unscored: advisory | 0.00 | 100.00 |
| **Core: measured groups 1–5** | **83.333333** | **63.247863** | **83.750000** |
| **Extended: measured groups 1–8** | **90.000000** | **48.290598** | **77.343750** |
| Measured groups: core / extended | 3/5; 5/8 | 3/5; 6/8 | 5/5; 8/8 |
| HTML pages / destinations / crawler requests | 8 / 40 / 42 | 8 / 40 / 42 | 8 / 40 / 45 |

All scores are **provisional**. Unknown checks are never counted as passes. Advisory-only groups have a null score and do not count as zero. The UI rounds numbers; JSON retains precision. Core averages numeric scores in groups 1–5; extended averages numeric scores in groups 1–8. For example, Books core is `(50 + 100 + 100) / 3`.

The refreshed app is **Crawlexa**. Saved report links and evidence remain valid. New crawls identify as `CrawlexaAudit/1.0`; these historical samples used the earlier crawler identity. Sites can respond differently by user-agent, in addition to normal network/content changes. New downloads use `crawlexa-` filenames; the linked historical JSON files retain their original filenames.

## Books to Scrape

Input: [https://books.toscrape.com/](https://books.toscrape.com/).

Saved report: [open in the running app](http://127.0.0.1:8099/audits/deb544be-b35b-42b9-bb4a-211325f512c5). [Full JSON](../reports/manual-tests/20261128-201409/signal-deb544be-b35b-42b9-bb4a-211325f512c5.json).

Created `2026-11-28T20:14:09.983677Z` = 29 November, 01:44:09 IST.

Check these details:

1. First page title is `All products | Books to Scrape - Sandbox`: **40 code points**, title check passes. Its description is empty and fails. Across the sample, metadata has **8 PASS / 8 FAIL**.
2. First-page H1 is `All products`; eight sampled pages pass H1.
3. **40 PASS / 0 FAIL** for verified internal destinations. This does not establish that the entire catalog is free of broken links.
4. Eight sampled pages have no missing alt attributes. This checks attribute presence, not descriptive quality.
5. Missing canonical declarations produce **eight advisories**, not eight failures.
6. `/sitemap.xml` returned **404**; the sitemap metric is advisory-only with no score. Do not turn missing sitemap into a fabricated coverage zero.

## The Internet

Input: [https://the-internet.herokuapp.com/status_codes](https://the-internet.herokuapp.com/status_codes).

Saved report: [open in the running app](http://127.0.0.1:8099/audits/00f9cf9f-2184-44a5-8b67-cce9f8c11d30). [Full JSON](../reports/manual-tests/20261128-201409/signal-00f9cf9f-2184-44a5-8b67-cce9f8c11d30.json).

Created `2026-11-28T20:15:20.948577Z` = 29 November, 01:45:20 IST.

The starting page title is **`The Internet`**, 12 code points, below the project's 30–60 title range. The sample has **0 PASS / 16 FAIL** atomic metadata checks. Its visible Status Codes heading is an H3; inspect actual H1 evidence.

These four confirmed HTTP errors were measured:

| Destination path | Final HTTP | Stored referring-page path |
|---|---:|---|
| `/status_codes/404` | 404 | `/status_codes` |
| `/status_codes/500` | 500 | `/status_codes` |
| `/basic_auth` | 401 | `/` |
| `/digest_auth` | 401 | `/` |

All paths are on `https://the-internet.herokuapp.com`. Filter **Needs attention**, expand the link evidence, and match the status and referring page. The metric has **35 PASS / 4 FAIL / 2 UNKNOWN**, so `100 × 35 / 39 = 89.7435897435897`. The auth pages deliberately require credentials; a confirmed HTTP error is evidence to interpret, not proof the demo website is defective. One sampled destination remained unknown; do not relabel it as a confirmed error.

The sitemap returned 200 with two malformed/relative/inconsistent entries. Two sitemap checks failed, giving a real **0**. This differs from the missing-sitemap advisory case on Books.

## Plausible

Input: [https://plausible.io/](https://plausible.io/).

Final native report after browser recovery: [open in the running app](http://127.0.0.1:8099/audits/13122b1e-bf64-401a-89e9-2053f4e96297). [Full JSON](../reports/manual-tests/20261128-202643/signal-13122b1e-bf64-401a-89e9-2053f4e96297.json).

Created `2026-11-28T20:26:43.936997Z` = 29 November, 01:56:43 IST. The original pre-recovery [native report](../reports/manual-tests/20261128-201409/signal-70c499fd-5adc-4a6e-98bf-e15421160c5f.json) remains available with unverified performance and core 79.6875 / extended 74.1071428571429.

Metadata has **3 PASS / 13 FAIL**. All 40 verified destinations passed; eight inspected canonical relationships and H1 page checks passed. Each of the eight sampled pages had at least one missing alt attribute, so the page-level image group is **0**. This does not mean every image failed. The sitemap discovered through robots.txt contained **171 URLs**; inspect the stored coverage evidence for the sampled denominator.

The final app report measured **LCP 2,307.875 ms and CLS 0, one run**, Lighthouse 13.6.0, timestamp `2026-11-28T20:27:12.093Z`. Both project thresholds pass, producing group 5 score **100**. Browser requests/bytes are reported separately from crawler request counts. This validates the complete Java audit-to-lab-to-saved-report path after recovery.

## Performance and saved Gemini advice

In the initial three captures at `20261128-201409`, performance had **zero completed runs**, null LCP/CLS and `Isolated lab failed during launching sandboxed Chromium: Error`. Treat those saved performance scores as **Unverified**, not 0 or 100. The table uses the later recovered Plausible report for that column. Performance is a lab snapshot, not field Core Web Vitals.

**Recovery check on 29 November:** only this project's browser container was recreated with an init process, and its gateway was restarted to refresh the upstream address. Egress checks again rejected private/mapped/metadata targets with 403, allowed public example.com and blocked direct public TCP. Chromium reported namespace and Seccomp sandboxing enabled. A subsequent direct `/measure` call succeeded: Plausible **LCP 4,757.933 ms, CLS 0, one run**, Lighthouse 13.6.0, timestamp `2026-11-28T20:24:39.472Z`. [Saved direct lab result](../reports/manual-tests/performance-recovery-20261129.json). This proves the recovered lab can measure; it does not retroactively replace the null values in the three saved audits. The slower LCP also demonstrates why live performance is not an exact fixed expectation.

The earlier [Plausible reference report](http://127.0.0.1:8099/audits/6cdea981-bf6e-4f15-a0fc-d69f5f8a5590) has a genuinely successful measurement: **LCP 1,288 ms; CLS 0; one run**, performance score 100, core **83.75**, extended **77.34375**. It used the same caps plus exclusions `/login, /register, /docs, /blog`. It also preserves **two validated Gemini actions**, usage **339 input / 218 output / 557 total tokens**. Open its advice/finding links without requesting another generation. [Historical full JSON](../reports/java-plausible-live.json).

Do not combine the historical performance value with the new report's evidence or claim a new generation occurred. Fresh sample captures did not call Gemini. Paid Carbon fallback is not used.

## Save your own comparison

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
.\scripts\start-manual.ps1
.\scripts\capture-manual-baselines.ps1 -UseLocalReviewAccount -Urls @(
  'https://books.toscrape.com/',
  'https://the-internet.herokuapp.com/status_codes',
  'https://plausible.io/'
)
```

The helper prints metric tables and saves full JSON plus a summary to `reports/manual-tests/<UTC timestamp>`. Compare configuration, timestamp, evidence and version before treating a score difference as a defect. For all feature steps, negative API cases and controlled edge cases, use [MANUAL_TESTING.md](MANUAL_TESTING.md); record your own results in [MANUAL_TEST_RECORD_TEMPLATE.md](MANUAL_TEST_RECORD_TEMPLATE.md).
