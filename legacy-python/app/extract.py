import re
from urllib.parse import urljoin

from bs4 import BeautifulSoup, Tag

from app.network import FetchError, normalize_url


def text(value: str) -> str:
    """HTML parser decodes entities first. Collapse Unicode whitespace; count code points."""
    return " ".join(value.split())


def resolve(base: str, value: str) -> str | None:
    try:
        return normalize_url(urljoin(base, value))
    except FetchError:
        return None


def directives(value: str) -> list[str]:
    return [x for x in re.split(r"[\s,;]+", value.lower()) if x]


def header_directives(value: str, agents=("signalaudit", "googlebot")) -> dict:
    result: dict[str, list[str]] = {"generic": [], **{a: [] for a in agents}}
    scope = "generic"
    for part in value.lower().split(","):
        part = part.strip()
        if ":" in part:
            candidate, part = part.split(":", 1)
            scope = candidate.strip()
        if scope in result:
            result[scope].extend(directives(part))
    return result


def extract(url: str, body: bytes, headers: dict) -> dict:
    soup = BeautifulSoup(body, "html.parser")
    base_tag = soup.find("base", href=True)
    base = resolve(url, str(base_tag["href"])) if isinstance(base_tag, Tag) else url
    base = base or url
    titles = [text(tag.get_text()) for tag in soup.find_all("title")]
    descriptions = [
        text(str(tag.get("content", "")))
        for tag in soup.find_all("meta")
        if str(tag.get("name", "")).lower() == "description"
    ]
    meta: dict[str, list[str]] = {agent: [] for agent in ("robots", "signalaudit", "googlebot")}
    for tag in soup.find_all("meta"):
        agent = str(tag.get("name", "")).lower()
        if agent in meta:
            meta[agent].extend(directives(str(tag.get("content", ""))))
    hdr = header_directives(headers.get("x-robots-tag", ""))
    observed = meta["robots"] + meta["signalaudit"] + hdr["generic"] + hdr["signalaudit"]
    google = meta["robots"] + meta["googlebot"] + hdr["generic"] + hdr["googlebot"]
    canonical_raw = [
        str(t.get("href", ""))
        for t in soup.find_all("link")
        if "canonical" in [str(x).lower() for x in t.get("rel", [])]
    ]
    # RFC 8288 simple URI-reference Link declarations; complex unsupported syntax disclosed.
    link_header = headers.get("link", "")
    canonical_raw += re.findall(r'<([^>]*)>\s*;\s*rel=["\']?canonical["\']?', link_header, re.I)
    links = []
    for tag in soup.find_all("a", href=True):
        href = str(tag["href"]).strip()
        if not href or href.startswith("#"):
            continue
        target = resolve(base, href)
        if target:
            links.append(target)
    images = [
        {
            "index": i,
            "src": resolve(base, str(t.get("src", ""))),
            "alt": text(str(t["alt"])) if t.has_attr("alt") else None,
        }
        for i, t in enumerate(soup.find_all("img"))
    ]
    return {
        "url": url,
        "base_url": base,
        "titles": titles,
        "descriptions": descriptions,
        "title": titles[0] if titles else None,
        "description": descriptions[0] if descriptions else None,
        "title_length": len(titles[0]) if titles else None,
        "description_length": len(descriptions[0]) if descriptions else None,
        "title_present": bool(titles and titles[0]),
        "description_present": bool(descriptions and descriptions[0]),
        "meta_directives": meta,
        "header_directives": hdr,
        "noindex": bool({"noindex", "none"} & set(observed)),
        "googlebot_noindex": bool({"noindex", "none"} & set(google)),
        "canonicals": [
            {"declared": x, "resolved": resolve(base, x) if x else None} for x in canonical_raw
        ],
        "link_header_supported": not link_header or ";" in link_header,
        "h1": [text(t.get_text()) for t in soup.find_all("h1")],
        "images": images,
        "links": links,
    }
