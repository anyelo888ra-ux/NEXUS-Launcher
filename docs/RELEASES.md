# Publicación de Versiones y NEXUS Update Center

**NEXUS Launcher** utiliza **GitHub Releases** en `anyelo888ra-ux/NEXUS-Launcher` como canal oficial de distribución.

## Flujo de publicación

1. Actualiza `versionCode` y `versionName` en `app/build.gradle.kts` y añade las notas en `CHANGELOG.md`.
2. Crea y sube una etiqueta SemVer con prefijo `v`:
   ```bash
   git tag -a v1.0.1 -m "NEXUS Launcher v1.0.1"
   git push origin v1.0.1
   ```
3. GitHub Actions ejecuta `.github/workflows/release.yml`:
   - Ejecuta `./gradlew :app:testDebugUnitTest`.
   - Compila el APK release (si están configurados los secretos de firma) o debug fallback.
   - Calcula `SHA256SUMS.txt`.
   - Crea la GitHub Release adjuntando el APK y el archivo SHA-256 en el cuerpo.
4. **NEXUS Update Center** dentro del launcher consulta:
   `https://api.github.com/repos/anyelo888ra-ux/NEXUS-Launcher/releases/latest`
5. Compara la versión con `BuildConfig.VERSION_NAME`, muestra la notificación, descarga el APK, comprueba el SHA-256 y abre el instalador oficial de Android.

## Secretos requeridos en GitHub para firma release consistente

En *Repository Settings → Secrets and variables → Actions*:

- `ANDROID_KEYSTORE_BASE64`: archivo `.jks` codificado en Base64.
- `ANDROID_STORE_PASSWORD`: contraseña del keystore.
- `ANDROID_KEY_PASSWORD`: contraseña del alias `upload`.

> **Importante**: Conserva siempre el mismo keystore y `applicationId = "ai.nexus.launcher"` para permitir actualizaciones in-place sin perder datos del usuario.
