"""Capa de almacenamiento SQLite + FTS5 para NEXUS Search."""

from __future__ import annotations

import sqlite3
import time
from pathlib import Path
from typing import Any


SCHEMA_SQL = """
CREATE TABLE IF NOT EXISTS documents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    url TEXT NOT NULL UNIQUE,
    domain TEXT NOT NULL,
    title TEXT NOT NULL,
    snippet TEXT NOT NULL,
    body TEXT NOT NULL,
    content_type TEXT NOT NULL DEFAULT 'web',
    image_url TEXT,
    published_at TEXT,
    source TEXT NOT NULL DEFAULT 'local_index',
    fetched_at INTEGER NOT NULL
);

CREATE VIRTUAL TABLE IF NOT EXISTS documents_fts USING fts5(
    title,
    snippet,
    body,
    domain,
    content='documents',
    content_rowid='id',
    tokenize='unicode61 remove_diacritics 2'
);

CREATE TRIGGER IF NOT EXISTS documents_ai AFTER INSERT ON documents BEGIN
    INSERT INTO documents_fts(rowid, title, snippet, body, domain)
    VALUES (new.id, new.title, new.snippet, new.body, new.domain);
END;

CREATE TRIGGER IF NOT EXISTS documents_ad AFTER DELETE ON documents BEGIN
    INSERT INTO documents_fts(documents_fts, rowid, title, snippet, body, domain)
    VALUES('delete', old.id, old.title, old.snippet, old.body, old.domain);
END;

CREATE TRIGGER IF NOT EXISTS documents_au AFTER UPDATE ON documents BEGIN
    INSERT INTO documents_fts(documents_fts, rowid, title, snippet, body, domain)
    VALUES('delete', old.id, old.title, old.snippet, old.body, old.domain);
    INSERT INTO documents_fts(rowid, title, snippet, body, domain)
    VALUES (new.id, new.title, new.snippet, new.body, new.domain);
END;

CREATE TABLE IF NOT EXISTS url_queue (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    url TEXT NOT NULL UNIQUE,
    domain TEXT NOT NULL,
    priority INTEGER NOT NULL DEFAULT 10,
    status TEXT NOT NULL DEFAULT 'pending',
    last_error TEXT,
    enqueued_at INTEGER NOT NULL,
    processed_at INTEGER
);

CREATE TABLE IF NOT EXISTS crawl_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    url TEXT NOT NULL,
    status TEXT NOT NULL,
    http_code INTEGER,
    message TEXT,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS search_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    query TEXT NOT NULL,
    search_type TEXT NOT NULL DEFAULT 'web',
    searched_at INTEGER NOT NULL
);
"""


