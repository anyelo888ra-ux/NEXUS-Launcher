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

## Workflow único de GitHub Actions

- `.github/workflows/nexus-all-in-one.yml` — Ejecuta automáticamente en un solo flujo:
  - Calidad, pruebas (`ai-core`, `desktop`, `browser`, `search-backend`), validación JSON/YAML y escaneo de secretos.
  - Compilación y pruebas **Android** (APK Debug y APK Release opcional si existen secretos + `SHA256SUMS-android.txt`).
  - Compilación y empaquetado **Windows** de **NEXUS Desktop** y **NEXUS Browser** (NSIS/Portable + SHA-256).
  - Compilación, validación y despliegue automático de la **Web Oficial** a GitHub Pages en `main`.
  - Publicación automática de una **GitHub Release unificada** al subir un tag `v*` o ejecutarlo manualmente con `publish_release: true`.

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
