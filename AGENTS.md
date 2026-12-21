# AGENTS.md — Guía para colaboradores y agentes IA

Este repositorio implementa **NEXUS Launcher** (`ai.nexus.launcher`) en Kotlin + Jetpack Compose (Material 3).

## Reglas esenciales

1. **No romper la arquitectura modular**:
   - `core/model/`: Modelos inmutables y enums de configuración.
   - `core/data/`: Room (`LauncherDatabase`, `LauncherDao`), DataStore (`SettingsStore`), y `LauncherRepository`.
   - `apps/`: `AppManager`, `AppProvider` (Play Store, Aurora Store, NEXUS Store, APK local), `NexusAppsScreen`.
   - `wallpaper/`: `WallpaperManagerHelper`, `WallpaperScreen`.
   - `widgets/`: `NexusWidgetHost`, `WidgetPickerSheet`.
   - `updater/`: `GitHubReleasesApi`, `UpdateRepository`, `UpdateCenterScreen`.
   - `desktop/`: Contrato separado para el futuro **NEXUS Desktop Mode**.
   - `ui/`: `NexusViewModel`, `home/`, `drawer/`, `settings/`, `components/`.
2. **Sin dependencias obligatorias de Google**: El launcher debe funcionar de forma autónoma sin GMS/Firebase.
3. **No commitear claves privadas**: Nunca incluir `.jks`, `.keystore` de release ni tokens.
4. **Verificación**: Ejecutar `./gradlew :app:testDebugUnitTest` y `./gradlew :app:assembleDebug` después de cambios relevantes.
5. **Pruebas JVM**: Usar Robolectric fijado a `@Config(sdk = [36])`.
