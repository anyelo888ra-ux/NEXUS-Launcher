# Arquitectura de NEXUS Launcher

**NEXUS Launcher** sigue una arquitectura **MVVM modular y local-first**, preparada para evolucionar hacia el shell del sistema **NEXUS OS**.

## Capas y módulos

```text
app/src/main/java/com/example/
├── MainActivity.kt               # Edge-to-edge, RoleManager, AppWidgetBind, navegación por estado
├── ui/theme/                     # Paletas Obsidian/Pearl, acentos, tipografía Space Grotesk/Inter/JetBrains Mono
└── nexus/
    ├── core/
    │   ├── model/                # Estados inmutables, enums de ajustes y modelos de dominio
    │   └── data/                 # Room DB (items, carpetas, widgets, app_meta) + DataStore (SettingsStore)
    ├── apps/                     # PackageManager, caché LruCache, BroadcastReceiver, proveedores de tiendas y APK local
    ├── wallpaper/                # Photo Picker, copia persistente en filesDir, WallpaperManager real
    ├── widgets/                  # AppWidgetHost/Manager real y selector de widgets
    ├── updater/                  # GitHub Releases API (Retrofit/Moshi), SemVer, descarga OkHttp y SHA-256
    ├── desktop/                  # Contrato aislado para futuro modo PC y diagnóstico multi-ventana/AVF
    └── ui/
        ├── NexusViewModel.kt     # Estado reactivo unificado con StateFlow
        ├── components/           # Iconos, carpetas 2x2, reloj configurable y widgets integrados
        ├── home/                 # Escritorio adaptable teléfono/tablet + dock + gestos
        ├── drawer/               # Cajón de aplicaciones con búsqueda, categorías, favoritas y bóveda
        └── settings/             # 7 categorías de NEXUS Settings
```

## Decisiones clave

- **Persistencia local independiente**: Room para distribución de escritorio/carpetas/widgets y metadatos de uso; DataStore Preferences para ajustes.
- **Sin acoplamiento GMS**: Google Play Store y Aurora Store son proveedores opcionales desacoplados mediante `NexusAppProvider`.
- **Seguridad en widgets e instalaciones**: Usa `ACTION_APPWIDGET_BIND` (no `BIND_APPWIDGET`) y `FileProvider` + confirmación del instalador del sistema.
- **Preparación para NEXUS OS**: El paquete `desktop/` define `DesktopWindowSpec` y `DesktopModeInspector` sin impactar el rendimiento del launcher principal.
