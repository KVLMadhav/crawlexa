import gzip
from xml.etree.ElementTree import ParseError

import httpx
import pytest
from defusedxml.common import DefusedXmlException

from app.config import Settings
from app.crawler import crawl
from app.extract import extract
from app.metrics import build_report
from app.scoring import group_score, summarize
from app.sitemaps import parse_sitemap, sampled_coverage, xml_body

SITE = "https://example.com/"


def html(title="A" * 30, description="D" * 70, extra=""):
    return f'<title>{title}</title><meta name="description" content="{description}"><h1>Product</h1>{extra}'.encode()


def report_for(body):
    p = extract(SITE, body, {})
    p.update(intended=True, crawl_allowed=True, googlebot_crawl_allowed=True)
    return build_report({SITE: p}, {}, {}, {}, {"files": []}, [])


@pytest.mark.parametrize(
    "length,expected", [(29, "fail"), (30, "pass"), (60, "pass"), (61, "fail")]
)
def test_title_boundaries(length, expected):
    assert report_for(html(title="x" * length))["groups"][0]["checks"][0]["status"] == expected


@pytest.mark.parametrize(
    "length,expected", [(69, "fail"), (70, "pass"), (160, "pass"), (161, "fail")]
)
def test_description_boundaries(length, expected):
    assert (
        report_for(html(description="x" * length))["groups"][0]["checks"][1]["status"] == expected
    )


def test_normalization_entities_unicode_and_duplicates():
    p = extract(
        SITE,
        '<title>  Café&nbsp; &amp;\n tea 😀 </title><title></title><meta name="description" content=" "><h1></h1><h1>A</h1>'.encode(),
        {},
    )
    assert p["titles"] == ["Café & tea 😀", ""]
    assert p["title_length"] == 12
    assert p["descriptions"] == [""]
    assert report_for(html(extra="<title>duplicate</title>"))["groups"][0]["score"] == 50
    assert report_for(b"<title></title>")["groups"][0]["score"] == 0


def test_base_links_alt_h1_and_scoped_robots_headers():
    p = extract(
        SITE,
        b'<base href="/docs/"><a href="guide?q=A#part">X</a><img src="x"><img alt=""><img alt="Logo"><h1></h1><meta name="robots" content="none"><meta name="googlebot" content="noindex">',
        {"x-robots-tag": "bingbot: noindex"},
    )
    assert p["links"] == ["https://example.com/docs/guide?q=A"]
    assert [i["alt"] for i in p["images"]] == [None, "", "Logo"]
    assert p["noindex"] is True
    assert p["h1"] == [""]
    assert extract(SITE, b"", {"x-robots-tag": "bingbot: noindex"})["noindex"] is False
    assert extract(SITE, b"", {"x-robots-tag": "noindex"})["noindex"] is True


@pytest.mark.parametrize("tags", [b"", b"<h1></h1>", b"<h1>A</h1><h1>B</h1>"])
def test_heading_convention(tags):
    assert report_for(tags)["groups"][5]["score"] == 0


def test_alt_empty_is_present_no_images_na():
    assert report_for(b'<img alt=""><img><img alt="Logo">')["groups"][6]["score"] == 66.67
    group = report_for(b"<h1>Product</h1>")["groups"][6]
    assert group["score"] is None and group["na_checks"] == 1


def test_score_independent_arithmetic_unknown_na_and_true_zero():
    g1 = {"checks": [{"status": s} for s in ["pass", "pass", "pass", "fail"]]}
    g2 = {"checks": [{"status": "fail"}]}
    g3 = {"checks": [{"status": "unknown"}]}
    g4 = {"checks": [{"status": "na"}]}
    s = summarize([g1, g2, g3, g4])
    assert s["score"] == (75 + 0) / 2
    assert s["provisional"] and s["measured_checks"] == 5 and s["applicable_checks"] == 6
    assert summarize([g3, g4])["score"] is None
    assert group_score(g2["checks"])["score"] == 0


def test_sitemap_namespaces_gzip_and_unsafe_xml():
    body = b'<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9"><url><loc>https://example.com/</loc></url></urlset>'
    assert parse_sitemap(gzip.compress(body)) == ("urlset", [SITE])
    assert (
        parse_sitemap(
            b"<sitemapindex><sitemap><loc>https://example.com/a.xml</loc></sitemap></sitemapindex>"
        )[0]
        == "sitemapindex"
    )
    with pytest.raises(ValueError):
        xml_body(gzip.compress(b"x" * 10000), max_bytes=100)
    with pytest.raises(DefusedXmlException):
        parse_sitemap(b'<!DOCTYPE x [<!ENTITY a SYSTEM "file:///etc/passwd">]><urlset>&a;</urlset>')
    with pytest.raises(ParseError):
        parse_sitemap(b"<urlset>")


