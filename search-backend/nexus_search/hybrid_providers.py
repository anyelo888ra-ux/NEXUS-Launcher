"""Adaptadores híbridos transparentes para fuentes externas permitidas.

NEXUS Search nunca afirma indexar toda Internet. Cuando el índice local SQLite FTS5
aún tiene pocos resultados, consulta opcionalmente APIs públicas documentadas
(Wikipedia MediaWiki API y DuckDuckGo Instant Answer API) etiquetando el origen.
"""

from __future__ import annotations

import json
from typing import Any
from urllib.parse import quote, urlparse
from urllib.request import Request, urlopen

USER_AGENT = "NEXUSSearch/1.0 (+https://github.com/anyelo888ra-ux/NEXUS-Launcher)"


def _get_json(url: str, timeout: int = 5) -> dict[str, Any]:
    req = Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
    with urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read(512 * 1024).decode("utf-8", errors="replace"))


def fetch_wikipedia_results(query: str, search_type: str = "web", limit: int = 5) -> list[dict[str, Any]]:
    encoded = quote(query.strip())
    if not encoded:
        return []
    try:
        if search_type == "images":
            url = (
                "https://es.wikipedia.org/w/api.php?action=query&format=json"
                f"&generator=search&gsrsearch={encoded}&gsrlimit={limit}"
                "&prop=pageimages|info&inprop=url&pithumbsize=480"
            )
            data = _get_json(url)
            pages = list((data.get("query") or {}).get("pages", {}).values())
            results = []
            for p in pages:
                thumb = (p.get("thumbnail") or {}).get("source")
                fullurl = p.get("fullurl") or f"https://es.wikipedia.org/?curid={p.get('pageid')}"
                if thumb:
                    results.append({
                        "title": p.get("title", ""),
                        "url": fullurl,
                        "domain": "es.wikipedia.org",
                        "snippet": "Imagen pública de Wikimedia / Wikipedia.",
                        "imageUrl": thumb,
                        "contentType": "images",
                        "source": "external_wikipedia",
                    })
            return results

        url = (
            "https://es.wikipedia.org/w/api.php?action=query&format=json&list=search"
            f"&srsearch={encoded}&srlimit={limit}&utf8=1"
        )
        data = _get_json(url)
        items = (data.get("query") or {}).get("search", [])
        results = []
        for it in items:
            title = it.get("title", "")
            raw_snippet = it.get("snippet", "").replace('<span class="searchmatch">', "").replace("</span>", "")
            fullurl = f"https://es.wikipedia.org/wiki/{quote(title.replace(' ', '_'))}"
            results.append({
                "title": title,
                "url": fullurl,
                "domain": "es.wikipedia.org",
                "snippet": raw_snippet,
                "publishedAt": (it.get("timestamp") or "")[:10] or None,
                "contentType": search_type,
                "source": "external_wikipedia",
            })
        return results
    except Exception:
        return []


def fetch_duckduckgo_instant(query: str, limit: int = 3) -> list[dict[str, Any]]:
    encoded = quote(query.strip())
    if not encoded:
        return []
    try:
        url = f"https://api.duckduckgo.com/?q={encoded}&format=json&no_redirect=1&no_html=1"
        data = _get_json(url)
        results: list[dict[str, Any]] = []
        abstract = (data.get("AbstractText") or "").strip()
        abstract_url = (data.get("AbstractURL") or "").strip()
        if abstract and abstract_url:
            results.append({
                "title": data.get("Heading") or query,
                "url": abstract_url,
                "domain": urlparse(abstract_url).hostname or "duckduckgo.com",
                "snippet": abstract,
                "contentType": "web",
                "source": "external_ddg_instant",
            })
        for topic in data.get("RelatedTopics") or []:
            if len(results) >= limit:
                break
            if isinstance(topic, dict) and topic.get("FirstURL") and topic.get("Text"):
                u = topic["FirstURL"]
                results.append({
                    "title": topic["Text"].split(" - ", 1)[0][:110],
                    "url": u,
                    "domain": urlparse(u).hostname or "duckduckgo.com",
                    "snippet": topic["Text"][:240],
                    "contentType": "web",
                    "source": "external_ddg_instant",
                })
        return results
    except Exception:
        return []
