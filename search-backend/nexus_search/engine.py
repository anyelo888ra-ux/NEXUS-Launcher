"""Motor de consultas, ranking FTS5, paginación y semillas iniciales para NEXUS Search."""

from __future__ import annotations

import re
from typing import Any

from .database import SearchDatabase
from .hybrid_providers import fetch_duckduckgo_instant, fetch_wikipedia_results

SEED_DOCUMENTS = [
    {
        "url": "https://github.com/anyelo888ra-ux/NEXUS-Launcher",
        "domain": "github.com",
        "title": "NEXUS Launcher — Repositorio oficial",
        "snippet": "Launcher Android modular en Kotlin y Jetpack Compose, base visual de NEXUS OS con ecosistema de escritorio, virtualización y navegador.",
        "body": "NEXUS Launcher Android Kotlin Jetpack Compose dock carpetas widgets Room DataStore GitHub Releases NEXUS Desktop NEXUS Browser NEXUS Search",
        "content_type": "web",
    },
    {
        "url": "https://www.android-x86.org/releases/releasenote-9-0-r2.html",
        "domain": "www.android-x86.org",
        "title": "Android-x86 9.0-r2 (Pie) — Notas de lanzamiento oficiales",
        "snippet": "Imágenes ISO oficiales x86 y x86_64 de Android 9 Pie con kernel LTS 4.19.110 y checksums SHA-1 verificables.",
        "body": "Android 9 Pie x86 x86_64 ISO SHA-1 QEMU virtualización BIOS UEFI SourceForge",
        "content_type": "web",
    },
    {
        "url": "https://blissos.org/",
        "domain": "blissos.org",
        "title": "Bliss OS — Sistema Android para PC x86_64",
        "snippet": "Compilaciones Android 10 (Bliss OS 12) y Android 11 (Bliss OS 14) orientadas a ordenadores de escritorio y tablets x86_64.",
        "body": "Bliss OS Android 10 Android 11 x86_64 OpenGApps FOSS SourceForge desktop mode",
        "content_type": "web",
    },
    {
        "url": "https://www.qemu.org/documentation/",
        "domain": "www.qemu.org",
        "title": "Documentación oficial de QEMU",
        "snippet": "Emulador y virtualizador de código abierto compatible con WHPX en Windows, KVM en Linux y discos virtuales qcow2.",
        "body": "QEMU KVM WHPX qcow2 qemu-img qemu-system-x86_64 virtual machine Android",
        "content_type": "web",
    },
    {
        "url": "https://www.electronjs.org/docs/latest/",
        "domain": "www.electronjs.org",
        "title": "Electron — Motor Chromium mantenido para aplicaciones de escritorio",
        "snippet": "Base mantenida utilizada por NEXUS Desktop y NEXUS Browser en Windows 10 y Windows 11.",
        "body": "Electron Chromium Node.js Windows 10 Windows 11 browser desktop security preload",
        "content_type": "web",
    },
    {
        "url": "https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases",
        "domain": "github.com",
        "title": "NEXUS Releases — Canales Stable, Beta y Development",
        "snippet": "Publicaciones oficiales de NEXUS Launcher, notas de cambios, archivos APK verificables y actualizaciones continuas.",
        "body": "NEXUS updates releases stable beta development changelog SHA-256 Android APK",
        "content_type": "news",
        "published_at": "2026-12-20",
    },
    {
        "url": "https://www.android-x86.org/documentation.html",
        "domain": "www.android-x86.org",
        "title": "Guía oficial de instalación Android-x86",
        "snippet": "Pasos oficiales para crear discos virtuales, configurar arranque UEFI/BIOS y aceleración gráfica en máquinas virtuales.",
        "body": "Android-x86 instalación disco virtual ext4 UEFI BIOS virgl graphics",
        "content_type": "news",
        "published_at": "2026-12-20",
    },
]


def build_fts_query(raw_query: str) -> str:
    tokens = re.findall(r"[\wáéíóúüñÁÉÍÓÚÜÑ]+", raw_query.strip())
    if not tokens:
        return ""
    return " AND ".join(f'"{t}"*' for t in tokens[:10])


class NexusSearchEngine:
    """Coordina el índice propio SQLite FTS5 con proveedores externos transparentes."""

    def __init__(self, db: SearchDatabase, seed_defaults: bool = True) -> None:
        self.db = db
        if seed_defaults and self.db.stats()["documents"] == 0:
            for doc in SEED_DOCUMENTS:
                self.db.upsert_document(**doc, source="local_index")

    def search(
        self,
        query: str,
        *,
        search_type: str = "web",
        page: int = 1,
        limit: int = 10,
        domain: str | None = None,
        hybrid: bool = True,
        save_history: bool = False,
        external_fetcher=None,
    ) -> dict[str, Any]:
        safe_type = search_type if search_type in ("web", "images", "news") else "web"
        safe_page = max(1, page)
        safe_limit = min(50, max(1, limit))
        fts_query = build_fts_query(query)

        if not fts_query:
            return {
                "query": query,
                "type": safe_type,
                "page": safe_page,
                "limit": safe_limit,
                "totalLocal": 0,
                "totalReturned": 0,
                "sourcesUsed": [],
                "coverageNotice": "Índice local SQLite FTS5 en crecimiento con respaldo híbrido opcional (no indexa toda Internet).",
                "results": [],
            }

        if save_history:
            self.db.record_history(query, safe_type)

        local_rows, total_local = self.db.search_fts(
            fts_query,
            content_type=safe_type,
            domain=domain,
            page=safe_page,
            limit=safe_limit,
        )
        results: list[dict[str, Any]] = [
            {
                "title": r["title"],
                "url": r["url"],
                "domain": r["domain"],
                "snippet": r["snippet"],
                "imageUrl": r.get("image_url"),
                "publishedAt": r.get("published_at"),
                "contentType": r["content_type"],
                "source": r["source"],
            }
            for r in local_rows
        ]
        sources_used = ["local_index"] if results else []

        if hybrid and not domain and safe_page == 1 and len(results) < safe_limit:
            needed = safe_limit - len(results)
            if external_fetcher is not None:
                ext_results = external_fetcher(query, safe_type, needed)
            else:
                ext_results = fetch_wikipedia_results(query, safe_type, needed)
                if safe_type == "web" and len(ext_results) < needed:
                    ext_results.extend(fetch_duckduckgo_instant(query, needed - len(ext_results)))
            existing_urls = {r["url"] for r in results}
            for item in ext_results:
                if item["url"] not in existing_urls:
                    results.append(item)
                    existing_urls.add(item["url"])
                    if item["source"] not in sources_used:
                        sources_used.append(item["source"])

        return {
            "query": query,
            "type": safe_type,
            "page": safe_page,
            "limit": safe_limit,
            "totalLocal": total_local,
            "totalReturned": len(results),
            "hasMore": (safe_page * safe_limit) < total_local,
            "sourcesUsed": sources_used,
            "coverageNotice": (
                "NEXUS Search combina su índice propio SQLite FTS5 con fuentes públicas permitidas "
                "(Wikipedia / DuckDuckGo Instant Answer). No afirma indexar toda Internet."
            ),
            "results": results,
        }

    def suggest(self, prefix: str, limit: int = 8) -> dict[str, Any]:
        return {
            "query": prefix,
            "suggestions": self.db.suggest(prefix, limit=min(20, max(1, limit))),
        }
