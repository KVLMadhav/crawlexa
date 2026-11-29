# Comparison with the nine selected repositories

Review date: 2026-11-28 UTC. All nine selected repositories were fetched read-only at their recorded HEAD commits. READMEs, file trees, selected implementation modules and selected test modules were inspected. No external project was installed, executed, copied into Signal, or ranked by an invented official score. Repository statements about live calls, independent work and deployments are author claims unless explicitly reproduced.

## First: compare the problem statements

The original SEO PDF was inspected in full. The original sales assignment brief was not separately supplied; its scope below is reconstructed from the repositories and the supplied assessment workbook. This distinction matters when judging compliance.

| Dimension | Supplied sales/BI projects | Original SEO assignment | Signal’s expanded owner request |
|---|---|---|---|
| User input | A sales dataset and a business question | Public product website URL | URL plus optional intended-indexing exclusions |
| Evidence | Supplied transaction rows | Fresh crawl results with page URLs | Crawl, directives, canonical graph, images, sitemaps, isolated lab runs |
| Required outputs | Revenue, top product, monthly trend, top region, month comparison; workbook expects at least four of five | Five SEO metrics: title/description and broken links mandatory; three chosen; overall score; prioritized LLM actions | Original five identifiable, plus three extended groups, two transparent scores, coverage, saved/exportable reports |
| AI role | Interpret question into a validated intent/plan or guarded SQL | Explain crawler findings and prioritize actions | Explanation only; no scoring, fetching, code, SQL or settings authority |
| Correctness challenge | Revenue definition, returns, discounts, missing prices, dates | HTTP/HTML evidence, page coverage, unknown states, scoring | Those plus SSRF, DNS rebinding, browser execution, quotas, recovery and ownership |
| Typical state/workload | Small mostly static CSV/SQLite and short query request | Bounded crawl; any suitable stack permitted | PostgreSQL durable queue, multiple worker coordination, isolated lab |
| Owner evidence | Reasoned decisions, debugging and independent calculation | Explain/modify the submitted project; concise AI-usage note and demo | Same ownership requirement remains; additional code does not satisfy it |

There is no basis for saying a sales project fails because it does not crawl or that Signal fails because it does not answer revenue questions. Relevant shared criteria are deterministic arithmetic, provenance, safe AI authority, errors, testing, maintainability, documentation and genuine ownership. SQLite is proportionate for many small sales submissions; PostgreSQL is justified here by durable concurrent jobs.

## Then: compare engineering and submission quality

| Area | Signal evidence | Comparison judgment |
|---|---|---|
| Deterministic calculations | Versioned metric and equal-group scoring code with independent arithmetic tests | Aligned with the strongest submissions. Hasini and Aiheka also add separate calculation cross-checks; this principle is not unique to Signal. |
| Data provenance | Per-page evidence, status timestamps, referrers, unknown/N/A, coverage limits | Broad and appropriate for dynamic web data. It is not meaningfully ranked against revenue handling without separate task-specific tests. |
| AI authority | Only grounded advice, known finding IDs, strict schema, code severity, no model SQL or tools | Narrower authority than the text-to-SQL projects; comparable in spirit to the fixed-intent projects. No real Gemini key verification yet. |
| Backend/concurrency | PostgreSQL migrations, authenticated reports, transactional job claiming, leases/fencing, global reservations | More operational scope than most inspected SQLite examples. Broader infrastructure does not establish better correctness or assignment fit. |
| Network/browser security | Socket-bound public-IP checks and isolated sandboxed Lighthouse behind public-only proxy | A real SEO-specific strength and responsibility. Basic denial/sandbox tests were run; exhaustive production egress assurance is still pending. |
| Tests | Our tests were actually executed, including PostgreSQL concurrency and interface checks; see VERIFICATION.md | External test files were inspected but not run. Counts or README badges cannot establish a fair runtime ranking. |
| Interface | Our real app reviewed at desktop/tablet/mobile sizes, including a sign-in regression fix | Intentional design is demonstrated locally. Other UIs were not all rendered, so no defensible claim of best UI among 30. |
| Simplicity | Small modules but five runtime services with performance enabled | Weaker proportionality than the simplest strong submissions. This complexity follows the expanded prompt, not the original five-metric assignment. |
| Real provider evidence | SDK path mocked; owner-key call still pending | An explicit submission gap. A mocked adapter is not evidence of successful provider access. Other authors’ success claims were not independently confirmed. |
| Owner independence | Learning exercises and an honest pending item | Currently weaker evidence than the best documented submissions. Generated ownership narratives or copied debugging stories must never be added. |
| Handoff/demo | Startup/docs/results and demo outline; no genuine owner recording | Not submission-complete until the owner can explain and change it, run an independent check, verify AI and record the demonstration. |

