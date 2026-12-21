# Changelog

Todos los cambios notables en **NEXUS Launcher** se documentarán en este archivo.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y [Semantic Versioning](https://semver.org/).

## [1.0.0] - 2026-12-20

### Añadido
- Launcher Android real (`CATEGORY_HOME`, `CATEGORY_DEFAULT`, `RoleManager.ROLE_HOME`).
- Escritorio multipágina adaptable para teléfonos y tablets con `HorizontalPager`.
- Dock flotante personalizable (cristal, sólido, transparente, tamaño, opacidad, posición tablet).
- Reloj y fecha configurables y barra de búsqueda integrada.
- Cajón de aplicaciones real basado en `PackageManager` con búsqueda, ordenamiento, categorías, favoritas y bóveda oculta local.
- Carpetas de aplicaciones interactivas con vista previa 2×2 y persistencia en Room.
- Soporte real de widgets Android (`AppWidgetHost`) y widgets integrados NEXUS (Pulso del sistema y Centro rápido).
- **Wallpaper Manager** con Photo Picker oficial, 4 fondos originales incluidos, recorte y aplicación al sistema.
- **NEXUS Apps** con gestor de instaladas, proveedores de tiendas (Play Store, Aurora Store, NEXUS Store futura) e instalador APK local con verificación SHA-256.
- **NEXUS Settings** con 7 categorías persistidas mediante DataStore.
- **NEXUS Update Center** conectado a GitHub Releases API con descarga progresiva y verificación de integridad.
- Módulo base aislado para **NEXUS Desktop Mode** con diagnóstico de capacidades del dispositivo.
- Workflows de GitHub Actions (`android-ci.yml` y `release.yml`).
