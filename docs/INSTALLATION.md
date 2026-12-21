# Guía de instalación — NEXUS Ecosystem

## 1. NEXUS Launcher (Android)

1. Descarga el APK más reciente desde [GitHub Releases](https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases) o compílalo localmente con:
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. Copia `app/build/outputs/apk/debug/app-debug.apk` a tu teléfono o tablet Android (o usa `adb install -r app/build/outputs/apk/debug/app-debug.apk`).
3. Abre **NEXUS Launcher**, entra a **NEXUS Settings → Pantalla / Sistema** y selecciona **Establecer como launcher predeterminado**.

## 2. NEXUS Search (Servidor local o LAN)

Requiere Python 3.11+ con soporte SQLite FTS5 (incluido por defecto en Python estándar moderno).

```bash
cd search-backend
python3 -m nexus_search.server --host 127.0.0.1 --port 8787
```

Para que **NEXUS Launcher** en otro dispositivo de tu red local pueda conectarse, inicia con `--host 0.0.0.0 --port 8787` y configura la URL en **NEXUS Settings → Integraciones** (ej. `http://192.168.1.50:8787`).

## 3. NEXUS Desktop (Windows 10 / 11)

1. Instala Node.js 20+ (recomendado Node 22 LTS) y [QEMU para Windows](https://www.qemu.org/download/#windows).
2. No se instalan controladores ni virtualizadores de forma silenciosa: instala QEMU manualmente y verifica que `qemu-system-x86_64` esté en el `PATH` o configúralo en NEXUS Desktop.
3. Ejecuta:
   ```powershell
   cd desktop
   npm install
   npm start
   ```
4. Para generar un instalador NSIS y versión portable en Windows:
   ```powershell
   npm run dist:win
   ```

## 4. NEXUS Browser (Windows 10 / 11)

1. Instala Node.js 20+ (recomendado Node 22 LTS).
2. Ejecuta:
   ```powershell
   cd browser
   npm install
   npm start
   ```
3. Para generar el instalador NSIS y versión portable en Windows:
   ```powershell
   npm run dist:win
   ```
