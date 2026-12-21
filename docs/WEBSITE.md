# NEXUS Official Website — GitHub Pages

El sitio web oficial vive en la carpeta `website/` (preparada también para publicarse en un repositorio independiente `NEXUS-Website` si así se decide) y genera un artefacto estático ultrarrápido en `website/out/` sin dependencias externas en tiempo de ejecución.

## Rutas generadas (13 + 404)

`/`, `/launcher/`, `/desktop/`, `/browser/`, `/search/`, `/ai/`, `/os/`, `/preview/`, `/downloads/`, `/install/`, `/docs/`, `/changelog/`, `/about/`, además de `404.html`, `sitemap.xml`, `robots.txt` y `.nojekyll`.

## Características

- Tema oscuro y claro persistente en `localStorage`.
- Página `/downloads/` conectada a la API pública de GitHub Releases (muestra únicamente binarios reales publicados y sus hashes SHA-256).
- Página `/preview/` claramente identificada como demostración visual interactiva.
- Validación automática de rutas, enlaces internos, metadatos SEO, assets y ausencia de secretos.

## Ejecución y validación local

```bash
cd website
npm run build
npm run validate
```

## Configuración para GitHub Pages

El workflow `.github/workflows/website-deploy.yml` inyecta automáticamente:

- `NEXUS_BASE_PATH=/<nombre-del-repositorio>`
- `NEXUS_SITE_URL=https://<usuario>.github.io/<nombre-del-repositorio>`

Antes de activar el despliegue en producción, habilita **Settings → Pages → Source: GitHub Actions** en el repositorio de GitHub.
