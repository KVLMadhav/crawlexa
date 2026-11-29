"""Public-only HTTP, with address enforcement at the socket connection boundary."""

import asyncio
import ipaddress
import socket
import ssl
import time
from collections.abc import Awaitable, Callable
from dataclasses import dataclass, field
from datetime import UTC, datetime
from email.utils import parsedate_to_datetime
from urllib.parse import urljoin, urlsplit, urlunsplit

import httpcore
import httpx
from httpcore._backends.anyio import AnyIOBackend

from app.config import Settings


class FetchError(ValueError):
    pass


def retry_after_seconds(value: str) -> float | None:
    try:
        if value.strip().isdigit():
            return float(value.strip())
        return max(0.0, (parsedate_to_datetime(value) - datetime.now(UTC)).total_seconds())
    except (ValueError, TypeError, OverflowError):
        return None


def public_ip(address: str) -> bool:
    ip = ipaddress.ip_address(address)
    if isinstance(ip, ipaddress.IPv6Address):
        if ip.ipv4_mapped:
            return public_ip(str(ip.ipv4_mapped))
        # Block translation/tunnel ranges too; do not reinterpret an embedded private IP.
        if ip.sixtofour or ip.teredo or ip in ipaddress.ip_network("64:ff9b::/96"):
            return False
    return ip.is_global and not (ip.is_multicast or ip.is_reserved or ip.is_unspecified)


def normalize_url(value: str) -> str:
    if len(value) > 2048 or any(ord(c) < 33 for c in value) or "\\" in value:
        raise FetchError("Enter a public website URL without spaces or control characters.")
    try:
        p = urlsplit(value)
        if p.scheme.lower() not in {"http", "https"} or not p.hostname:
            raise FetchError("Use a complete http:// or https:// website URL.")
        if p.username is not None or p.password is not None:
            raise FetchError("URLs with embedded credentials are not allowed.")
        if p.port not in {None, 80 if p.scheme.lower() == "http" else 443}:
            raise FetchError("Only standard website ports are supported.")
        host = p.hostname.encode("idna").decode().lower().rstrip(".")
        try:
            if not public_ip(host):
                raise FetchError("Only public Internet addresses can be audited.")
        except ValueError as e:
            if isinstance(e, FetchError):
                raise
            if ":" in host or host in {"localhost", "metadata.google.internal"}:
                raise FetchError("This host is not a public website.") from e
        netloc = f"[{host}]" if ":" in host else host
        return urlunsplit((p.scheme.lower(), netloc, p.path or "/", p.query, ""))
    except (ValueError, UnicodeError) as e:
        if isinstance(e, FetchError):
            raise
        raise FetchError("The website URL is malformed.") from e


def origin(url: str) -> str:
    p = urlsplit(url)
    return f"{p.scheme}://{p.netloc}"


async def resolve_public(host: str, port: int) -> list[str]:
    try:
        addresses = await asyncio.wait_for(
            asyncio.get_running_loop().getaddrinfo(host, port, type=socket.SOCK_STREAM), 5
        )
    except (OSError, TimeoutError) as e:
        raise FetchError("The website address could not be resolved.") from e
    ips = list(dict.fromkeys(str(x[4][0]) for x in addresses))
    if not ips or not all(public_ip(ip) for ip in ips):
        raise FetchError("The website resolves to a non-public address.")
    return ips


class PublicBackend(httpcore.AsyncNetworkBackend):
    def __init__(self):
        self.backend = AnyIOBackend()

    async def connect_tcp(self, host, port, timeout=None, local_address=None, socket_options=None):
        ips = await resolve_public(host, port)
        # Dial a validated numeric IP. httpcore retains the original origin for SNI/TLS.
        return await self.backend.connect_tcp(ips[0], port, timeout, local_address, socket_options)

    async def connect_unix_socket(self, *args, **kwargs):
        raise FetchError("Unix sockets are not permitted.")

    async def sleep(self, seconds):
        await asyncio.sleep(seconds)


class CoreStream(httpx.AsyncByteStream):
    def __init__(self, stream):
        self.stream = stream

    async def __aiter__(self):
        async for chunk in self.stream:
            yield chunk

    async def aclose(self):
        await self.stream.aclose()


class PublicTransport(httpx.AsyncBaseTransport):
    def __init__(self):
        self.pool = httpcore.AsyncConnectionPool(
            ssl_context=ssl.create_default_context(),
            network_backend=PublicBackend(),
            max_connections=4,
            max_keepalive_connections=4,
        )

    async def handle_async_request(self, request):
        response = await self.pool.handle_async_request(
            httpcore.Request(
                method=request.method,
                url=httpcore.URL(
                    scheme=request.url.raw_scheme,
                    host=request.url.raw_host,
                    port=request.url.port,
                    target=request.url.raw_path,
                ),
                headers=request.headers.raw,
                content=request.stream,
                extensions=request.extensions,
            )
        )
        return httpx.Response(
            response.status,
            headers=response.headers,
            stream=CoreStream(response.stream),
            extensions=response.extensions,
        )

    async def aclose(self):
        await self.pool.aclose()


