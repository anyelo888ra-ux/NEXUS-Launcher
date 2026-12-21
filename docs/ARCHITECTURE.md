# Arquitectura de NEXUS Ecosystem

**NEXUS** utiliza una arquitectura **modular y local-first** dividida en cinco módulos desacoplados, preparada para evolucionar hacia **NEXUS OS**.

```text
NEXUS-Launcher/
├── app/                         # NEXUS Launcher (Android Kotlin + Jetpack Compose)
│   └── src/main/java/com/example/
│       ├── MainActivity.kt      # Edge-to-edge, RoleManager, AppWidgetBind, navegación por estado
│       ├── ui/theme/            # Paletas Obsidian/Pearl, 6 acentos, tipografía local
│       └── nexus/
│           ├── core/
│           │   ├── model/       # Estados inmutables, enums (temas, iconos, canales, ecosistemas)
│           │   └── data/        # Room DB + DataStore (SettingsStore) + BackupHelper (JSON SAF)
│           ├── apps/            # PackageManager, caché LruCache, proveedores y APK local
│           ├── wallpaper/       # Android Photo Picker + WallpaperManager real
│           ├── widgets/         # AppWidgetHost/Manager real y selector
│           ├── updater/         # GitHub Releases API (Stable/Beta/Development), SemVer, OkHttp cancelable
│           ├── desktop/         # Diagnóstico real multi-ventana/freeform/AVF en Android
│           ├── ecosystem/       # EcosystemScreen (Resumen, NEXUS Search híbrido, NEXUS Browser WebView)
│           └── ui/
│               ├── NexusViewModel.kt
│               ├── components/  # Iconos con packs, carpetas 2x2, reloj configurable y Pulso del dispositivo
│               ├── home/        # Escritorio adaptable teléfono/tablet + dock + gestos
│               ├── drawer/      # Cajón con búsqueda, categorías, favoritas y bóveda
│               └── settings/    # Centro unificado de 12 categorías
├── desktop/                     # NEXUS Desktop (Windows 10/11, Electron + QEMU)
│   ├── src/core/                # hardware.js, imageCatalog.js, downloader.js, vmEngine.js, store.js, updater.js
│   ├── src/main.js, preload.js  # IPC aislado con contextIsolation: true
│   ├── src/renderer/            # UI moderna (panel, VMs, descargas, almacenamiento, logs, ajustes)
│   └── tests/desktop.test.js
├── browser/                     # NEXUS Browser (Windows 10/11, Electron/Chromium)
│   ├── src/core/                # urlUtils.js, browserStore.js
│   ├── src/main.js, preload.js  # Navegación segura, filtros HTTPS y WebContents aislado
│   ├── src/renderer/            # Pestañas, omnibox NEXUS Search, marcadores e historial
│   └── tests/browser.test.js
├── search-backend/              # NEXUS Search (Python 3.11 + SQLite FTS5)
│   ├── nexus_search/            # database.py, robots.py, crawler.py, hybrid_providers.py, engine.py, server.py
│   ├── web/index.html           # Interfaz web ligera
│   └── tests/test_search.py
└── shared-api/
    ├── android-images.json      # Única fuente verificada de versiones/arquitecturas/checksums Android
    └── openapi.yaml             # Contrato REST OpenAPI 3.1 entre Launcher, Desktop, Browser y Search
```

## Decisiones clave

- **Separación de responsabilidades**: Cada componente puede compilarse, probarse y ejecutarse de forma independiente.
- **Integridad de imágenes Android**: `desktop/src/core/imageCatalog.js` consume `shared-api/android-images.json` sin inventar enlaces ni checksums.
- **Seguridad y permisos mínimos**:
  - Android: sin permisos amplios de almacenamiento (backup/restore JSON mediante **Storage Access Framework** y wallpapers mediante **Photo Picker**), verificación SHA-256 y confirmación del instalador del sistema.
  - Desktop/Browser: `contextIsolation: true`, validación HTTPS y listas de dominios confiables.
  - Search: respeta `robots.txt` y aplica límites explícitos al crawler; nunca afirma indexar toda la Web.
- **Actualizador multicanal**: tanto Android como Desktop permiten elegir entre `STABLE`, `BETA` y `DEVELOPMENT`, excluyen borradores (`draft`) y filtran correctamente etiquetas `alpha`/`dev` en el canal Beta.
