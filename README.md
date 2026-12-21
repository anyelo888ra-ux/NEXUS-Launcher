# NEXUS Launcher

**NEXUS Launcher** es un launcher Android moderno, ligero, adaptable y modular diseñado para **teléfonos y tablets**. Es el primer paso visual y funcional hacia **NEXUS OS**.

Identidad del paquete: `ai.nexus.launcher`

---

## Características principales

- **Launcher predeterminado real**: Declara `CATEGORY_HOME` y `CATEGORY_DEFAULT` y permite configurarse mediante `RoleManager.ROLE_HOME` / Ajustes de Android.
- **Escritorio adaptable teléfono/tablet**: Cuadrícula responsive con páginas múltiples (`HorizontalPager`), dock flotante configurable, reloj/fecha minimalista, barra de búsqueda y diseño automático para pantallas amplias.
- **Cajón de aplicaciones real**: Basado en `PackageManager`, caché `LruCache`, actualización automática ante instalaciones/desinstalaciones (`BroadcastReceiver`), búsqueda en vivo, orden alfabético / reciente / más usadas, categorías, favoritas y bóveda local de apps ocultas.
- **Carpetas de aplicaciones**: Vista previa 2×2, ventana modal, renombrado, añadir/quitar aplicaciones y eliminación persistente con Room.
- **Widgets reales de Android**: Integración con `AppWidgetHost` y `AppWidgetManager` para vincular widgets del sistema con autorización oficial, además de widgets integrados **NEXUS** (Pulso del dispositivo RAM/Batería/Almacenamiento y Centro rápido).
- **NEXUS Apps**: Gestor de apps instaladas (abrir, info, desinstalar mediante diálogo oficial), arquitectura modular de tiendas (Google Play Store, Aurora Store, NEXUS Store futura) e **Instalador APK local** con inspección de archivo y verificación SHA-256.
- **Wallpaper Manager**: Selección con **Android Photo Picker** (sin permisos amplios de almacenamiento), colección de 4 wallpapers originales incluidos, ajuste de zoom/desplazamiento, aplicación real al escritorio y pantalla de bloqueo vía `WallpaperManager`.
- **NEXUS Settings**: 7 categorías persistentes con DataStore (*Personalización, Pantalla, Dock, Aplicaciones, Gestos, Rendimiento y Sistema*).
- **NEXUS Update Center**: Consulta `GitHub Releases API` (`anyelo888ra-ux/NEXUS-Launcher`), compara versiones SemVer, muestra notas de cambios, descarga APK con barra de progreso, verifica SHA-256 y abre el instalador oficial de Android.
- **NEXUS Desktop Mode (arquitectura preparada)**: Módulo separado (`desktop/`) con inspección real de capacidades multiventana, freeform y AVF del dispositivo.

---

## Requisitos y compilación

Consulta [`docs/BUILD.md`](docs/BUILD.md) para instrucciones detalladas.

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Cómo establecerlo como launcher predeterminado

1. Instala el APK en tu teléfono, tablet o emulador Android.
2. Abre **NEXUS Launcher**.
3. Ve a **NEXUS Settings** (icono de engranaje en la esquina superior derecha).
4. Pulsa **Establecer como launcher predeterminado** y selecciona **NEXUS Launcher** en el diálogo del sistema.

## Cómo probar en un emulador Android

1. Crea un emulador de teléfono (ej. Pixel 8) y otro de tablet (ej. Pixel Tablet) con API 34–36.
2. Instala con: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
3. Pulsa el botón Inicio (Home) y elige **NEXUS Launcher → Siempre**.

## Cómo publicar una nueva versión

Consulta [`docs/RELEASES.md`](docs/RELEASES.md). Al subir una etiqueta `v*` (por ejemplo `v1.0.1`), GitHub Actions ejecuta `.github/workflows/release.yml`, verifica pruebas, compila el APK, genera `SHA256SUMS.txt` y publica la release.

---

## Licencia

Distribuido bajo la licencia [MIT](LICENSE).
