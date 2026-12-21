# Guía de instalación unificada (NEXUS Ecosystem 2.0)

Consulta también [`INSTALLATION.md`](INSTALLATION.md) para detalles adicionales.

1. **NEXUS Launcher (Android)**:
   ```bash
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. **NEXUS Desktop (Windows 10/11)**:
   Instala Node.js 20+ y QEMU para Windows manualmente. Luego:
   ```powershell
   cd desktop
   npm install
   npm start
   ```
3. **NEXUS Browser (Windows 10/11)**:
   ```powershell
   cd browser
   npm install
   npm start
   ```
4. **NEXUS Search**:
   ```bash
   cd search-backend
   python3 -m nexus_search.server --host 127.0.0.1 --port 8787
   ```
5. **NEXUS AI Core**:
   ```bash
   cd ai-core
   node src/server.js
   ```
6. **NEXUS Website (local)**:
   ```bash
   cd website
   npm test
   ```
