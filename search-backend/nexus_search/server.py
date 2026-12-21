"""Servidor HTTP REST + interfaz web oficial para NEXUS Search."""

from __future__ import annotations

import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

from .crawler import NexusCrawler
from .database import SearchDatabase
from .engine import NexusSearchEngine

WEB_UI_PATH = Path(__file__).resolve().parent.parent / "web" / "index.html"


def create_handler(engine: NexusSearchEngine, crawler: NexusCrawler):
    class NexusSearchHandler(BaseHTTPRequestHandler):
        def _send_json(self, code: int, payload: dict) -> None:
            raw = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Access-Control-Allow-Origin", "*")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(raw)

        def _send_html(self, html: str) -> None:
            raw = html.encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(raw)

        def log_message(self, format: str, *args) -> None:
            # Mantiene los logs limpios durante pruebas y ejecución local
            if os.environ.get("NEXUS_SEARCH_DEBUG") == "1":
                super().log_message(format, *args)

        def do_OPTIONS(self) -> None:
            self._send_json(200, {"ok": True})

        def do_GET(self) -> None:
            parsed = urlparse(self.path)
            qs = parse_qs(parsed.query)

            if parsed.path in ("/", "/index.html"):
                if WEB_UI_PATH.exists():
                    self._send_html(WEB_UI_PATH.read_text(encoding="utf-8"))
                else:
                    self._send_html("<h1>NEXUS Search API</h1><p>Usa /api/search?q=nexus</p>")
                return

            if parsed.path == "/api/health":
                self._send_json(200, {"status": "ok", "service": "NEXUS Search", "stats": engine.db.stats()})
                return

            if parsed.path == "/api/stats":
                self._send_json(200, engine.db.stats())
                return

            if parsed.path == "/api/suggest":
                q = (qs.get("q") or [""])[0]
                self._send_json(200, engine.suggest(q))
                return

            if parsed.path == "/api/search":
                q = (qs.get("q") or [""])[0]
                s_type = (qs.get("type") or ["web"])[0]
                try:
                    page = int((qs.get("page") or ["1"])[0])
                    limit = int((qs.get("limit") or ["10"])[0])
                except ValueError:
                    self._send_json(400, {"error": "Parámetros page y limit deben ser numéricos."})
                    return
                domain = (qs.get("domain") or [None])[0]
                hybrid = (qs.get("hybrid") or ["true"])[0].lower() != "false"
                save_history = (qs.get("history") or ["false"])[0].lower() == "true"
                data = engine.search(
                    q,
                    search_type=s_type,
                    page=page,
                    limit=limit,
                    domain=domain,
                    hybrid=hybrid,
                    save_history=save_history,
                )
                self._send_json(200, data)
                return

            self._send_json(404, {"error": "Ruta no encontrada"})

        def do_POST(self) -> None:
            parsed = urlparse(self.path)
            length = min(int(self.headers.get("Content-Length", "0") or 0), 32_768)
            raw_body = self.rfile.read(length) if length > 0 else b"{}"
            try:
                body = json.loads(raw_body.decode("utf-8")) if raw_body else {}
            except json.JSONDecodeError:
                self._send_json(400, {"error": "JSON inválido"})
                return

            if parsed.path == "/api/index/enqueue":
                url = str(body.get("url") or "").strip()
                priority = int(body.get("priority") or 10)
                ok, message = crawler.enqueue(url, priority=priority)
                self._send_json(202 if ok else 400, {"enqueued": ok, "message": message})
                return

            if parsed.path == "/api/index/crawl-one":
                result = crawler.crawl_next()
                self._send_json(200, result)
                return

            self._send_json(404, {"error": "Ruta no encontrada"})

    return NexusSearchHandler


def main() -> None:
    host = os.environ.get("NEXUS_SEARCH_HOST", "127.0.0.1")
    port = int(os.environ.get("NEXUS_SEARCH_PORT", "8787"))
    db_path = os.environ.get("NEXUS_SEARCH_DB", "nexus_search.db")
    db = SearchDatabase(db_path)
    engine = NexusSearchEngine(db)
    crawler = NexusCrawler(db)
    server = ThreadingHTTPServer((host, port), create_handler(engine, crawler))
    print(f"NEXUS Search escuchando en http://{host}:{port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
        db.close()


if __name__ == "__main__":
    main()
