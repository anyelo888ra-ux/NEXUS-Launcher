# NEXUS Ecosystem 2.0

**NEXUS** es un ecosistema modular multiplataforma centrado en **NEXUS Launcher** (Android), acompañado de **NEXUS Desktop** (Windows 10/11 con QEMU), **NEXUS Browser**, **NEXUS Search**, **NEXUS AI Core** y la **Web Oficial** preparada para GitHub Pages.

Repositorio oficial: `https://github.com/anyelo888ra-ux/NEXUS-Launcher`

---

## Componentes del ecosistema

| Componente | Carpeta | Tecnología | Propósito |
| --- | --- | --- | --- |
| **NEXUS Launcher** | `app/` | Android (Kotlin, Jetpack Compose, Room, DataStore) | Launcher predeterminado teléfono/tablet, widgets reales, carpetas, temas, actualizador multicanal, Ecosystem y cliente NEXUS AI |
| **NEXUS Desktop** | `desktop/` | Windows 10/11 (Electron, Node.js, QEMU) | Detección de hardware, catálogo verificado Android 9/10/11 y VMs Android reales |
| **NEXUS Browser** | `browser/` | Windows 10/11 (Electron / Chromium) | Navegador oficial con pestañas, marcadores, HTTPS estricto e integración NEXUS Search |
| **NEXUS Search** | `search-backend/` | Python 3.11+ (stdlib + SQLite FTS5) | Cola de URLs, `robots.txt`, crawler HTML y búsqueda híbrida transparente |
| **NEXUS AI Core** | `ai-core/` | Node.js 20+ (stdlib, sin claves en cliente) | Proxy/adaptadores (`local`, `gemini`, `openai_compatible`, `ollama`), sesiones opcionales y herramientas con confirmación |
| **Web Oficial** | `website/` | Generador estático HTML/CSS/JS | Sitio oficial de 13 rutas para GitHub Pages, SEO, `sitemap.xml`, `404.html`, `/downloads/` en vivo y `/preview/` |
| **API Compartida** | `shared-api/` | OpenAPI 3.1 + JSON | Contrato REST y catálogo verificado `android-images.json` |

---

## Workflows independientes de GitHub Actions

- `.github/workflows/android-build.yml` — Pruebas, APK Debug/Release (con secretos opcionales) y `SHA256SUMS-android.txt`.
- `.github/workflows/desktop-build.yml` — Pruebas y empaquetado Windows NSIS/Portable + `SHA256SUMS-desktop.txt`.
- `.github/workflows/website-deploy.yml` — Compilación, validación de rutas/enlaces/SEO/secretos y despliegue automático a GitHub Pages.
- `.github/workflows/unified-release.yml` — Release unificada por tag `v*` o manual, sin sobrescribir ni duplicar releases.
- `.github/workflows/quality.yml` — Suite multiplataforma, validación JSON/YAML y escaneo de secretos.

---

## Verificación local

```bash
# Android
./gradlew test :app:testDebugUnitTest :app:assembleDebug

# AI Core, Desktop y Browser
node --test ai-core/tests/ai-core.test.js desktop/tests/desktop.test.js browser/tests/browser.test.js

# NEXUS Search
python3 -m unittest discover -s search-backend/tests -t search-backend -v

# Web Oficial
cd website && npm test
```

## Documentación

- [Instalación rápida (2.0)](docs/INSTALL.md) · [Instalación detallada](docs/INSTALLATION.md)
- [Arquitectura](docs/ARCHITECTURE.md)
- [NEXUS AI Core](docs/AI.md)
- [Web Oficial / GitHub Pages](docs/WEBSITE.md)
- [Seguridad](docs/SECURITY.md) · [Política raíz](SECURITY.md)
- [Requisitos](docs/REQUIREMENTS.md) · [Guía de usuario](docs/USER_GUIDE.md) · [Solución de problemas](docs/TROUBLESHOOTING.md)
- [Licencias de imágenes Android](docs/ANDROID_IMAGES_LICENSES.md) · [Desarrollo](docs/DEVELOPMENT.md) · [Compilación](docs/BUILD.md) · [Releases](docs/RELEASES.md)

## Licencia

Licencia [MIT](LICENSE) para el código propio de NEXUS.