## Repository-by-repository inspection

Links below are pinned to the commits actually inspected. “Test files found” is a filename inventory, including possible provider probes, not tests passed or verified coverage. Only selected test bodies were read.

| Repository and inspected commit | Visible design | Test files found | What it teaches us / qualification |
|---|---|---:|---|
| [hasini-venisetti/sales-analytics-ai](https://github.com/hasini-venisetti/sales-analytics-ai/tree/cff6ab565c603a7766be3d3abffbb0f4191035fc) · `cff6ab565c` | Gemini guarded text-to-SQL, SQLite, independent Pandas checks | 8 | Strong benchmark for evidence and explicit assumptions; do not replace independent checking with feature count. |
| [srinidhinarra/ai-bi-assistant](https://github.com/srinidhinarra/ai-bi-assistant/tree/cae85b92be7f152085d0aa851193e1481d8ea2d1) · `cae85b92be` | Gemini SELECT generation, read-only SQLite, deterministic answer formatting | 1 | Compact scope and specific debugging narrative; live-provider claims remain author reports until reproduced. |
| [Vaishnaviakula18/RSG-Chatbot](https://github.com/Vaishnaviakula18/RSG-Chatbot/tree/ce6df6341a16530289f2584e344df050b534ac59) · `ce6df6341a` | Validated OpenAI intent/plan, fixed parameterized SQL, SQLite | 2 | Similar strict AI boundary. Current AI_USAGE still labels itself a draft, despite the historical assessment. |
| [thriveni2810/mini-bi](https://github.com/thriveni2810/mini-bi/tree/7f1fe1a1c84a36c5f3a9ce58a00f274afa927b14) · `7f1fe1a1c8` | Flask, SQLite, fixed intents, optional Anthropic interpretation | 1 | Excellent proportionality lesson: small understandable implementation; optional real LLM was documented as unverified. |
| [Harikasangepu/mini-ai-business-intelligence-assistant](https://github.com/Harikasangepu/mini-ai-business-intelligence-assistant/tree/f9c4e5d9a85c0a101f137bbd545cde8da1706fad) · `f9c4e5d9a8` | FastAPI, Streamlit, SQLite, Gemini interpretation/fallback | 5 | Separated API/UI and deterministic figures; Signal adds different crawler and asynchronous-job risks. |
| [Srilaxmi984/AI_BI_Assistant](https://github.com/Srilaxmi984/AI_BI_Assistant/tree/c2b9acb133fc0a98dcba9501ef22aab60862d97b) · `c2b9acb133` | FastAPI, SQLite, deterministic benchmark engine plus guarded Gemini SQL | 8 | Explicit mode labels and an inspectable execution trace are useful product patterns. |
| [aiheka/ai-bi-assistant](https://github.com/aiheka/ai-bi-assistant/tree/2a4380455e7f203d4cc1505da186a823576b8662) · `2a4380455e` | Flask, fixed intent plans and parameterized SQLite, independent checks | 1 | Strong safety/verification comparator; SQL is not delegated to the model. |
| [laharidaram/mini-ai-business-assistant](https://github.com/laharidaram/mini-ai-business-assistant/tree/399468b9dd822955a9c22a3ac25c58bdd8e0a08d) · `399468b9dd` | FastAPI, SQLite, structured interpretation and deterministic query functions | 2 | Substantial logic/API test modules visible; raw test-function counts do not establish quality or passing behavior. |
| [Veda-Swarup/mini-ai-bi-assistant](https://github.com/Veda-Swarup/mini-ai-bi-assistant/tree/bbf8a348e1d904cd24c243feacb5aa78014f3669) · `bbf8a348e1` | FastAPI, SQLite, sqlglot AST guard, read-only connection, bounded SQL retry | 4 | A stronger SQL validation example than keyword checks; its model-written SQL is outside the SEO requirement. |

## Assessment

Signal is an ambitious, evidence-oriented local SEO implementation with substantial backend and security work. It is a credible engineering project, but there is no evidence to call it first among these repositories or guarantee a higher evaluation. The strongest external submissions show that focused scope, independent checking and the owner’s ability to reason about the code can outweigh additional infrastructure.

For this owner today, the highest-value improvements are: complete the real Gemini verification without sharing the key; independently predict and check one extraction/scoring case; explain the job/SSRF boundaries; record the short demo; and remove or defer any complexity the owner cannot maintain. Broader monitoring, OS-level reproducibility and exhaustive browser egress/budget testing remain release work. The sales assessment’s historical scores are context, not a new official SEO score.

No source code or personal ownership narrative was copied from these repositories. The research clones and full inspection evidence stay under `D:\Codex-temp\ai-marketing`; the delivered [inspection index](../reports/repository-review-index.json) records provenance without vendoring external projects.
