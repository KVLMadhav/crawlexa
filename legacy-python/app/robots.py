from urllib.parse import urlsplit
from urllib.robotparser import RobotFileParser

from app.network import SafeFetcher, origin


class Robots:
    def __init__(self, fetcher: SafeFetcher):
        self.fetcher = fetcher
        self.records: dict[str, dict] = {}
        self.parsers: dict[str, RobotFileParser] = {}

    async def load(self, url: str):
        site = origin(url)
        if site in self.records:
            return self.records[site]
        response = await self.fetcher.get(site + "/robots.txt", guard_redirects=False)
        record = {
            "url": site + "/robots.txt",
            **response.evidence(),
            "sitemaps": [],
            "policy": "unknown",
        }
        if not response.error and response.status in {404, 410}:
            record["policy"] = "allow"
        elif not response.error and response.status in {401, 403}:
            record["policy"] = "deny"
        elif not response.error and response.status and 200 <= response.status < 300:
            content = response.body.decode("utf-8", errors="replace")
            if "<html" not in content[:300].lower():
                parser = RobotFileParser()
                parser.parse(content.splitlines())
                self.parsers[site] = parser
                delay = parser.crawl_delay("SignalAudit") or parser.crawl_delay("*") or 1
                self.fetcher.delays[site] = float(delay)
                record["policy"] = "rules"
                record["sitemaps"] = (parser.site_maps() or [])[:10]
                # Bounded robots rules retained as evidence, not arbitrary site page content.
                record["rules"] = content[:16000]
        self.records[site] = record
        return record

    async def allowed(self, url: str, agent="SignalAudit") -> bool | None:
        record = await self.load(url)
        if record["policy"] == "rules":
            return self.parsers[origin(url)].can_fetch(agent, url)
        return {"allow": True, "deny": False, "unknown": None}[record["policy"]]

    async def redirect_allowed(self, url):
        return await self.allowed(url) is True

    def crawl_delay(self, url: str) -> float:
        parser = self.parsers.get(origin(url))
        if not parser:
            return 1.0
        delay = parser.crawl_delay("SignalAudit") or parser.crawl_delay("*") or 1
        return float(delay)


def intended(url: str, exclusions: list[str]) -> bool:
    return not any(urlsplit(url).path.startswith(prefix) for prefix in exclusions)
