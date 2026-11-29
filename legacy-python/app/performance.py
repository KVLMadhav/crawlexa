import httpx
from sqlalchemy import text

from app.config import Settings
from app.db import engine


async def measure(urls: list[str], config: Settings):
    results = []
    for url in urls[:3]:
        base = {
            "url": url,
            "lcp_ms": None,
            "cls": None,
            "runs": 0,
            "kind": "lab",
            "error": "Isolated browser measurement is not configured",
        }
        if config.performance_enabled and config.performance_url:
            lock = engine().connect()
            try:
                allowed = lock.execute(text("SELECT pg_try_advisory_lock(9483725)")).scalar()
                lock.rollback()  # Session-scoped lock survives; no transaction spans browser work.
                if not allowed:
                    base["error"] = "Another browser measurement is active"
                    results.append(base)
                    continue
                async with httpx.AsyncClient(timeout=85, trust_env=False) as client:
                    response = await client.post(
                        config.performance_url + "/measure", json={"url": url}
                    )
                    response.raise_for_status()
                    data = response.json()
                    if data.get("url") != url or data.get("kind") != "lab":
                        raise ValueError("Invalid browser response")
                    for metric in ("lcp_ms", "cls"):
                        value = data.get(metric)
                        if value is not None and (not isinstance(value, (int, float)) or value < 0):
                            raise ValueError("Invalid lab measurement")
                    base.update(data)
            except (httpx.HTTPError, ValueError) as e:
                base["error"] = "Browser measurement unavailable: " + type(e).__name__
            finally:
                lock.execute(text("SELECT pg_advisory_unlock(9483725)"))
                lock.rollback()
                lock.close()
        results.append(base)
    return results
