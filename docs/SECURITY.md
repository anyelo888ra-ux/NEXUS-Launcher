# Seguridad de NEXUS Ecosystem 2.0

- **Aislamiento de credenciales**: las claves de proveedores de IA viven solo en el entorno del servidor `ai-core/`; nunca se incluyen en el APK Android, aplicaciones Electron ni en `website/`.
- **Herramientas autorizadas**: NEXUS AI Core exige `confirmed: true` antes de devolver acciones mutadoras (`navigate_screen`, `toggle_theme`) y rechaza herramientas desconocidas.
- **Protección SSRF y esquemas**: los proveedores externos de IA exigen HTTPS y bloquean direcciones privadas/loopback (`ollama` permite loopback únicamente en `http://127.0.0.1` o `localhost`). Tanto NEXUS Browser como el WebView de Android bloquean `javascript:`, `vbscript:` y `data:text/html`.
- **Integridad de binarios**: GitHub Actions genera archivos `SHA256SUMS-*.txt` por componente y el actualizador de Android valida el hash SHA-256 antes de instalar.
- **Escaneo automático**: `.github/workflows/quality.yml` valida archivos JSON/YAML, pruebas multiplataforma y ejecuta búsqueda de patrones de secretos.
