# Licencias y fuentes oficiales de imágenes Android

**NEXUS Desktop** no redistribuye imágenes ISO propietarias ni altera los binarios upstream. Cada imagen se obtiene directamente de su proyecto oficial:

## 1. Android-x86 9.0-r2 (Pie, API 28)

- **Arquitecturas verificadas**: `x86_64` (`android-x86_64-9.0-r2.iso`, ~966 MB) y `x86` 32 bits (`android-x86-9.0-r2.iso`, ~761 MB).
- **Licencia**: Apache-2.0 / GPLv2 (kernel Linux LTS 4.19.110).
- **Notas oficiales**: `https://www.android-x86.org/releases/releasenote-9-0-r2.html`
- **Repositorio de descarga**: `https://sourceforge.net/projects/android-x86/files/Release%209.0/`
- **Checksums SHA-1 oficiales verificados**:
  - `android-x86_64-9.0-r2.iso`: `1cc85b5ed7c830ff71aecf8405c7281a9c995aa0`
  - `android-x86-9.0-r2.iso`: `d72bbd11c1bedbe99f50da54731c6a83b41becb0`

## 2. Bliss OS 12 (Android 10, API 29)

- **Arquitectura verificada**: `x86_64` únicamente (`Bliss-OS_v12.x-x86_64.iso`, ~1350 MB).
- **Licencia**: Apache-2.0 / GPLv2 (kernel Linux).
- **Sitio oficial**: `https://blissos.org/`
- **Repositorio de descarga**: `https://sourceforge.net/projects/blissos-x86/files/Official/`
- **Checksum**: `null` en el catálogo (múltiples compilaciones archivadas por carpeta). Verifica el hash directamente en la página oficial de SourceForge antes de iniciar la instalación.

## 3. Bliss OS 14.10 (Android 11, API 30)

- **Arquitectura verificada**: `x86_64` únicamente (`Bliss-v14.10.x-x86_64.iso`, ~1800 MB).
- **Licencia**: Apache-2.0 / GPLv2 (kernel Linux LTS).
- **Sitio oficial**: `https://blissos.org/`
- **Repositorio de descarga**: `https://sourceforge.net/projects/blissos-x86/files/Official/`
- **Checksum**: `null` en el catálogo (variantes FOSS / OpenGApps distintas). Verifica el hash directamente en la carpeta oficial `Official/BlissOS14` de SourceForge.

## Combinaciones no soportadas

- **Android 10 `x86` (32 bits)**: sin imagen oficial verificada para distribución general.
- **Android 11 `x86` (32 bits)**: Bliss OS 14 se distribuye oficialmente solo para `x86_64`.

> La fuente única de verdad en tiempo de ejecución es [`shared-api/android-images.json`](../shared-api/android-images.json).
