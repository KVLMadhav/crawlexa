import time
from collections import deque
from datetime import UTC, datetime

from app.config import Settings
from app.extract import extract
from app.metrics import build_report
from app.network import SafeFetcher, origin
from app.performance import measure
from app.robots import Robots, intended
from app.sitemaps import inspect_sitemaps, sampled_coverage


async def crawl(
    url: str, config: Settings, exclusions=None, progress=None, transport=None, before_request=None
):
    started = time.monotonic()
    fetcher = SafeFetcher(config, transport=transport, before_request=before_request)
    robots = Robots(fetcher)
    fetcher.redirect_guard = robots.redirect_allowed
    pages: dict[str, dict] = {}
    destinations: dict[str, dict] = {}
    targets: dict[str, dict] = {}
    exclusions = exclusions or []
    truncated = False
    queue = deque([(url, 0)])
    visited: set[str] = set()
    root_origin = None
    performance: list[dict] = []
    sitemap: dict = {"files": [], "listed_urls": [], "truncated": True}

    def report():
        return build_report(
            pages,
            destinations,
            targets,
            robots.records,
            sitemap,
            performance,
            truncated=truncated,
            stats={
                "requests": fetcher.requests,
                "downloaded_bytes": fetcher.bytes,
                "duration_seconds": round(time.monotonic() - started, 3),
                "verified_at": datetime.now(UTC).isoformat(),
                "configuration": {
                    "max_pages": config.max_pages,
                    "max_depth": config.max_depth,
                    "max_destinations": config.max_destinations,
                    "max_requests": config.max_requests,
                    "audit_deadline_seconds": config.audit_deadline_seconds,
                    "performance_enabled": config.performance_enabled,
                },
                "unique_destinations": len(destinations),
                "link_occurrences": sum(d.get("occurrences", 0) for d in destinations.values()),
            },
        )

    async def notify(phase):
        if progress:
            await progress(phase, report())

    try:
        await notify("Validating website access")
        while queue:
            current, depth = queue.popleft()
            if current in visited:
                continue
            if (
                len(visited) >= config.max_destinations
                or time.monotonic() - started > config.audit_deadline_seconds - 15
            ):
                truncated = True
                break
            visited.add(current)
            access = await robots.allowed(current)
            if access is not True:
                info = destinations.setdefault(
                    current, {"url": current, "referrers": [], "occurrences": 0}
                )
                info.update(
                    error="Crawling prohibited" if access is False else "Robots access unknown",
                    status=None,
                    crawl_allowed=access,
                    intended=intended(current, exclusions),
                )
                await notify(f"Checking pages · {len(pages)} pages inspected")
                continue
            response = await fetcher.get(current)
            if current in destinations:
                destinations[current].update(
                    response.evidence(), intended=intended(current, exclusions)
                )
            if not response.error and response.status and 200 <= response.status < 300:
                if root_origin is None:
                    root_origin = origin(response.final_url)
                if origin(
                    response.final_url
                ) == root_origin and "text/html" in response.headers.get("content-type", ""):
                    if len(pages) < config.max_pages and depth <= config.max_depth:
                        if response.final_url in pages:
                            continue
                        page = extract(response.final_url, response.body, response.headers)
                        page.update(
                            crawl_allowed=True,
                            googlebot_crawl_allowed=await robots.allowed(
                                response.final_url, "Googlebot"
                            ),
                            intended=intended(response.final_url, exclusions),
                        )
                        pages[response.final_url] = page
                        for link in page["links"]:
                            if origin(link) != root_origin:
                                continue
                            if (
                                link not in destinations
                                and len(destinations) >= config.max_destinations
                            ):
                                truncated = True
                                continue
                            d = destinations.setdefault(
                                link, {"url": link, "referrers": [], "occurrences": 0}
                            )
                            if page["url"] not in d["referrers"]:
                                d["referrers"].append(page["url"])
                            d["occurrences"] += 1
                            if link in fetcher.cache:
                                d.update(fetcher.cache[link].evidence())
                            if link not in visited:
                                queue.append((link, depth + 1))
                    else:
                        truncated = True
            elif current == url:
                destinations.setdefault(
                    current, {"url": current, "referrers": [], "occurrences": 0}
                ).update(response.evidence())
            await notify(f"Checking pages · {len(pages)} pages inspected")
        for page in pages.values():
            for canonical in page["canonicals"]:
                target = canonical["resolved"]
                if not target or target in targets:
                    continue
                if await robots.allowed(target) is not True:
                    targets[target] = {"error": "Crawl prohibited or robots access unknown"}
                    continue
                fetched = await fetcher.get(target)
                info = fetched.evidence()
                if (
                    not fetched.error
                    and fetched.status
                    and 200 <= fetched.status < 300
                    and "text/html" in fetched.headers.get("content-type", "")
                ):
                    parsed = pages.get(fetched.final_url) or extract(
                        fetched.final_url, fetched.body, fetched.headers
                    )
                    info["noindex"] = parsed["noindex"]
                targets[target] = info
        await notify("Inspecting sitemaps")
        sitemap = await inspect_sitemaps(url, robots, fetcher)
        sitemap["coverage"] = sampled_coverage(pages, sitemap)
        await notify("Measuring sampled page loading")
        ordered = sorted(
            pages,
            key=lambda u: (
                u != url,
                not any(s in u.lower() for s in ("product", "pricing", "feature")),
                u,
            ),
        )
        # Browser only visits pages for which crawler access has already been established.
        performance = await measure(ordered[:3], config)
        await notify("Finishing measured results")
        return report()
    finally:
        await fetcher.close()
