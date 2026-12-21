# Guía de desarrollo

## Requisitos de entorno

- **Android**: JDK 21, Gradle Wrapper (`./gradlew`). No usar `local.properties` para claves.
- **Desktop y Browser**: Node.js 20+ (CI usa Node 22).
- **Search**: Python 3.11+ con SQLite FTS5.

## Flujo de pruebas antes de abrir PR

```bash
# 1. Android
./gradlew test --warning-mode=summary
./gradlew :app:testDebugUnitTest --warning-mode=summary
./gradlew :app:assembleDebug --warning-mode=summary

# 2. NEXUS Search
python3 -m unittest discover -s search-backend/tests -t search-backend -v

# 3. NEXUS Desktop
node --test desktop/tests/desktop.test.js

# 4. NEXUS Browser
node --test browser/tests/browser.test.js
```

## Flujos de CI (GitHub Actions)

- `.github/workflows/android-ci.yml`: Pruebas unitarias/Robolectric y ensamblado Debug APK con `debug.keystore` efímero.
- `.github/workflows/release.yml`: Publicación de APK firmado y `SHA256SUMS.txt` al etiquetar `v*`.
- `.github/workflows/search-ci.yml`: Verificación FTS5 y suite `unittest` de Python.
- `.github/workflows/desktop-ci.yml`: Pruebas Node 22 y empaquetado NSIS/Portable en `windows-latest` (manual/tag).
- `.github/workflows/browser-ci.yml`: Pruebas Node 22 y empaquetado NSIS/Portable en `windows-latest` (manual/tag).

## Reglas de contribución

1. Conserva todas las funciones existentes y evita reemplazar lógica real con simulaciones.
2. Actualiza `shared-api/android-images.json` únicamente con URLs y checksums verificados en fuentes oficiales.
3. Añade pruebas unitarias para cualquier lógica nueva en `updater`, `core/data`, `desktop/src/core`, `browser/src/core` o `search-backend/nexus_search`.
