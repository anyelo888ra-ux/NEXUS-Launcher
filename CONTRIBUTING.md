# Contribuir a NEXUS Launcher

¡Gracias por ayudar a construir el primer paso hacia **NEXUS OS**!

## Flujo de trabajo

1. Haz un fork del repositorio y crea una rama desde `main`:
   ```bash
   git checkout -b feat/mi-mejora
   ```
2. Sigue la arquitectura modular descrita en `docs/ARCHITECTURE.md`.
3. Asegúrate de que:
   - No se incluyen claves privadas, keystores ni tokens.
   - No se añaden permisos amplios innecesarios (por ejemplo, usa `PickVisualMedia` en vez de `READ_MEDIA_IMAGES`).
   - Las pruebas unitarias pasan localmente (`./gradlew :app:testDebugUnitTest`).
4. Abre un Pull Request hacia `main`. GitHub Actions ejecutará `android-ci.yml` automáticamente.

## Convenciones de código

- Kotlin y Jetpack Compose con Material 3.
- Estado reactivo con `ViewModel` + `StateFlow` + `collectAsStateWithLifecycle()`.
- Mantener los archivos bajo ~500 líneas y separados por responsabilidad.
- Todo texto visible en la interfaz debe estar en español claro y coherente.