def test_sampled_coverage_deduplicates_canonical_and_reports_zero():
    pages = {
        SITE: {"intended": True, "noindex": False, "canonicals": [{"resolved": SITE}]},
        SITE + "alias": {"intended": True, "noindex": False, "canonicals": [{"resolved": SITE}]},
    }
    assert sampled_coverage(pages, {"listed_urls": [SITE], "truncated": True}) == {
        "numerator": 1,
        "denominator": 1,
        "percent": 100.0,
        "partial": True,
        "eligible_urls": [SITE],
        "missing_urls": [],
        "uncertain_canonical_pages_excluded": 0,
        "scope": "Audited intended-indexable pages with established canonical relationships only",
    }
    assert sampled_coverage({}, {"listed_urls": [], "truncated": False})["percent"] is None


async def test_controlled_crawl_links_robots_redirects_timeouts_and_sitemap():
    calls = []

    def handler(request):
        path = request.url.path
        calls.append(path)
        if path == "/robots.txt":
            return httpx.Response(
                200,
                text="User-agent: *\nDisallow: /private\nSitemap: https://example.com/index.xml",
            )
        if path == "/":
            return httpx.Response(
                200,
                content=html(
                    extra='<link rel="canonical" href="/"><a href="/gone">A</a><a href="/gone">Again</a><a href="/product">P</a><a href="/private">Private</a><a href="/blocked">B</a><a href="/rate">R</a><a href="/error">E</a><a href="/redirect">Redirect</a><a href="/slow">Slow</a>'
                ),
                headers={"content-type": "text/html"},
            )
        if path == "/product":
            return httpx.Response(
                200,
                content=html(
                    extra='<a href="/gone">Another referring page</a><link rel="canonical" href="/gone">'
                ),
                headers={"content-type": "text/html"},
            )
        if path == "/redirect":
            return httpx.Response(302, headers={"location": "/product"})
        if path == "/slow":
            raise httpx.ReadTimeout("test timeout")
        if path == "/private":
            pytest.fail("Prohibited content must not be fetched")
        if path == "/index.xml":
            return httpx.Response(
                200,
                content=b"<sitemapindex><sitemap><loc>https://example.com/urls.xml</loc></sitemap><sitemap><loc>https://example.com/index.xml</loc></sitemap></sitemapindex>",
            )
        if path == "/urls.xml":
            return httpx.Response(
                200,
                content=b"<urlset><url><loc>https://example.com/</loc></url><url><loc>https://example.com/</loc></url></urlset>",
            )
        return httpx.Response(
            {"/gone": 404, "/blocked": 403, "/rate": 429, "/error": 500}.get(path, 404)
        )

    def streamed(request):
        response = handler(request)
        return httpx.Response(
            response.status_code,
            headers=response.headers,
            stream=httpx.ByteStream(response.content),
        )

    report = await crawl(SITE, Settings(), transport=httpx.MockTransport(streamed))
    links = report["groups"][1]["evidence"]
    gone = next(x for x in links if x["url"].endswith("/gone"))
    assert gone["occurrences"] == 3 and len(gone["referrers"]) == 2
    assert calls.count("/gone") == 1
    assert report["sitemap_coverage"]["percent"] == 100
    assert len(report["pages"]) == 2
    assert report["groups"][4]["unknown_checks"] == 4
    assert any(
        c["status"] == "fail" and c["detail"].get("target", "").endswith("/gone")
        for c in report["groups"][3]["checks"]
        if c["detail"]
    )
    assert next(x for x in links if x["url"].endswith("/slow"))["error"] == "ReadTimeout"


def test_conflicting_and_cyclic_canonicals():
    pages = {}
    for url, target in [(SITE, SITE + "b"), (SITE + "b", SITE)]:
        p = extract(url, html(extra=f'<link rel="canonical" href="{target}">'), {})
        p.update(intended=True, crawl_allowed=True, googlebot_crawl_allowed=True)
        pages[url] = p
    report = build_report(pages, {}, {}, {}, {"files": []}, [])
    assert (
        sum(c["status"] == "fail" and "cycle" in c["id"] for c in report["groups"][3]["checks"])
        == 2
    )
    conflict = report_for(
        html(extra='<link rel="canonical" href="/"><link rel="canonical" href="/b">')
    )
    assert any(
        c["status"] == "fail" and "consistent" in c["id"] for c in conflict["groups"][3]["checks"]
    )
