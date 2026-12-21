# Política de Seguridad

Consulta también [`docs/SECURITY.md`](docs/SECURITY.md).

## Principios de seguridad en NEXUS Ecosystem

- **Sin instalaciones silenciosas**: NEXUS nunca omite las protecciones del sistema operativo ni ejecuta comandos arbitrarios con privilegios elevados.
- **Claves únicamente en servidor**: las API keys de proveedores de IA se configuran exclusivamente en el entorno del servidor `ai-core/`. Nunca se incrustan en el APK Android, aplicaciones Desktop/Browser ni en la web estática `website/`.
- **Verificación de APK e instaladores**: cada workflow genera archivos `SHA256SUMS-*.txt`. Antes de lanzar el instalador oficial de Android mediante `FileProvider`, se valida con `PackageManager.getPackageArchiveInfo()` y se comprueba el hash **SHA-256**.
- **Herramientas de IA con confirmación**: las acciones que navegan pantallas o modifican preferencias exigen confirmación explícita del usuario.
- **Permisos mínimos**: fondos de pantalla vía Android Photo Picker, copias JSON vía Storage Access Framework y visibilidad de paquetes mediante `<queries>`.

## Reportar una vulnerabilidad

Abre un aviso privado (Security Advisory) en `anyelo888ra-ux/NEXUS-Launcher` antes de divulgar detalles públicamente.
