import json
import threading
import unittest
from http.server import ThreadingHTTPServer
from urllib.request import urlopen

from nexus_search.crawler import NexusCrawler, extract_html_content
from nexus_search.database import SearchDatabase
from nexus_search.engine import NexusSearchEngine
from nexus_search.robots import is_safe_public_url
from nexus_search.server import create_handler


class NexusSearchTests(unittest.TestCase):
    def setUp(self) -> None:
        self.db = SearchDatabase(":memory:")
        self.engine = NexusSearchEngine(self.db, seed_defaults=True)
        self.crawler = NexusCrawler(self.db)

    def tearDown(self) -> None:
        self.db.close()

    def test_fts_search_filters_and_pagination(self) -> None:
        res = self.engine.search("android", search_type="web", limit=2, page=1, hybrid=False)
        self.assertGreaterEqual(res["totalLocal"], 1)
        self.assertEqual(res["sourcesUsed"], ["local_index"])
        self.assertIn("No afirma indexar toda Internet", res["coverageNotice"])

        news = self.engine.search("releases", search_type="news", hybrid=False)
        self.assertGreaterEqual(news["totalReturned"], 1)
        self.assertEqual(news["results"][0]["contentType"], "news")

    def test_domain_filter_and_suggestions(self) -> None:
        filtered = self.engine.search("android", domain="blissos.org", hybrid=False)
        self.assertTrue(all(r["domain"] == "blissos.org" for r in filtered["results"]))
        self.assertGreaterEqual(len(filtered["results"]), 1)

        sugg = self.engine.suggest("NEXUS")
        self.assertTrue(any("NEXUS" in s for s in sugg["suggestions"]))

    def test_hybrid_provider_fallback_marks_origin(self) -> None:
        def fake_external(query, s_type, limit):
            return [{
                "title": "Resultado externo",
                "url": "https://es.wikipedia.org/wiki/Prueba",
                "domain": "es.wikipedia.org",
                "snippet": "Snippet transparente",
                "contentType": s_type,
                "source": "external_wikipedia",
            }]

        res = self.engine.search("terminoinexistente", hybrid=True, external_fetcher=fake_external)
        self.assertEqual(res["totalReturned"], 1)
        self.assertIn("external_wikipedia", res["sourcesUsed"])

    def test_url_safety_blocks_private_and_non_http(self) -> None:
        self.assertFalse(is_safe_public_url("http://127.0.0.1:8080/admin")[0])
        self.assertFalse(is_safe_public_url("http://localhost/test")[0])
        self.assertFalse(is_safe_public_url("http://192.168.1.1/status")[0])
        self.assertFalse(is_safe_public_url("file:///etc/passwd")[0])
        self.assertTrue(is_safe_public_url("https://www.android-x86.org/")[0])

    def test_crawler_extracts_and_indexes_html(self) -> None:
        html = """
        <html><head><title>Portal NEXUS</title>
        <meta name="description" content="Guía oficial del ecosistema" /></head>
        <body><h1>Bienvenido</h1><p>Virtualización con QEMU y Android-x86.</p>
        <img src="https://example.org/banner.png" /><a href="/docs">Docs</a></body></html>
        """
        parsed = extract_html_content("https://example.org/", html)
        self.assertEqual(parsed.title, "Portal NEXUS")
        self.assertEqual(parsed.description, "Guía oficial del ecosistema")
        self.assertEqual(parsed.image_urls, ["https://example.org/banner.png"])

        ok, _ = self.crawler.enqueue("https://example.org/page")
        self.assertTrue(ok)
        self.crawler.robots.can_fetch = lambda url, fetcher=None: (True, "example.org")
        result = self.crawler.crawl_next(fetcher=lambda url: (200, "text/html; charset=utf-8", html))
        self.assertEqual(result["status"], "done")
        search = self.engine.search("Portal NEXUS", hybrid=False)
        self.assertEqual(search["totalReturned"], 1)

    def test_http_api_endpoints(self) -> None:
        server = ThreadingHTTPServer(("127.0.0.1", 0), create_handler(self.engine, self.crawler))
        port = server.server_address[1]
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            with urlopen(f"http://127.0.0.1:{port}/api/health") as resp:
                health = json.loads(resp.read().decode("utf-8"))
                self.assertEqual(health["status"], "ok")
            with urlopen(f"http://127.0.0.1:{port}/api/search?q=qemu&hybrid=false") as resp:
                payload = json.loads(resp.read().decode("utf-8"))
                self.assertGreaterEqual(payload["totalReturned"], 1)
        finally:
            server.shutdown()
            server.server_close()


if __name__ == "__main__":
    unittest.main()
