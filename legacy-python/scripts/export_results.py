"""Render results from a saved API export; never crawl or generate recommendations."""

import argparse
import json
from collections import Counter
from pathlib import Path


def render(audit: dict, runtime: dict) -> str:
    r = audit["report"]
    stats = r["stats"]
    lines = [
        "# Actual audit results",
        "",
        f"Website: {audit['url']}. Plausible was selected as an understandable public analytics product with feature pages. Public access and SignalAudit robots permission were checked before selection.",
        "",
        f"Audit ID: `{audit['id']}`. Started: {audit['created']} (UTC). Final status: **{audit['status']}**.",
        "",
        f"Application: Python {runtime['python']} on {runtime['platform']}; PostgreSQL 17 container. "
        + ", ".join(f"{n} {v}" for n, v in runtime["packages"].items())
        + ". [Recorded runtime versions](reports/runtime-versions.json).",
        "",
        "## Scope and configuration",
        "",
        f"Recorded settings: `{json.dumps(stats.get('configuration', {}), sort_keys=True)}`.",
        "",
        "This verification run intentionally used an eight-page, forty-destination sample. Defaults allow twenty-five pages and one hundred fifty destinations. Public marketing pages were presumed intended-indexable except /login, /register, /docs and /blog prefixes. This is a bounded sample, not a whole-site assessment.",
        "",
        f"Observed: {r['scope']['parsed_pages']} parsed HTML pages, {stats['unique_destinations']} unique internal destinations, {stats['requests']} crawler HTTP requests, {stats['downloaded_bytes']} crawler bytes, {stats['duration_seconds']} seconds. Browser requests are counted separately below.",
        "",
        "| View | Score | Measured checks | Unknown | Interpretation |",
        "|---|---:|---:|---:|---|",
    ]
    for key in ("core", "extended"):
        score = r[key]
        lines.append(
            f"| {key} | {score['score']} | {score['measured_checks']}/{score['applicable_checks']} | {score['unknown_checks']} | {'Provisional' if score['provisional'] else 'Measured sample'} |"
        )
    lines += [
        "",
        "## Eight metric groups",
        "",
        "| Metric | Score | Pass | Fail | Unknown | Advisory | N/A |",
        "|---|---:|---:|---:|---:|---:|---:|",
    ]
    for group in r["groups"]:
        counts = Counter(c["status"] for c in group["checks"])
        lines.append(
            f"| {group['id']}. {group['name']} | {group['score'] if group['score'] is not None else 'Unavailable'} | "
            + " | ".join(str(counts[k]) for k in ("pass", "fail", "unknown", "advisory", "na"))
            + " |"
        )
    performance = r["groups"][4]["evidence"]
    lines += [
        "",
        "## Actual browser lab measurements",
        "",
        "| Page URL | LCP (ms) | CLS | Runs | UTC timestamp |",
        "|---|---:|---:|---:|---|",
    ]
    for run in performance:
        lines.append(
            f"| {run['url']} | {run.get('lcp_ms')} | {run.get('cls')} | {run.get('runs', 0)} | {run.get('timestamp', 'Unavailable')} |"
        )
    lines += [
        "",
        "Lighthouse 13.6.0, Chromium 156, mobile simulated throttling: RTT 150 ms, throughput 1,638.4 Kbps and CPU slowdown multiplier 4. Complete emulation/network settings and user agents are in the JSON evidence. Interpretation uses lab LCP <=2,500 ms and CLS <=0.1. No INP was measured.",
        "",
        f"Observed browser supporting requests: {sum(p.get('requests', 0) for p in performance)}. Observed browser received bytes: {sum(p.get('bytes', 0) for p in performance)}. These counts are separate from crawler traffic.",
        "",
        "Each page has one run. Values vary with network, cache, load and configuration. An earlier standalone homepage diagnostic measured LCP 3,194.05 ms and CLS 0; it is a separate run excluded from these scores. Neither run establishes stable statistics or field Core Web Vitals. Sampled performance is not applied to unmeasured pages.",
        "",
        "## Evidence and actions",
        "",
        "[Full structured report](reports/plausible-live.json) contains affected URLs, normalized metadata, referrers, final HTTP results, canonical declarations, images, sitemaps and timestamps. The saved application report exposes the same evidence.",
        "",
        f"Gemini status: **{audit['recommendations']['status']}**. No owner-supplied key was used; no real provider recommendations were generated. The following actions are deterministic application rules:",
        "",
    ]
    for action in r.get("rule_actions", []):
        lines.append(
            f"- **{action['title']}**: {action['next_step']} {action['count']} failing checks; {len(action['urls'])} affected URLs."
        )
    coverage = r.get("sitemap_coverage")
    if coverage:
        lines += [
            "",
            "## Sitemap sampled coverage",
            "",
            f"{coverage['numerator']}/{coverage['denominator']} eligible audited canonical pages were listed ({coverage['percent']}%). Sitemap inspection partial: {coverage['partial']}. Uncertain canonical pages excluded: {coverage['uncertain_canonical_pages_excluded']}. The denominator is the audited canonical sample, not every page on the website.",
        ]
    lines += [
        "",
        "## Limitations and ownership",
        "",
        "Scores remain provisional because limits left some discovered scope unmeasured. Unknowns are never passes; N/A and advisories do not inflate scores. Metadata ranges and the heading rule are assignment conventions, not ranking guarantees. Static extraction can miss JavaScript-only content.",
        "",
        "Sandbox and basic egress checks passed locally after configuration fixes. Exhaustive adversarial browser egress/budget testing and independent production review remain outstanding. See [verification](VERIFICATION.md).",
        "",
        "Real Gemini verification, owner independent code/arithmetic checks and an owner-recorded demo remain pending. These are actual app measurements, not fixture data or evidence of owner understanding.",
    ]
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True, type=Path, help="Saved authenticated API JSON")
    parser.add_argument(
        "--runtime", required=True, type=Path, help="Recorded application runtime JSON"
    )
    args = parser.parse_args()
    audit = json.loads(args.input.read_text(encoding="utf-8-sig"))
    runtime = json.loads(args.runtime.read_text(encoding="utf-8-sig"))
    if audit["status"] in {"queued", "running"}:
        parser.error("Wait for the audit to settle")
    root = Path(__file__).resolve().parents[1]
    (root / "reports" / "plausible-live.json").write_text(
        json.dumps(audit, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    (root / "RESULTS.md").write_text(render(audit, runtime), encoding="utf-8")
    print("Exported recorded audit:", audit["id"])


if __name__ == "__main__":
    main()
