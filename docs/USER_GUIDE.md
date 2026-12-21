# Guía de usuario — NEXUS Ecosystem

## NEXUS Launcher (Android)

- **Escritorio y dock**: Mantén pulsado el fondo para abrir el menú rápido (wallpapers, widgets, carpetas, ajustes y **NEXUS Ecosystem**).
- **Cajón de aplicaciones**: Desliza hacia arriba para buscar, filtrar por categoría, fijar favoritas u ocultar apps en la bóveda local.
- **NEXUS Settings (12 categorías)**:
  1. **Personalización** (tema claro/oscuro/sistema, 6 acentos, color dinámico, forma y pack de iconos: Sistema, Mono, Neón, Cristal oscuro).
  2. **Pantalla** (columnas teléfono/tablet, tamaño de iconos/etiquetas, velocidad de animaciones, dock y reloj).
  3. **Aplicaciones** (gestor de apps, orden del cajón, categorías, favoritas y acceso a NEXUS Apps).
  4. **Rendimiento** (modo ligero, animaciones reducidas e iconos de baja memoria).
  5. **Almacenamiento** (lectura real `StatFs`, limpieza de caché de iconos/actualizaciones y copia/restauración JSON vía SAF).
  6. **Red** (estado real de conectividad Wi-Fi/móvil y URLs del ecosistema).
  7. **Privacidad** (control de historial de búsquedas y recordatorio de copias).
  8. **Seguridad** (bloqueo de enlaces HTTP no seguros y modo HTTPS estricto).
  9. **Actualizaciones** (selector de canal **Estable / Beta / Desarrollo**, verificación y cancelación de descarga).
  10. **Integraciones** (host de NEXUS Desktop, URL de NEXUS Search y página inicial de NEXUS Browser).
  11. **Información del dispositivo** (lectura real de RAM, batería, red y capacidades de modo escritorio Android).
  12. **Opciones avanzadas** (exportar/importar configuración JSON y acceso a ajustes del sistema).
- **NEXUS Ecosystem**: Pantalla con 3 pestañas:
  - **Ecosistema**: diagnóstico del backend Search y catálogo verificado de máquinas virtuales Android.
  - **NEXUS Search**: búsqueda híbrida contra tu instancia `search-backend` (con respaldo transparente a Wikipedia si el backend local no responde).
  - **NEXUS Browser**: navegador `WebView` integrado con zoom, marcadores, HTTPS estricto y bloqueo de esquemas peligrosos.

## NEXUS Desktop (Windows 10/11)

1. Abre la app y revisa el **Panel de hardware** (CPU, arquitectura, RAM, disco libre y virtualización).
2. Ve al **Catálogo Android** para consultar únicamente las combinaciones verificadas (Android 9 `x86`/`x86_64`, Android 10 `x86_64`, Android 11 `x86_64`).
3. Descarga la ISO desde el enlace oficial (o añade tu ISO local) y verifica el checksum cuando corresponda.
4. Crea una VM eligiendo perfil (`low_power`, `balanced`, `performance`) e iníciala con QEMU.

## NEXUS Browser (Windows 10/11)

- Usa la barra unificada (omnibox) para abrir URLs o consultar **NEXUS Search**.
- Activa **HTTPS únicamente** para evitar conexiones inseguras.
- Gestiona pestañas, historial y marcadores desde la barra superior.

## NEXUS Search

- Inicia el servidor en `http://127.0.0.1:8787` para usar la interfaz web incluida en `search-backend/web/index.html`.
- Añade URLs semilla al crawler respetando `robots.txt` para construir tu propio índice SQLite FTS5.
