# NEXUS Search Backend

Motor de búsqueda modular y transparente construido con **Python 3.11** y **SQLite FTS5** (sin dependencias externas obligatorias).

## Arquitectura
- `nexus_search/database.py`: índice SQLite FTS5 (`bm25`), cola de URLs, registros de rastreo e historial opcional.
- `nexus_search/robots.py`: verificación de `robots.txt`, control de frecuencia por host y bloqueo de direcciones locales/privadas.
- `nexus_search/crawler.py`: rastreador HTML con límite de tamaño y extracción de título, descripción, texto, imágenes y enlaces.
- `nexus_search/hybrid_providers.py`: adaptadores híbridos transparentes (Wikipedia API y DuckDuckGo Instant Answer API).
- `nexus_search/engine.py`: ranking, filtros (`web`, `images`, `news`, dominio), paginación y sugerencias.
- `nexus_search/server.py`: API REST y página web servida en `/`.

## Uso rápido
```bash
cd search-backend
python3 -m nexus_search.server
# Escucha en http://127.0.0.1:8787
```

## Pruebas
```bash
cd search-backend
python3 -m unittest discover -s tests -v
```

> Nota de transparencia: NEXUS Search **no afirma indexar toda Internet**. Utiliza su índice propio SQLite FTS5 y consulta fuentes públicas permitidas cuando se habilita el modo híbrido.
