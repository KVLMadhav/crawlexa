# Decisions

The original three-page SEO brief and the assessment workbook were inspected on 28 November 2026. The workbook concerns another sales assignment; only its quality standards were adapted. No candidate contact or repository instructions were acted on in this Java work.

**Java ownership.** The previous Python implementation did not meet the owner's Java requirement. It is archived with its history. Java 21, Spring Boot 3.5.16 and Spring AI 1.1.8 were selected as a compatible stable line, then actually compiled. JDBC suits explicit queue locking and JSON report/checkpoint storage; another persistence abstraction would add little here.

**Scope and ambiguity.** The mandatory metadata and broken-link metrics remain groups 1–2. Crawl/indexing access, canonicals and genuine mobile browser measurements complete the five-metric core because discoverability, URL consolidation and user experience matter to marketing. H1, image alternatives and sitemap sampled coverage extend it to eight. Exact origin is the crawl boundary. Public pages are presumed marketing/indexable unless explicitly excluded; observed restrictions do not prove actual search indexing.

**Measurement.** Entity-decoded text collapses Unicode whitespace and counts Unicode code points without NFC normalization. GET is authoritative for links; query order, encoded reserved characters, path case and trailing slash remain meaningful. 403/429 stay confirmed HTTP errors with explanatory wording. Network/robots/security failures stay unknown. No soft-404 or fragment detection is claimed.

**Scoring.** Equal group weights keep the combined metadata group from receiving double weight. Atomic checks are documented before interpretation. Unknowns do not pass; advisories and N/A do not penalize. Coverage and provisional status accompany numeric scores. Alt presence is checked per page, while per-image counts remain evidence. Missing canonicals/sitemaps are advisory.

**Durability and AI.** PostgreSQL claims, UUID leases, fenced writes and checkpoints replace in-memory background-only work. Sequential fetching favors politeness. Spring AI explains grouped measured findings; Java owns values, severity and scores. The owner's selected free-model policy allows Flash-Lite only. Carbon was not called. Generations are explicit, quota-reserved, cached and single-attempt; uncertain requests are not blindly retried.

**Three decisions to revisit:** broaden safe crawl scope across legitimate marketing subdomains; evaluate more representative browser samples and repeated runs; replace conservative token estimates with a verified provider count adapter if counting overhead is justified. Production egress/security, recovery/load testing, and owner understanding remain review work rather than claimed guarantees.
