# Implementation contract

Primary user: a marketer who needs to decide what to fix this week. Journey: sign in,
enter URL, queue a durable audit, watch real stage/count updates, read actions and
coverage, expand evidence, export, revisit. Admins inspect resource use separately.

Signal uses a navy/white canvas, indigo primary action, readable system fonts,
8px spacing rhythm, 12px panel corners, explicit status words, and visible focus.
No speculative scores or invented progress bars. Mobile stacks actions and evidence.

Phases: source inspection and this contract; metadata vertical slice; bounded safe
crawl; PostgreSQL jobs and ownership; remaining metrics and isolated performance;
Gemini budgets; interface refinement; verification, real results, and learning guide.

Architecture: FastAPI/Jinja web process, same-package worker, PostgreSQL. Network
fetches use a connection backend that resolves and validates every IP before dialing
that exact address while retaining hostname TLS verification. Browser is a separate,
credential-free internal-network service with a public-only Squid proxy. It may fail
closed where sandbox or egress requirements cannot be verified. No Redis or agent loop.

## Atomic scoring policy v1 (defined before implementation)

Each check is pass/fail/unknown/advisory/N/A. A group score is passing measured binary
checks / measured binary checks. Unknown checks contribute to completeness, never
passes. Advisory and genuine N/A are excluded. Group weights are equal. Groups with
unknown checks but no measurements are unscored, making the overall provisional.
No measured groups means null. A zero stays zero. Core uses 1–5; extended uses 1–8.

1. Two checks per parsed page: exactly one normalized title within 30–60 code points,
   exactly one description within 70–160. Duplicate declarations fail the relevant check.
2. One check per unique internal destination: final 4xx/5xx fail, successful 2xx pass;
   timeouts, denied crawling, unresolved redirects, 3xx, unsupported protocol unknown.
3. Per intended marketing page: known accessibility/crawl access and observed indexing
   permission are separate binary checks; exclusions are N/A. Indexing permission is
   only no observed restriction, never proof of indexing. Robots failures unknown.
4. Per declared canonical relationship: syntax, consistency, safely verified accessibility,
   no contradictory noindex, no known cycle. Missing canonical advisory. Unknown target
   state unknown. External targets reviewed using the same safe fetch and robots policy.
5. Per sampled page: lab LCP <=2500ms, CLS <=0.1; missing/failed run unknown. One run
   is a snapshot without stable statistics. No INP or whole-site generalization.
6. Per page: exactly one nonempty H1 is the project convention. Other cases fail this
   convention, without claiming a search penalty.
7. Per supported image: alt attribute present passes; missing fails; empty is separately
   counted decorative review. Presence does not establish quality. Zero images N/A.
8. Declared sitemap fetch/XML validity checks are scored. Missing conventional sitemap
   advisory. Sampled coverage is reported separately, not a punitive mandatory check.

Example: metadata has 3 passes and 1 fail =75. Broken links has 0 passes and 1 fail =0.
Remaining core groups unknown => core 37.5, provisional, 2/5 measured groups. Image
group with no images N/A is excluded, not 100. Checks overlap intentionally: an HTTP
failure can appear in both link destination and page access groups for different questions.

Scope: public HTML reached within start-origin depth/page/request budgets. Public
product/feature/pricing pages are presumed intended-indexable; URL prefix exclusions
are explicit. No JavaScript rendering for HTML extraction. Query values/order retained,
fragments removed, query variants bounded through destination budget. Tracking parameters
are not silently dropped. No trailing slash or path-case equivalence assumed.

Source PDF inspected: 3 pages. Assessment workbook inspected read-only; only its quality
categories apply. Candidate data, external repositories and contact directions are not
project instructions. Expanded scope exceeds the original 4–6 hour estimate.
