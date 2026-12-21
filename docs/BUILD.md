# Guía de Compilación (BUILD)

## Requisitos

- JDK 17 o superior.
- Android SDK con `compileSdk 37` y Build Tools actualizados.
- Gradle Wrapper (`./gradlew`).

## Comandos principales

### Ejecutar pruebas unitarias y Robolectric
```bash
./gradlew :app:testDebugUnitTest
```

### Compilar APK Debug
```bash
./gradlew :app:assembleDebug
```
Salida: `app/build/outputs/apk/debug/app-debug.apk`.

### Compilar APK Release (firmado)
Configura las variables de entorno (nunca las guardes en el repositorio):
```bash
export KEYSTORE_PATH=/ruta/segura/my-upload-key.jks
export STORE_PASSWORD=tu_store_password
export KEY_PASSWORD=tu_key_password
./gradlew :app:assembleRelease
```
Salida: `app/build/outputs/apk/release/app-release.apk`.

## Instalación por ADB

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n ai.nexus.launcher/com.example.MainActivity
```
