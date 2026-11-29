"""Explicit live access check; never collected by pytest."""

import asyncio

from app.config import Settings
from app.network import SafeFetcher
from app.robots import Robots


async def main():
    fetcher = SafeFetcher(Settings())
    try:
        robots = Robots(fetcher)
        target = "https://plausible.io/"
        allowed = await robots.allowed(target)
        print("Crawler robots access:", allowed)
        if allowed is True:
            response = await fetcher.get(target)
            print("HTTP:", response.status, "error:", response.error, "bytes:", len(response.body))
    finally:
        await fetcher.close()


asyncio.run(main())