class SearchDatabase:
    """Administra el índice SQLite FTS5, cola de URLs, registros y sugerencias."""

    def __init__(self, db_path: str | Path = "nexus_search.db") -> None:
        self.db_path = str(db_path)
        self._conn = sqlite3.connect(self.db_path, check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._conn.execute("PRAGMA journal_mode=WAL;")
        self._conn.execute("PRAGMA foreign_keys=ON;")
        self._conn.executescript(SCHEMA_SQL)
        self._conn.commit()

    def close(self) -> None:
        self._conn.close()

    def upsert_document(
        self,
        *,
        url: str,
        domain: str,
        title: str,
        snippet: str,
        body: str,
        content_type: str = "web",
        image_url: str | None = None,
        published_at: str | None = None,
        source: str = "local_index",
    ) -> int:
        now = int(time.time())
        cur = self._conn.execute(
            """
            INSERT INTO documents (url, domain, title, snippet, body, content_type, image_url, published_at, source, fetched_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(url) DO UPDATE SET
                domain=excluded.domain,
                title=excluded.title,
                snippet=excluded.snippet,
                body=excluded.body,
                content_type=excluded.content_type,
                image_url=excluded.image_url,
                published_at=excluded.published_at,
                source=excluded.source,
                fetched_at=excluded.fetched_at
            """,
            (url, domain.lower(), title.strip(), snippet.strip(), body.strip(), content_type, image_url, published_at, source, now),
        )
        self._conn.commit()
        return int(cur.lastrowid or 0)

    def search_fts(
        self,
        fts_query: str,
        *,
        content_type: str = "web",
        domain: str | None = None,
        page: int = 1,
        limit: int = 10,
    ) -> tuple[list[dict[str, Any]], int]:
        offset = (max(1, page) - 1) * limit
        filters = ["documents_fts MATCH ?", "d.content_type = ?"]
        params: list[Any] = [fts_query, content_type]
        if domain:
            filters.append("d.domain = ?")
            params.append(domain.lower().strip())
        where_clause = " AND ".join(filters)

        count_row = self._conn.execute(
            f"""
            SELECT COUNT(*) AS total
            FROM documents_fts
            JOIN documents d ON d.id = documents_fts.rowid
            WHERE {where_clause}
            """,
            params,
        ).fetchone()
        total = int(count_row["total"]) if count_row else 0

        rows = self._conn.execute(
            f"""
            SELECT d.id, d.url, d.domain, d.title, d.snippet, d.content_type,
                   d.image_url, d.published_at, d.source, d.fetched_at,
                   bm25(documents_fts, 4.0, 2.0, 1.0, 1.5) AS rank
            FROM documents_fts
            JOIN documents d ON d.id = documents_fts.rowid
            WHERE {where_clause}
            ORDER BY rank ASC, d.fetched_at DESC
            LIMIT ? OFFSET ?
            """,
            [*params, limit, offset],
        ).fetchall()
        return [dict(r) for r in rows], total

    def suggest(self, prefix: str, limit: int = 8) -> list[str]:
        clean = prefix.strip()
        if not clean:
            return []
        like_pat = f"{clean}%"
        seen: dict[str, None] = {}

        hist_rows = self._conn.execute(
            """
            SELECT query FROM search_history
            WHERE query LIKE ?
            ORDER BY searched_at DESC
            LIMIT ?
            """,
            (like_pat, limit),
        ).fetchall()
        for r in hist_rows:
            seen[r["query"]] = None

        doc_rows = self._conn.execute(
            """
            SELECT title FROM documents
            WHERE title LIKE ?
            ORDER BY fetched_at DESC
            LIMIT ?
            """,
            (f"%{clean}%", limit),
        ).fetchall()
        for r in doc_rows:
            if len(seen) >= limit:
                break
            seen[r["title"]] = None

        return list(seen.keys())[:limit]

    def record_history(self, query: str, search_type: str) -> None:
        clean = query.strip()
        if not clean:
            return
        self._conn.execute(
            "INSERT INTO search_history (query, search_type, searched_at) VALUES (?, ?, ?)",
            (clean[:200], search_type, int(time.time())),
        )
        self._conn.commit()

    def enqueue_url(self, url: str, domain: str, priority: int = 10) -> bool:
        now = int(time.time())
        cur = self._conn.execute(
            """
            INSERT OR IGNORE INTO url_queue (url, domain, priority, status, enqueued_at)
            VALUES (?, ?, ?, 'pending', ?)
            """,
            (url, domain.lower(), priority, now),
        )
        self._conn.commit()
        return cur.rowcount > 0

    def pop_next_pending_url(self) -> dict[str, Any] | None:
        row = self._conn.execute(
            """
            SELECT * FROM url_queue
            WHERE status = 'pending'
            ORDER BY priority ASC, enqueued_at ASC
            LIMIT 1
            """
        ).fetchone()
        if not row:
            return None
        self._conn.execute(
            "UPDATE url_queue SET status = 'processing' WHERE id = ?",
            (row["id"],),
        )
        self._conn.commit()
        return dict(row)

    def mark_queue_item(self, item_id: int, status: str, error: str | None = None) -> None:
        self._conn.execute(
            "UPDATE url_queue SET status = ?, last_error = ?, processed_at = ? WHERE id = ?",
            (status, error, int(time.time()), item_id),
        )
        self._conn.commit()

    def log_crawl(self, url: str, status: str, http_code: int | None, message: str) -> None:
        self._conn.execute(
            "INSERT INTO crawl_log (url, status, http_code, message, created_at) VALUES (?, ?, ?, ?, ?)",
            (url, status, http_code, message[:500], int(time.time())),
        )
        self._conn.commit()

    def stats(self) -> dict[str, Any]:
        docs = self._conn.execute("SELECT COUNT(*) AS c FROM documents").fetchone()["c"]
        pending = self._conn.execute("SELECT COUNT(*) AS c FROM url_queue WHERE status = 'pending'").fetchone()["c"]
        crawled = self._conn.execute("SELECT COUNT(*) AS c FROM url_queue WHERE status = 'done'").fetchone()["c"]
        failed = self._conn.execute("SELECT COUNT(*) AS c FROM url_queue WHERE status = 'failed'").fetchone()["c"]
        blocked = self._conn.execute("SELECT COUNT(*) AS c FROM url_queue WHERE status = 'blocked_robots'").fetchone()["c"]
        by_type = {
            r["content_type"]: r["c"]
            for r in self._conn.execute("SELECT content_type, COUNT(*) AS c FROM documents GROUP BY content_type").fetchall()
        }
        return {
            "documents": int(docs),
            "byType": by_type,
            "queuePending": int(pending),
            "queueDone": int(crawled),
            "queueFailed": int(failed),
            "queueBlockedRobots": int(blocked),
        }
