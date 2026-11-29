from unittest.mock import AsyncMock

import httpx
import pytest

from app.config import Settings
from app.network import FetchError, PublicBackend, SafeFetcher, normalize_url, public_ip


@pytest.mark.parametrize(
    "url",
    [
        "http://127.0.0.1/",
        "http://10.0.0.1",
        "http://169.254.169.254",
        "http://[::1]",
        "http://[::ffff:127.0.0.1]",
        "http://224.0.0.1",
        "http://100.64.0.1",
        "http://localhost",
        "file:///etc/passwd",
        "https://user:pass@example.com",
        "http://example.com:8080",
        "http://example.com\\@127.0.0.1",
        "http://[64:ff9b::a00:1]",
    ],
)
def test_unsafe_url_rejected(url):
    with pytest.raises(FetchError):
        normalize_url(url)


def test_normalization_preserves_semantics():
    assert (
        normalize_url("HTTPS://Example.COM:443/Path?q=2&a=1#fragment")
        == "https://example.com/Path?q=2&a=1"
    )
    assert normalize_url("https://example.com/Path/") != normalize_url("https://example.com/Path")
    assert public_ip("8.8.8.8") and not public_ip("::ffff:192.168.1.1")


async def test_connection_backend_dials_checked_ip_and_rejects_mixed_dns(monkeypatch):
    backend = PublicBackend()
    backend.backend.connect_tcp = AsyncMock(return_value="stream")
    resolver = AsyncMock(return_value=["93.184.216.34"])
    monkeypatch.setattr("app.network.resolve_public", resolver)
    assert await backend.connect_tcp("example.com", 443) == "stream"
    assert backend.backend.connect_tcp.call_args.args[0] == "93.184.216.34"
    resolver.side_effect = FetchError("non-public")
    with pytest.raises(FetchError):
        await backend.connect_tcp("example.com", 443)
    assert backend.backend.connect_tcp.call_count == 1


async def test_public_to_private_redirect_is_blocked():
    transport = httpx.MockTransport(
        lambda request: httpx.Response(302, headers={"location": "http://10.0.0.1/"})
    )
    fetcher = SafeFetcher(Settings(), transport=transport)
    result = await fetcher.get("https://example.com/")
    assert result.error and fetcher.requests == 1
    await fetcher.close()


async def test_response_size_and_budget_do_not_become_success():
    fetcher = SafeFetcher(
        Settings(max_response_bytes=1024, max_requests=5),
        transport=httpx.MockTransport(
            lambda r: httpx.Response(200, stream=httpx.ByteStream(b"x" * 2000))
        ),
    )
    result = await fetcher.get("https://example.com/")
    assert result.error and not result.body
    fetcher.requests = 5
    result = await fetcher.get("https://example.com/another")
    assert result.error == "Request budget reached"
    await fetcher.close()


def test_production_rejects_unsafe_startup():
    with pytest.raises(ValueError):
        Settings(deployment_mode="production")