@dataclass
class Fetch:
    url: str
    final_url: str
    status: int | None = None
    headers: dict = field(default_factory=dict)
    body: bytes = b""
    redirects: list = field(default_factory=list)
    error: str | None = None
    verified_at: str = field(default_factory=lambda: datetime.now(UTC).isoformat())

    def evidence(self):
        return {
            "url": self.url,
            "final_url": self.final_url,
            "status": self.status,
            "redirects": self.redirects,
            "error": self.error,
            "verified_at": self.verified_at,
        }


class SafeFetcher:
    def __init__(self, config: Settings, transport=None, before_request=None):
        self.config = config
        self.client = httpx.AsyncClient(
            transport=transport or PublicTransport(),
            trust_env=False,
            follow_redirects=False,
            timeout=httpx.Timeout(config.fetch_timeout_seconds, pool=3),
            headers={"User-Agent": config.user_agent, "Accept-Encoding": "identity"},
        )
        self.cache: dict[str, Fetch] = {}
        self.requests = 0
        self.bytes = 0
        self.started = time.monotonic()
        self.before_request = before_request
        self.delays: dict[str, float] = {}
        self.last_request: dict[str, float] = {}
        self.cooldowns: dict[str, float] = {}
        self.redirect_guard: Callable[[str], Awaitable[bool]] | None = None

    async def get(self, url: str, *, guard_redirects=True) -> Fetch:
        url = normalize_url(url)
        if url in self.cache:
            return self.cache[url]
        result = Fetch(url=url, final_url=url)
        seen = set()
        try:
            for _ in range(6):
                current = result.final_url
                if current in seen:
                    raise FetchError("Redirect loop")
                seen.add(current)
                if self.requests >= self.config.max_requests:
                    raise FetchError("Request budget reached")
                if time.monotonic() - self.started > self.config.audit_deadline_seconds:
                    raise FetchError("Audit time budget reached")
                site = origin(current)
                delay = self.delays.get(site, 1.0)
                wait = (
                    max(self.cooldowns.get(site, 0), self.last_request.get(site, 0) + delay)
                    - time.monotonic()
                )
                if wait > self.config.audit_deadline_seconds - (time.monotonic() - self.started):
                    raise FetchError("Origin requested a delay beyond this audit's remaining time")
                if wait > 0:
                    await asyncio.sleep(wait)
                if self.before_request:
                    await self.before_request(site, delay)
                self.last_request[site] = time.monotonic()
                self.requests += 1
                async with self.client.stream("GET", current) as response:
                    result.status = response.status_code
                    result.headers = {k.lower(): v for k, v in response.headers.items()}
                    if "retry-after" in result.headers:
                        value = retry_after_seconds(result.headers["retry-after"])
                        if value is not None:
                            self.cooldowns[site] = time.monotonic() + value
                            if self.before_request:
                                await self.before_request(site, value, reserve_only=True)
                    if response.status_code in {301, 302, 303, 307, 308}:
                        target = normalize_url(
                            urljoin(current, response.headers.get("location", ""))
                        )
                        result.redirects.append(
                            {"from": current, "to": target, "status": response.status_code}
                        )
                        if (
                            guard_redirects
                            and self.redirect_guard
                            and not await self.redirect_guard(target)
                        ):
                            raise FetchError(
                                "Redirect destination is prohibited or robots access is unknown"
                            )
                        result.final_url = target
                        continue
                    if result.headers.get("content-encoding", "identity") not in {"identity", ""}:
                        raise FetchError(
                            "Unexpected HTTP compression; safe decompression not supported"
                        )
                    parts = []
                    size = 0
                    async for chunk in response.aiter_raw():
                        size += len(chunk)
                        self.bytes += len(chunk)
                        if size > self.config.max_response_bytes:
                            raise FetchError("Response exceeds download limit")
                        parts.append(chunk)
                    result.body = b"".join(parts)
                    break
            else:
                raise FetchError("Too many redirects")
        except (
            FetchError,
            httpx.HTTPError,
            httpcore.NetworkError,
            httpcore.TimeoutException,
            ssl.SSLError,
            OSError,
        ) as e:
            result.error = str(e) if isinstance(e, FetchError) else type(e).__name__
        self.cache[url] = result
        return result

    async def close(self):
        await self.client.aclose()
