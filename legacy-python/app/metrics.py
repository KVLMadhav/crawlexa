from app.scoring import group_score, summarize

NAMES = [
    "Title & description",
    "Broken internal links",
    "Crawl & indexing access",
    "Canonical consistency",
    "Page loading performance",
    "Main heading clarity",
    "Image alternative text",
    "Sitemap health & coverage",
]
WHY = [
    "Help people understand your pages in search results.",
    "Keep visitors and crawlers from reaching dead ends.",
    "Check whether intended marketing pages can be crawled and show any indexing restrictions.",
    "Make preferred page relationships clear to search engines.",
    "Help visitors see useful content quickly with less layout movement.",
    "Give each page a clear main heading.",
    "Support meaningful image alternatives for people using assistive technology.",
    "Help discovery and compare your audited canonical sample with inspected sitemaps.",
]


def build_report(
    pages,
    destinations,
    targets,
    robots_records,
    sitemap,
    performance,
    *,
    truncated=False,
    stats=None,
):
    groups: list[dict] = [
        {
            "id": i + 1,
            "name": name,
            "why": WHY[i],
            "view": "core" if i < 5 else "extended",
            "checks": [],
            "evidence": [],
        }
        for i, name in enumerate(NAMES)
    ]

    def check(group, key, status, title, url=None, detail=None, severity="review"):
        groups[group - 1]["checks"].append(
            {
                "id": f"m{group}:{key}",
                "status": status,
                "title": title,
                "url": url,
                "detail": detail,
                "severity": severity if status == "fail" else status,
            }
        )

    for index, (url, p) in enumerate(pages.items()):
        for label, values, lo, hi in (
            ("title", p["titles"], 30, 60),
            ("description", p["descriptions"], 70, 160),
        ):
            valid = len(values) == 1 and lo <= len(values[0]) <= hi
            check(
                1,
                f"{index}-{label}",
                "pass" if valid else "fail",
                f"{label.capitalize()} uses the assignment range",
                url,
                {
                    "values": values,
                    "counts": [len(x) for x in values],
                    "range": [lo, hi],
                    "duplicate": len(values) > 1,
                },
            )
        groups[0]["evidence"].append(
            {
                k: v
                for k, v in p.items()
                if k
                in {
                    "url",
                    "titles",
                    "descriptions",
                    "title_length",
                    "description_length",
                    "title_present",
                    "description_present",
                }
            }
        )
        status = "na" if not p["intended"] else "pass"
        check(
            3,
            f"{index}-access",
            status,
            "Page is accessible to this crawler",
            url,
            {
                "crawl_allowed": p["crawl_allowed"],
                "googlebot_crawl_allowed": p["googlebot_crawl_allowed"],
                "intended": p["intended"],
            },
        )
        check(
            3,
            f"{index}-index",
            "na" if not p["intended"] else "fail" if p["noindex"] else "pass",
            "No observed indexing restriction",
            url,
            {
                "meta": p["meta_directives"],
                "headers": p["header_directives"],
                "googlebot_noindex": p["googlebot_noindex"],
            },
        )
        can = p["canonicals"]
        groups[3]["evidence"].append(
            {"url": url, "declarations": can, "http_link_support": p["link_header_supported"]}
        )
        if not can:
            check(4, f"{index}-missing", "advisory", "Consider declaring a preferred URL", url)
        else:
            resolved = {c["resolved"] for c in can}
            check(
                4,
                f"{index}-syntax",
                "pass" if None not in resolved else "fail",
                "Canonical targets are valid public URLs",
                url,
            )
            check(
                4,
                f"{index}-consistent",
                "pass" if len(resolved) == 1 else "fail",
                "Canonical declarations agree",
                url,
            )
            for j, target in enumerate(sorted(x for x in resolved if x)):
                info = targets.get(target, {})
                state = info.get("status")
                error = info.get("error")
                check(
                    4,
                    f"{index}-{j}-accessible",
                    "unknown"
                    if error or not state
                    else "fail"
                    if state >= 400
                    else "pass"
                    if 200 <= state < 300
                    else "unknown",
                    "Declared canonical target is accessible",
                    url,
                    {"target": target, "self_reference": target == url, **info},
                )
                noindex = info.get("noindex")
                check(
                    4,
                    f"{index}-{j}-index",
                    "unknown" if noindex is None else "fail" if noindex else "pass",
                    "Canonical target has no contradictory indexing restriction",
                    url,
                    {"target": target},
                )
            path = set()
            current = url
            cycle = False
            while current in pages and current not in path:
                path.add(current)
                cs = {c["resolved"] for c in pages[current]["canonicals"]}
                if len(cs) != 1:
                    break
                nxt = next(iter(cs))
                if nxt == current:
                    break
                if nxt in path:
                    cycle = True
                    break
                current = nxt
            check(
                4,
                f"{index}-cycle",
                "fail" if cycle else "pass",
                "No cycle in the inspected canonical graph",
                url,
            )
        h1 = p["h1"]
        check(
            6,
            str(index),
            "pass" if len(h1) == 1 and h1[0] else "fail",
            "One nonempty main heading",
            url,
            {"count": len(h1), "text": h1, "empty_count": h1.count("")},
        )
        images = p["images"]
        groups[6]["evidence"].append(
            {
                "url": url,
                "total": len(images),
                "missing_alt": sum(x["alt"] is None for x in images),
                "empty_alt": sum(x["alt"] == "" for x in images),
                "nonempty_alt": sum(bool(x["alt"]) for x in images),
                "images": images,
            }
        )
        for image in images:
            check(
                7,
                f"{index}-{image['index']}",
                "fail" if image["alt"] is None else "pass",
                "Image has an alt attribute",
                url,
                image,
            )
    if pages and not any(p["images"] for p in pages.values()):
        check(7, "no-images", "na", "No supported image elements in audited pages")
    for index, (url, dest) in enumerate(destinations.items()):
        code = dest.get("status")
        state = (
            "fail"
            if code is not None and 400 <= code <= 599
            else "unknown"
            if dest.get("error") or code is None or not 200 <= code < 300
            else "pass"
        )
        check(
            2,
            str(index),
            state,
            "Internal destination responds successfully",
            url,
            dest,
            "high" if code and code >= 400 else "review",
        )
        if url not in pages:
            check(
                3,
                f"destination-{index}",
                "na"
                if not dest.get("intended", True)
                else "fail"
                if code and code >= 400
                else "unknown",
                "Discovered page accessibility",
                url,
                dest,
            )
    if not destinations:
        check(
            2,
            "none",
            "na" if pages else "unknown",
            "No internal link destinations in parsed sample",
        )
    groups[1]["evidence"] = list(destinations.values())
    groups[2]["evidence"] = list(robots_records.values())
    for index, run in enumerate(performance):
        for metric, threshold in (("lcp_ms", 2500), ("cls", 0.1)):
            value = run.get(metric)
            check(
                5,
                f"{index}-{metric}",
                "unknown" if value is None else "pass" if value <= threshold else "fail",
                "Lab "
                + ("largest contentful paint" if metric == "lcp_ms" else "cumulative layout shift"),
                run["url"],
                run,
            )
    groups[4]["evidence"] = performance
    for i, item in enumerate(sitemap.get("files", [])):
        check(8, str(i), item["status"], "Sitemap fetch and XML parsing", item["url"], item)
    for i, bad in enumerate(sitemap.get("inconsistent_entries", [])):
        check(8, f"entry-{i}", "fail", "Sitemap entry is consistent with this audit", detail=bad)
    if sitemap.get("truncated"):
        check(8, "truncated", "unknown", "Sitemap inspection is incomplete")
    groups[7]["evidence"] = [sitemap]
    if truncated:
        for group in groups:
            check(
                group["id"],
                "scope-limit",
                "unknown",
                "Audit limits leave some discovered scope unmeasured",
            )
    for group in groups:
        if not group["checks"]:
            check(group["id"], "unavailable", "unknown", "No measurement available for this group")
        group.update(group_score(group["checks"]))
        group["sample_size"] = len(group["evidence"]) if group["id"] in {2, 5, 8} else len(pages)
    findings = [
        c for g in groups for c in g["checks"] if c["status"] in {"fail", "advisory", "unknown"}
    ]
    action_text = {
        1: (
            "Review page titles and descriptions",
            "Rewrite missing or out-of-range metadata using the assignment ranges. Remove duplicate declarations.",
        ),
        2: (
            "Review confirmed broken internal destinations",
            "Update referring links or restore the destination. Check access restrictions and throttling before treating a page as removed.",
        ),
        3: (
            "Review access and indexing restrictions",
            "Check whether each restriction is intentional for the affected marketing page before changing it.",
        ),
        4: (
            "Resolve conflicting canonical signals",
            "Confirm the intended preferred page and align canonical declarations, target accessibility, and indexing directives.",
        ),
        5: (
            "Investigate the measured loading issues",
            "Review the listed lab measurements and test the affected page again after a focused change.",
        ),
        6: (
            "Give each page a clear main heading",
            "Review missing, empty, or multiple main headings against the project's one-heading convention.",
        ),
        7: (
            "Review images missing alternative attributes",
            "Add a useful alternative for meaningful images. Use an empty alternative for decorative images where appropriate.",
        ),
        8: (
            "Repair confirmed sitemap problems",
            "Review fetch failures, XML errors, and inconsistent URL entries in the inspected sitemap files.",
        ),
    }
    rule_actions = []
    for group in groups:
        failures = [c for c in group["checks"] if c["status"] == "fail"]
        if failures:
            title, step = action_text[group["id"]]
            rule_actions.append(
                {
                    "metric_id": group["id"],
                    "title": title,
                    "next_step": step,
                    "count": len(failures),
                    "priority": "high"
                    if any(c["severity"] == "high" for c in failures)
                    else "review",
                    "urls": sorted({c["url"] for c in failures if c["url"]}),
                }
            )
    rule_actions.sort(key=lambda a: (a["priority"] != "high", -a["count"], a["metric_id"]))
    return {
        "metric_version": "1.0",
        "groups": groups,
        "core": summarize(groups[:5], truncated=truncated),
        "extended": summarize(groups, truncated=truncated),
        "pages": list(pages.values()),
        "findings": findings,
        "rule_actions": rule_actions,
        "sitemap_coverage": sitemap.get("coverage"),
        "stats": stats or {},
        "scope": {
            "parsed_pages": len(pages),
            "truncated": truncated,
            "assumption": "Public marketing pages intended for indexing unless explicitly excluded",
            "limitations": [
                "HTML extraction does not execute JavaScript",
                "Lab performance applies only to listed measured pages",
                "No observed noindex does not prove indexing",
                "403/429 may mean restricted access or throttling",
                "Empty alt can be appropriate for decoration",
            ],
        },
    }
