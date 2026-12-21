# Solución de problemas

## Android (NEXUS Launcher)

- **Las pruebas Robolectric fallan con `UnsupportedOperationException` en `DefaultSdkProvider`**: Asegúrate de mantener `sdk=36` en `app/src/test/resources/robolectric.properties` y `@Config(sdk = [36])` en `ExampleRobolectricTest.kt`.
- **No aparece la actualización en el canal Beta**: El filtro del canal Beta excluye borradores (`draft`) y etiquetas `alpha`/`dev`. Selecciona el canal **Desarrollo** si deseas ver compilaciones experimentales.
- **No se puede instalar un APK descargado**: Verifica que el permiso "Instalar apps desconocidas" esté habilitado para NEXUS Launcher y que el SHA-256 coincida con el publicado en GitHub Releases.
- **NEXUS Search no responde desde el teléfono**: Si ejecutas el backend en tu PC, usa `--host 0.0.0.0 --port 8787`, permite el puerto en el firewall de Windows y configura la IP LAN en **NEXUS Settings → Integraciones**.

## Windows (NEXUS Desktop)

- **QEMU no encontrado**: Instala QEMU para Windows desde `https://www.qemu.org/download/#windows` y añade su carpeta `C:\Program Files\qemu` al `PATH` del sistema.
- **La VM va lenta**: Comprueba que Intel VT-x o AMD-V estén activados en la BIOS/UEFI y usa el perfil `low_power` o `balanced` según tu RAM disponible.
- **Error de verificación de checksum**: Para Android-x86 9.0-r2 compara exactamente el SHA-1 oficial de `shared-api/android-images.json`. Para Bliss OS 12/14, descarga también el archivo de checksum publicado en la carpeta oficial de SourceForge.

## Windows (NEXUS Browser)

- **Una página no carga con "HTTPS únicamente" activo**: Algunos servidores locales (`http://127.0.0.1` o `http://192.168.x.x`) funcionan por HTTP. Añade excepción solo para red local o desactiva temporalmente el filtro desde la configuración.

## Python (NEXUS Search)

- **Error `ImportError: Start directory is not importable: 'tests'`**: Ejecuta desde la raíz del repo con:
  ```bash
  python3 -m unittest discover -s search-backend/tests -t search-backend -v
  ```
- **SQLite sin FTS5**: Verifica que tu binario de Python tenga FTS5 compilado ejecutando:
  ```bash
  python3 -c "import sqlite3; c=sqlite3.connect(':memory:'); c.execute('CREATE VIRTUAL TABLE t USING fts5(x)')"
  ```
