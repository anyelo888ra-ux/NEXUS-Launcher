"""Verificación de robots.txt y validación estricta de URLs públicas."""

from __future__ import annotations

import ipaddress
import time
from urllib.parse import urlparse
from urllib.request import Request, urlopen
from urllib.robotparser import RobotFileParser

USER_AGENT = "NEXUSSearchBot/1.0 (+https://github.com/anyelo888ra-ux/NEXUS-Launcher)"


def is_safe_public_url(raw_url: str) -> tuple[bool, str]:
    """Permite únicamente URLs HTTP/HTTPS hacia dominios públicos (bloquea loopback y redes privadas)."""
    try:
        parsed = urlparse(raw_url.strip())
    except ValueError:
        return False, "URL mal formada"

    if parsed.scheme not in ("http", "https"):
        return False, "Solo se permiten esquemas http y https"
    host = (parsed.hostname or "").strip().lower()
    if not host:
        return False, "Host vacío"
    if host in ("localhost",) or host.endswith(".local"):
        return False, "Host local bloqueado"

    try:
        ip = ipaddress.ip_address(host)
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved or ip.is_multicast:
            return False, "Dirección IP privada o reservada bloqueada"
    except ValueError:
        # Nombre de dominio estándar
        if "." not in host:
            return False, "Dominio inválido"

    return True, host


class RobotsComplianceCache:
    """Cachea reglas robots.txt por origen y aplica control de frecuencia por host."""

    def __init__(self, ttl_seconds: int = 3600, min_delay_seconds: float = 2.0) -> None:
        self.ttl_seconds = ttl_seconds
        self.min_delay_seconds = min_delay_seconds
        self._parsers: dict[str, tuple[float, RobotFileParser]] = {}
        self._last_hit: dict[str, float] = {}

    def can_fetch(self, url: str, fetcher=None) -> tuple[bool, str]:
        safe, host_or_err = is_safe_public_url(url)
        if not safe:
            return False, host_or_err

        parsed = urlparse(url)
        origin = f"{parsed.scheme}://{parsed.netloc}"
        now = time.time()

        cached = self._parsers.get(origin)
        if not cached or (now - cached[0]) > self.ttl_seconds:
            parser = RobotFileParser()
            robots_url = f"{origin}/robots.txt"
            try:
                if fetcher is not None:
                    content = fetcher(robots_url)
                else:
                    req = Request(robots_url, headers={"User-Agent": USER_AGENT})
                    with urlopen(req, timeout=5) as resp:
                        content = resp.read(128 * 1024).decode("utf-8", errors="replace")
                parser.parse(content.splitlines())
            except Exception:
                # Si robots.txt no está disponible (p. ej. 404), se permite con precaución
                parser.parse([])
            self._parsers[origin] = (now, parser)
            cached = self._parsers[origin]

        parser = cached[1]
        if not parser.can_fetch(USER_AGENT, url):
            return False, "Bloqueado por robots.txt"

        last = self._last_hit.get(host_or_err, 0.0)
        if (now - last) < self.min_delay_seconds:
            return False, "Límite de frecuencia activo para este host"

        self._last_hit[host_or_err] = now
        return True, host_or_err
