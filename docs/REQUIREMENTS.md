# Requisitos del sistema

## NEXUS Launcher (Android)

- **Sistema operativo**: Android 8.0+ (recomendado Android 11–15).
- **RAM**: mínimo 2 GB (se incluye **Modo ligero** e iconos de baja memoria para dispositivos modestos).
- **Almacenamiento**: ~60 MB libres para la app y caché de iconos.
- **Dispositivos**: teléfonos y tablets en orientación vertical u horizontal.

## NEXUS Desktop (Windows 10 / 11)

- **Sistema operativo**: Windows 10 (64 bits, 21H2+) o Windows 11.
- **Procesador**: x86_64 con soporte de virtualización por hardware (Intel VT-x / AMD-V) recomendado para aceleración WHPX/HAXM en QEMU.
- **RAM**:
  - Android 9 (`x86`): mínimo 4 GB en host (1.5–2 GB asignados a VM).
  - Android 9 (`x86_64`): mínimo 4–6 GB en host (2–4 GB asignados a VM).
  - Android 10 (`x86_64`, Bliss OS 12): mínimo 6–8 GB en host (3–4 GB asignados a VM).
  - Android 11 (`x86_64`, Bliss OS 14): mínimo 8 GB en host (4–6 GB asignados a VM).
- **Disco libre**: 15–30 GB por máquina virtual Android.
- **Software requerido**: Node.js 20+ (para ejecutar desde código fuente) y QEMU para Windows.

## NEXUS Browser (Windows 10 / 11)

- **Sistema operativo**: Windows 10 / 11 (64 bits).
- **RAM**: mínimo 2 GB libres.
- **Disco libre**: ~300 MB.
- **Red**: conexión HTTP/HTTPS; opcionalmente instancia local/LAN de NEXUS Search.

## NEXUS Search (Backend)

- **Runtime**: Python 3.11+ (sin dependencias pip externas obligatorias).
- **Base de datos**: SQLite 3 con FTS5 habilitado.
- **RAM / Disco**: mínimo 256 MB RAM y espacio acorde al tamaño de tu índice local.
