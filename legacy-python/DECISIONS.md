# Decisions and assumptions

The marketing task is to identify useful fixes with inspectable evidence. The PDF's
mandatory metadata and broken-link checks remain metrics 1–2. Access, canonicals,
and measured loading complete the five-metric core. Headings, image alternatives,
and sitemap health extend that view to eight without changing the original core.
The separate sales assessment supplied quality categories, not product features.

Public product, feature, and pricing pages are presumed intended for indexing.
Users can exclude explicit path prefixes. Static HTML is the extraction scope;
JavaScript-only metadata remains a limitation. Title/description lengths count
Unicode code points after entity decoding and Unicode whitespace collapse.
The brief's ranges are assignment conventions, not Google ranking guarantees.

Scores use equal metric-group weights and versioned binary checks. Unknowns are
unmeasured, N/A and advisories are excluded, and zero remains zero. Missing
canonicals and sitemaps are advisory. Alt presence and a single nonempty H1 are
audit conventions, not proof of quality. Coverage makes a partial score provisional.
See docs/PLAN.md for atomic rules, worked arithmetic, and intentional access/link overlap.

A Python modular monolith, PostgreSQL queue, server-rendered pages and small
JavaScript keep the code approachable. Create-then-fetch interprets URL-in/JSON-out
asynchronously. Leases allow at-least-once recovery; tokens fence stale writes.
Gemini only explains stored findings, with shared conservative reservations and no
automatic generation retry. Uncertain external outcomes require explicit review.
The first release is local-only and rejects production mode pending egress review.

The expanded operational/security scope is substantially larger than the brief's
4–6 hour estimate. Owner understanding, independent verification, and a recorded
demo cannot be supplied by generated code and remain owner tasks.

Three decisions to revisit: (1) calibrate equal-weight scores with marketers rather
than implying ranking prediction; (2) expand JavaScript-aware extraction only if
needed and after browser isolation review; (3) assess whether a small product site
needs this expanded operations scope or a narrower submission.
