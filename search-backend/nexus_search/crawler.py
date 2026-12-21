"""Rastreador e indexador HTML modular para NEXUS Search."""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from html.parser import HTMLParser
from urllib.parse import urljoin, urlparse
from urllib.request import Request, urlopen

from .database import SearchDatabase
from .robots import USER_AGENT, RobotsComplianceCache, is_safe_public_url

MAX_HTML_BYTES = 1_500_000  # 1.5 MB


@dataclass
class ExtractedPage:
    title: str = ""
    description: str = ""
    body_text: str = ""
    image_urls: list[str] = field(default_factory=list)
    links: list[str] = field(default_factory=list)


class _SimpleHtmlExtractor(HTMLParser):
    def __init__(self, base_url: str) -> None:
        super().__init__(convert_charrefs=True)
        self.base_url = base_url
        self._in_title = False
        self._skip_depth = 0
        self.title_parts: list[str] = []
        self.text_parts: list[str] = []
        self.description = ""
        self.images: list[str] = []
        self.links: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attr_map = {k.lower(): (v or "") for k, v in attrs}
        t = tag.lower()
        if t in ("script", "style", "noscript", "svg"):
            self._skip_depth += 1
        elif t == "title":
            self._in_title = True
        elif t == "meta":
            name = attr_map.get("name", "").lower() or attr_map.get("property", "").lower()
            if name in ("description", "og:description") and not self.description:
                self.description = attr_map.get("content", "").strip()
        elif t == "img":
            src = attr_map.get("src", "").strip()
            if src:
                full = urljoin(self.base_url, src)
                if full.startswith(("http://", "https://")) and full not in self.images:
                    self.images.append(full)
        elif t == "a":
            href = attr_map.get("href", "").strip()
            if href:
                full = urljoin(self.base_url, href).split("#", 1)[0]
                if full.startswith(("http://", "https://")) and full not in self.links:
                    self.links.append(full)

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t in ("script", "style", "noscript", "svg") and self._skip_depth > 0:
            self._skip_depth -= 1
        elif t == "title":
            self._in_title = False

    def handle_data(self, data: str) -> None:
        if self._skip_depth > 0:
            return
        cleaned = re.sub(r"\s+", " ", data).strip()
        if not cleaned:
            return
        if self._in_title:
            self.title_parts.append(cleaned)
        else:
            self.text_parts.append(cleaned)


def extract_html_content(base_url: str, html: str) -> ExtractedPage:
    parser = _SimpleHtmlExtractor(base_url)
    parser.feed(html)
    title = " ".join(parser.title_parts).strip() or urlparse(base_url).netloc
    body = " ".join(parser.text_parts).strip()[:12000]
    snippet = parser.description or (body[:240] + ("…" if len(body) > 240 else ""))
    return ExtractedPage(
        title=title[:180],
        description=snippet[:300],
        body_text=body,
        image_urls=parser.images[:12],
        links=parser.links[:25],
    )


class NexusCrawler:
    """Procesa la cola de URLs respetando robots.txt y límites por host."""

    def __init__(self, db: SearchDatabase, robots: RobotsComplianceCache | None = None) -> None:
        self.db = db
        self.robots = robots or RobotsComplianceCache()

    def enqueue(self, url: str, priority: int = 10) -> tuple[bool, str]:
        safe, host_or_err = is_safe_public_url(url)
        if not safe:
            return False, host_or_err
        inserted = self.db.enqueue_url(url.strip(), host_or_err, priority)
        return inserted, "Encolada" if inserted else "La URL ya estaba en la cola"

    def crawl_next(self, fetcher=None) -> dict:
        item = self.db.pop_next_pending_url()
        if not item:
            return {"status": "idle", "message": "La cola de rastreo está vacía."}

        url = item["url"]
        allowed, reason = self.robots.can_fetch(url)
        if not allowed:
            self.db.mark_queue_item(item["id"], "blocked_robots", reason)
            self.db.log_crawl(url, "blocked_robots", None, reason)
            return {"status": "blocked_robots", "url": url, "message": reason}

        try:
            if fetcher is not None:
                http_code, content_type, raw_html = fetcher(url)
            else:
                req = Request(url, headers={"User-Agent": USER_AGENT})
                with urlopen(req, timeout=8) as resp:
                    http_code = int(getattr(resp, "status", 200))
                    content_type = resp.headers.get("Content-Type", "")
                    raw_html = resp.read(MAX_HTML_BYTES).decode("utf-8", errors="replace")

            if "text/html" not in content_type.lower():
                self.db.mark_queue_item(item["id"], "skipped", f"Content-Type no HTML: {content_type}")
                self.db.log_crawl(url, "skipped", http_code, content_type)
                return {"status": "skipped", "url": url, "httpCode": http_code}

            extracted = extract_html_content(url, raw_html)
            domain = urlparse(url).hostname or item["domain"]
            self.db.upsert_document(
                url=url,
                domain=domain,
                title=extracted.title,
                snippet=extracted.description,
                body=extracted.body_text,
                content_type="web",
                image_url=extracted.image_urls[0] if extracted.image_urls else None,
                source="local_index",
            )
            for img in extracted.image_urls[:3]:
                self.db.upsert_document(
                    url=img,
                    domain=urlparse(img).hostname or domain,
                    title=extracted.title,
                    snippet=f"Imagen indexada desde {domain}",
                    body=f"{extracted.title} {extracted.description}",
                    content_type="images",
                    image_url=img,
                    source="local_index",
                )
            self.db.mark_queue_item(item["id"], "done", None)
            self.db.log_crawl(url, "done", http_code, f"Indexado ({len(extracted.body_text)} caracteres)")
            return {
                "status": "done",
                "url": url,
                "title": extracted.title,
                "imagesIndexed": min(3, len(extracted.image_urls)),
                "linksDiscovered": len(extracted.links),
            }
        except Exception as exc:
            msg = str(exc)[:300]
            self.db.mark_queue_item(item["id"], "failed", msg)
            self.db.log_crawl(url, "failed", None, msg)
            return {"status": "failed", "url": url, "message": msg}
