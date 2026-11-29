import zlib
from collections import deque
from urllib.parse import urljoin

from defusedxml import ElementTree
from defusedxml.common import DefusedXmlException

from app.network import FetchError, normalize_url, origin


def xml_body(body: bytes, max_bytes=2_097_152) -> bytes:
    if body.startswith(b"\x1f\x8b"):
        decoder = zlib.decompressobj(16 + zlib.MAX_WBITS)
        data = decoder.decompress(body, max_bytes + 1)
        if (
            len(data) > max_bytes
            or decoder.unconsumed_tail
            or not decoder.eof
            or decoder.unused_data
        ):
            raise ValueError("Gzip sitemap exceeds limit or contains unsupported trailing data")
        return data
    if len(body) > max_bytes:
        raise ValueError("Sitemap exceeds byte limit")
    return body


def parse_sitemap(body: bytes):
    root = ElementTree.fromstring(
        xml_body(body), forbid_dtd=True, forbid_entities=True, forbid_external=True
    )
    kind = root.tag.rsplit("}", 1)[-1]
    if kind not in {"urlset", "sitemapindex"}:
        raise ValueError("Expected a sitemap URL set or sitemap index")
    values = []
    for child in root:
        for item in child:
            if item.tag.rsplit("}", 1)[-1] == "loc":
                values.append((item.text or "").strip())
    return kind, values


async def inspect_sitemaps(start: str, robots, fetcher):
    record = await robots.load(start)
    declared = record["sitemaps"]
    queue = deque((urljoin(start, u), 0, "robots.txt") for u in declared)
    queue.append((origin(start) + "/sitemap.xml", 0, "conventional"))
    seen: set[str] = set()
    listed: set[str] = set()
    files = []
    bad = []
    truncated = False
    while queue and len(seen) < 8:
        value, depth, source = queue.popleft()
        try:
            url = normalize_url(value)
        except FetchError:
            bad.append({"entry": value[:2048], "reason": "Malformed or unsafe sitemap URL"})
            continue
        if url in seen:
            continue
        seen.add(url)
        item = {"url": url, "source": source, "status": "unknown", "depth": depth}
        files.append(item)
        if await robots.allowed(url) is not True:
            item["reason"] = "Crawl prohibited or access could not be determined"
            truncated = True
            continue
        fetched = await fetcher.get(url)
        item["fetch"] = fetched.evidence()
        if fetched.error:
            item["reason"] = fetched.error
            truncated = True
            continue
        if fetched.status == 404 and source == "conventional":
            item["status"] = "advisory"
            item["reason"] = "No conventional sitemap found"
            continue
        if not fetched.status or not 200 <= fetched.status < 300:
            item["status"] = "fail"
            truncated = True
            continue
        try:
            kind, values = parse_sitemap(fetched.body)
        except (ValueError, ElementTree.ParseError, DefusedXmlException, zlib.error) as e:
            item["status"], item["reason"] = "fail", type(e).__name__
            truncated = True
            continue
        item.update(status="pass", kind=kind, entries=len(values))
        for raw in values:
            if len(listed) >= 5000:
                truncated = True
                break
            try:
                target = normalize_url(raw)
            except FetchError:
                bad.append({"entry": raw[:2048], "reason": "Malformed or unsafe listed URL"})
                continue
            if kind == "sitemapindex":
                if depth < 2:
                    queue.append((target, depth + 1, "sitemap index"))
                else:
                    truncated = True
            elif origin(target) != origin(start):
                bad.append({"entry": target, "reason": "Listed URL outside audited origin"})
            else:
                listed.add(target)
    truncated |= bool(queue)
    return {
        "files": files,
        "file_count": len(files),
        "listed_urls": sorted(listed),
        "unique_listed_urls": len(listed),
        "inconsistent_entries": bad[:100],
        "truncated": truncated,
        "limits": {"files": 8, "urls": 5000, "depth": 2, "bytes_per_file": 2097152},
    }


def sampled_coverage(pages: dict, sitemap: dict):
    eligible = set()
    excluded = 0
    for page in pages.values():
        targets = {c["resolved"] for c in page["canonicals"] if c["resolved"]}
        if not page["intended"] or page["noindex"]:
            continue
        if len(targets) != 1:
            excluded += 1
            continue
        target = next(iter(targets))
        canonical_page = pages.get(target)
        if canonical_page and canonical_page["intended"] and not canonical_page["noindex"]:
            target_targets = {c["resolved"] for c in canonical_page["canonicals"]}
            if target_targets == {target}:
                eligible.add(target)
                continue
        excluded += 1
    found = eligible & set(sitemap["listed_urls"])
    return {
        "numerator": len(found),
        "denominator": len(eligible),
        "percent": round(100 * len(found) / len(eligible), 2) if eligible else None,
        "partial": sitemap["truncated"],
        "eligible_urls": sorted(eligible),
        "missing_urls": sorted(eligible - found),
        "uncertain_canonical_pages_excluded": excluded,
        "scope": "Audited intended-indexable pages with established canonical relationships only",
    }
