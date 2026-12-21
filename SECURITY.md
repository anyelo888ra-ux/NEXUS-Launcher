# Política de Seguridad

## Principios de seguridad en NEXUS Launcher

- **Sin instalaciones silenciosas**: NEXUS Launcher nunca intenta omitir las protecciones de Android ni usa permisos privilegiados de sistema para instalar paquetes.
- **Verificación de APK**: Antes de lanzar el instalador oficial de Android mediante `FileProvider`, cada APK descargado o seleccionado se valida con `PackageManager.getPackageArchiveInfo()` y se calcula su hash **SHA-256**. Si la release de GitHub incluye un hash SHA-256 y no coincide, el archivo se descarta inmediatamente.
- **Sin claves privadas en el repositorio**: Los keystores de firma de producción se inyectan únicamente en CI/CD mediante GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`).
- **Permisos mínimos**:
  - Selección de fondos de pantalla mediante **Android Photo Picker** (cero permisos de almacenamiento).
  - Visibilidad de paquetes mediante declaraciones `<queries>` específicas en `AndroidManifest.xml` en lugar de `QUERY_ALL_PACKAGES`.

## Reportar una vulnerabilidad

Si detectas un problema de seguridad, abre un aviso privado (Security Advisory) en el repositorio `anyelo888ra-ux/NEXUS-Launcher` antes de divulgar detalles públicamente.
