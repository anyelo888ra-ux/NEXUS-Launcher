import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');
const OUT = path.join(ROOT, 'out');
const BASE_PATH = String(process.env.NEXUS_BASE_PATH || '').replace(/\/+$/, '');
const SITE_URL = String(process.env.NEXUS_SITE_URL || 'https://anyelo888ra-ux.github.io/NEXUS-Launcher').replace(/\/+$/, '');

function href(routePath) {
  if (!routePath || routePath === '/') return BASE_PATH ? `${BASE_PATH}/` : '/';
  const normalized = routePath.startsWith('/') ? routePath : `/${routePath}`;
  const withSlash = normalized.endsWith('/') ? normalized : `${normalized}/`;
  return `${BASE_PATH}${withSlash}`;
}

function asset(rel) {
  return `${BASE_PATH}/assets/${rel}`;
}

const NAV_ITEMS = [
  ['/', 'Inicio'],
  ['/launcher', 'Launcher'],
  ['/desktop', 'Desktop'],
  ['/browser', 'Browser'],
  ['/search', 'Search'],
  ['/ai', 'AI'],
  ['/os', 'NEXUS OS'],
  ['/preview', 'Preview'],
  ['/downloads', 'Descargas'],
  ['/install', 'Instalación'],
  ['/docs', 'Docs']
];

const PAGES = [
  {
    route: '/',
    title: 'NEXUS Ecosystem — Launcher, Desktop, Browser, Search y AI',
    description: 'Ecosistema multiplataforma modular preparado para Android, Windows y el futuro NEXUS OS.',
    body: `
      <section class="hero">
        <span class="badge">NEXUS Ecosystem 2.0 · Open Source</span>
        <h1>Tu ecosistema multiplataforma hacia NEXUS OS</h1>
        <p>Unimos <strong>NEXUS Launcher</strong> para Android, <strong>NEXUS Desktop</strong> con Android virtual real (QEMU), <strong>NEXUS Browser</strong>, <strong>NEXUS Search</strong> híbrido y <strong>NEXUS AI Core</strong> sin claves expuestas en el cliente.</p>
        <div class="actions">
          <a class="btn btn-primary" href="${href('/downloads')}">Ir a Descargas</a>
          <a class="btn btn-secondary" href="${href('/preview')}">Ver Demostración</a>
          <a class="btn btn-secondary" href="${href('/install')}">Guía de Instalación</a>
        </div>
      </section>
      <h2 class="section-title">Productos del ecosistema</h2>
      <div class="grid">
        <article class="card"><h3>NEXUS Launcher</h3><p>Launcher Android moderno en Kotlin y Jetpack Compose para teléfonos y tablets, widgets reales, carpetas, temas y actualizador multicanal.</p><a href="${href('/launcher')}">Explorar Launcher →</a></article>
        <article class="card"><h3>NEXUS Desktop</h3><p>Administrador Windows 10/11 para máquinas virtuales Android 9, 10 y 11 verificadas con QEMU.</p><a href="${href('/desktop')}">Explorar Desktop →</a></article>
        <article class="card"><h3>NEXUS Browser</h3><p>Navegador oficial basado en Chromium/Electron con HTTPS estricto e integración con NEXUS Search.</p><a href="${href('/browser')}">Explorar Browser →</a></article>
        <article class="card"><h3>NEXUS Search</h3><p>Motor de búsqueda modular con SQLite FTS5, crawler respetuoso de robots.txt y adaptadores híbridos.</p><a href="${href('/search')}">Explorar Search →</a></article>
        <article class="card"><h3>NEXUS AI Core</h3><p>Arquitectura de adaptadores segura sin API keys en clientes, con asistente local y acciones confirmadas.</p><a href="${href('/ai')}">Explorar AI Core →</a></article>
        <article class="card"><h3>NEXUS OS</h3><p>Hoja de ruta arquitectónica para convertir NEXUS Launcher y sus servicios en un shell Android propio.</p><a href="${href('/os')}">Ver visión NEXUS OS →</a></article>
      </div>
      <div class="notice">Todas las descargas publicadas se consultan en tiempo real desde la API pública de GitHub Releases. Nunca se muestran enlaces ficticios ni binarios inexistentes.</div>
    `
  },
  {
    route: '/launcher',
    title: 'NEXUS Launcher — Android',
    description: 'Launcher Android real en Kotlin y Jetpack Compose para teléfonos y tablets.',
    body: `
      <section class="hero"><span class="badge">Android 8.0+ · Kotlin + Compose</span><h1>NEXUS Launcher</h1><p>Launcher predeterminado real con escritorio multipágina, dock adaptable, cajón con búsqueda y categorías, carpetas 2×2, widgets reales del sistema y 12 categorías de ajustes.</p></section>
      <div class="grid">
        <article class="card"><h3>Personalización total</h3><p>Tema claro/oscuro/sistema, 8 colores de acento, 4 packs visuales de iconos y velocidad de animaciones configurable.</p></article>
        <article class="card"><h3>Seguridad e integridad</h3><p>Verificación SHA-256 en el instalador APK y actualizaciones multicanal (Stable, Beta, Development) con cancelación.</p></article>
        <article class="card"><h3>Copia JSON sin permisos amplios</h3><p>Exportación e importación portable mediante Storage Access Framework (SAF) y fondos mediante Photo Picker.</p></article>
      </div>
    `
  },
  {
    route: '/desktop',
    title: 'NEXUS Desktop — Windows 10/11',
    description: 'Administrador oficial de máquinas virtuales Android reales mediante QEMU.',
    body: `
      <section class="hero"><span class="badge">Windows 10/11 · Electron + QEMU</span><h1>NEXUS Desktop</h1><p>Detecta CPU, arquitectura, RAM, disco y virtualización para ejecutar imágenes reales y verificadas de Android-x86 y Bliss OS.</p></section>
      <div class="table-wrap"><table><thead><tr><th>Versión</th><th>Arquitectura</th><th>Imagen</th><th>Checksum</th></tr></thead><tbody>
        <tr><td>Android 9 (Pie)</td><td>x86_64</td><td>android-x86_64-9.0-r2.iso (~966 MB)</td><td>SHA-1 oficial verificado</td></tr>
        <tr><td>Android 9 (Pie)</td><td>x86 (32 bits)</td><td>android-x86-9.0-r2.iso (~761 MB)</td><td>SHA-1 oficial verificado</td></tr>
        <tr><td>Android 10</td><td>x86_64</td><td>Bliss OS 12 (~1350 MB)</td><td>Verificar en SourceForge</td></tr>
        <tr><td>Android 11</td><td>x86_64</td><td>Bliss OS 14.10 (~1800 MB)</td><td>Verificar en SourceForge</td></tr>
      </tbody></table></div>
    `
  },
  {
    route: '/browser',
    title: 'NEXUS Browser — Navegador oficial',
    description: 'Navegador Chromium/Electron seguro con NEXUS Search integrado.',
    body: `
      <section class="hero"><span class="badge">Chromium / Electron</span><h1>NEXUS Browser</h1><p>Navegación limpia con pestañas, marcadores, historial, restauración de sesión y modo HTTPS únicamente.</p></section>
      <div class="grid">
        <article class="card"><h3>Privacidad y seguridad</h3><p>Bloquea esquemas inseguros (javascript:, file://) y evita contenido mixto no cifrado.</p></article>
        <article class="card"><h3>Omnibox unificado</h3><p>Resuelve URLs directas y consultas contra tu instancia de NEXUS Search.</p></article>
      </div>
    `
  },
  {
    route: '/search',
    title: 'NEXUS Search — Buscador híbrido',
    description: 'Backend de búsqueda modular con SQLite FTS5 y respeto a robots.txt.',
    body: `
      <section class="hero"><span class="badge">Python 3.11+ · SQLite FTS5</span><h1>NEXUS Search</h1><p>Construye tu propio índice local respetando robots.txt y combina resultados propios con respaldo externo transparente. No afirma indexar toda Internet.</p></section>
      <pre class="code-box">cd search-backend\npython3 -m nexus_search.server --host 127.0.0.1 --port 8787</pre>
    `
  },
  {
    route: '/ai',
    title: 'NEXUS AI Core — Arquitectura segura',
    description: 'Adaptadores compartidos de IA sin API keys en aplicaciones cliente ni GitHub Pages.',
    body: `
      <section class="hero"><span class="badge">NEXUS AI Core 2.0</span><h1>Inteligencia artificial modular y honesta</h1><p>Capa compartida para Launcher, Desktop, Browser y futuro NEXUS OS. Las claves permanecen exclusivamente en el servidor backend.</p></section>
      <div class="grid">
        <article class="card"><h3>Adaptadores intercambiables</h3><p>Soporta modo local por reglas, Gemini, proveedores compatibles con OpenAI y Ollama local.</p></article>
        <article class="card"><h3>Herramientas autorizadas</h3><p>Toda acción que modifica ajustes o navega pantallas solicita confirmación explícita del usuario. Sin comandos arbitrarios.</p></article>
        <article class="card"><h3>Transparencia total</h3><p>No existe todavía un modelo propio entrenado. Sin proveedor conectado, el asistente opera con reglas locales.</p></article>
      </div>
    `
  },
  {
    route: '/os',
    title: 'NEXUS OS — Hoja de ruta',
    description: 'Evolución progresiva de NEXUS Launcher hacia un sistema operativo basado en Android.',
    body: `
      <section class="hero"><span class="badge">Visión a futuro</span><h1>Camino hacia NEXUS OS</h1><p>Hoy NEXUS Launcher es un launcher Android completo; la separación modular prepara el salto a un shell de sistema y entorno de escritorio.</p></section>
      <div class="grid">
        <article class="card"><h3>Fase 1 · Completada</h3><p>Launcher Android real, widgets, temas, actualizador y respaldo JSON.</p></article>
        <article class="card"><h3>Fase 2 · En curso</h3><p>NEXUS Desktop (QEMU), Browser, Search, AI Core, web oficial y CI independiente.</p></article>
        <article class="card"><h3>Fase 3 · Futura</h3><p>Integración profunda del asistente del sistema, ventanas libres y distribución propia.</p></article>
      </div>
    `
  },
  {
    route: '/preview',
    title: 'Preview — Demostraciones interactivas',
    description: 'Vista previa interactiva identificada claramente como demostración del ecosistema NEXUS.',
    body: `
      <section class="hero"><span class="badge">DEMOSTRACIÓN INTERACTIVA</span><h1>Explora la interfaz NEXUS</h1><p>Las vistas mostradas a continuación son <strong>demostraciones visuales</strong>; no ejecutan Android virtual ni el launcher real en el navegador.</p></section>
      <div class="demo-tabs">
        <button class="demo-tab active" data-demo-target="launcher">Launcher</button>
        <button class="demo-tab" data-demo-target="desktop">Escritorio</button>
        <button class="demo-tab" data-demo-target="settings">Settings</button>
        <button class="demo-tab" data-demo-target="browser">Browser</button>
        <button class="demo-tab" data-demo-target="vm">Android virtual</button>
      </div>
      <div class="demo-stage">
        <div data-demo-panel="launcher">
          <h3>Demostración: NEXUS Launcher</h3>
          <p class="muted">Reloj minimalista, dock flotante y cuadrícula adaptable teléfono/tablet.</p>
          <div class="demo-grid"><div class="demo-app">Ajustes</div><div class="demo-app">Browser</div><div class="demo-app">Search</div><div class="demo-app">AI Core</div></div>
        </div>
        <div data-demo-panel="desktop" hidden>
          <h3>Demostración: NEXUS Desktop (Windows)</h3>
          <p class="muted">Panel de hardware, catálogo Android-x86 / Bliss OS y perfiles QEMU.</p>
          <pre class="code-box">CPU: x86_64 · VT-x/AMD-V: Verificar en host · Perfil recomendado: balanced</pre>
        </div>
        <div data-demo-panel="settings" hidden>
          <h3>Demostración: Centro de 12 categorías</h3>
          <p class="muted">Personalización, Pantalla, Aplicaciones, Rendimiento, Almacenamiento, Red, Privacidad, Seguridad, Actualizaciones, Integraciones, Dispositivo y Avanzadas.</p>
        </div>
        <div data-demo-panel="browser" hidden>
          <h3>Demostración: NEXUS Browser</h3>
          <p class="muted">Omnibox con HTTPS estricto, pestañas y consulta directa a NEXUS Search.</p>
          <pre class="code-box">https://anyelo888ra-ux.github.io/NEXUS-Launcher/</pre>
        </div>
        <div data-demo-panel="vm" hidden>
          <h3>Demostración: Android virtual (QEMU)</h3>
          <p class="muted">Solo Android 9 (x86/x86_64) y Android 10/11 (x86_64). Se ejecuta realmente desde NEXUS Desktop en Windows, no en esta web.</p>
        </div>
      </div>
    `
  },
  {
    route: '/downloads',
    title: 'Descargas oficiales — GitHub Releases',
    description: 'Descargas verificadas con SHA-256 obtenidas directamente desde GitHub Releases.',
    body: `
      <section class="hero"><span class="badge">API pública de GitHub Releases</span><h1>Descargas oficiales</h1><p id="releases-status">Consultando versiones publicadas en GitHub Releases…</p></section>
      <div id="releases-root" class="grid"></div>
      <div class="notice">Solo se muestran archivos realmente publicados en GitHub Releases. Verifica siempre el hash SHA-256 antes de instalar.</div>
    `
  },
  {
    route: '/install',
    title: 'Instalación y requisitos',
    description: 'Guía real para instalar NEXUS Launcher, NEXUS Desktop, Search, Browser y AI Core.',
    body: `
      <section class="hero"><span class="badge">Guía oficial</span><h1>Instalación y requisitos</h1><p>Instrucciones paso a paso para cada componente del ecosistema.</p></section>
      <div class="grid">
        <article class="card"><h3>1. APK Android</h3><p>Descarga desde Releases, verifica SHA-256, instala y activa como launcher predeterminado en NEXUS Settings.</p></article>
        <article class="card"><h3>2. NEXUS Desktop</h3><p>Windows 10/11 (64 bits), Node.js 20+ y QEMU instalado manualmente con VT-x/AMD-V activado.</p></article>
        <article class="card"><h3>3. NEXUS Search</h3><p>Python 3.11+ con SQLite FTS5. Sin dependencias externas obligatorias.</p></article>
        <article class="card"><h3>4. NEXUS AI Core</h3><p>Servidor Node.js 20+ con claves configuradas solo en variables de entorno del servidor.</p></article>
      </div>
      <h2 class="section-title">Requisitos mínimos vs recomendados</h2>
      <div class="table-wrap"><table><thead><tr><th>Componente</th><th>Mínimo</th><th>Recomendado</th></tr></thead><tbody>
        <tr><td>NEXUS Launcher</td><td>Android 8.0, 2 GB RAM</td><td>Android 12+, 4 GB RAM</td></tr>
        <tr><td>Android 9 VM (x86)</td><td>4 GB RAM host, 12 GB disco</td><td>6 GB RAM host, SSD</td></tr>
        <tr><td>Android 10/11 VM (x86_64)</td><td>6–8 GB RAM host, 24 GB disco</td><td>16 GB RAM host, VT-x/AMD-V</td></tr>
      </tbody></table></div>
    `
  },
  {
    route: '/docs',
    title: 'Documentación — NEXUS Ecosystem',
    description: 'Índice central de documentación técnica del ecosistema NEXUS.',
    body: `
      <section class="hero"><span class="badge">Referencia técnica</span><h1>Documentación</h1><p>Accede a todas las guías del repositorio oficial.</p></section>
      <div class="grid">
        <article class="card"><h3>Arquitectura</h3><p>Diseño modular de app/, desktop/, browser/, search-backend/, ai-core/, shared-api/ y website/.</p></article>
        <article class="card"><h3>Seguridad</h3><p>Límites de secretos, verificación SHA-256, herramientas con confirmación y permisos mínimos.</p></article>
        <article class="card"><h3>Compilación y Releases</h3><p>Workflows independientes de GitHub Actions para Android, Windows, Web y publicación unificada.</p></article>
      </div>
      <p><a class="btn btn-secondary" href="https://github.com/anyelo888ra-ux/NEXUS-Launcher/tree/main/docs" rel="noopener noreferrer">Abrir carpeta docs/ en GitHub</a></p>
    `
  },
  {
    route: '/changelog',
    title: 'Historial de cambios (Changelog)',
    description: 'Registro de versiones del ecosistema NEXUS.',
    body: `
      <section class="hero"><span class="badge">Versionado semántico</span><h1>Changelog</h1><p>Resumen de cambios recientes de NEXUS.</p></section>
      <article class="card"><h3>2.0.0 — Ecosistema unificado</h3><p>Web oficial estática para GitHub Pages, NEXUS AI Core sin claves en cliente, workflows independientes de Android/Desktop/Web/Release/Quality y documentación completa.</p></article>
      <article class="card"><h3>1.0.0 — NEXUS Launcher</h3><p>Launcher Android real con escritorio adaptable, dock, cajón, carpetas, widgets reales, Wallpaper Manager, NEXUS Apps y actualizador GitHub Releases.</p></article>
    `
  },
  {
    route: '/about',
    title: 'Acerca de NEXUS',
    description: 'Principios de diseño, transparencia y código abierto del ecosistema NEXUS.',
    body: `
      <section class="hero"><span class="badge">Open Source · MIT</span><h1>Acerca de NEXUS</h1><p>NEXUS busca construir una plataforma modular, ligera y transparente que evolucione desde un launcher Android hacia un ecosistema completo y el futuro NEXUS OS.</p></section>
      <div class="grid">
        <article class="card"><h3>Honestidad técnica</h3><p>Sin descargas falsas, sin modelos inventados y sin afirmar que se indexa toda Internet.</p></article>
        <article class="card"><h3>Seguridad por diseño</h3><p>Permisos mínimos, sin API keys en clientes ni instalaciones silenciosas.</p></article>
      </div>
    `
  }
];

function renderLayout(page) {
  const navHtml = NAV_ITEMS.map(([route, label]) => {
    const active = page.route === route ? 'active' : '';
    return `<a class="${active}" href="${href(route)}">${label}</a>`;
  }).join('');
  return `<!doctype html>
<html lang="es" data-theme="dark">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>${page.title}</title>
  <meta name="description" content="${page.description}">
  <meta property="og:title" content="${page.title}">
  <meta property="og:description" content="${page.description}">
  <meta property="og:type" content="website">
  <link rel="stylesheet" href="${asset('styles.css')}">
  <script src="${asset('app.js')}" defer></script>
</head>
<body>
  <header class="site-header">
    <div class="nav-wrap">
      <a class="brand" href="${href('/')}"><span class="brand-dot">N</span>NEXUS</a>
      <nav class="nav-links" aria-label="Navegación principal">${navHtml}</nav>
      <button id="theme-toggle" class="theme-btn" type="button">Modo claro</button>
    </div>
  </header>
  <main>${page.body}</main>
  <footer class="site-footer">
    <div class="footer-inner">
      <div><strong>NEXUS Ecosystem</strong> · Licencia MIT</div>
      <div>
        <a href="${href('/changelog')}">Changelog</a> ·
        <a href="${href('/about')}">Acerca de</a> ·
        <a href="https://github.com/anyelo888ra-ux/NEXUS-Launcher" rel="noopener noreferrer">GitHub oficial</a>
      </div>
    </div>
  </footer>
</body>
</html>
`;
}

function main() {
  fs.rmSync(OUT, { recursive: true, force: true });
  fs.mkdirSync(path.join(OUT, 'assets'), { recursive: true });
  fs.copyFileSync(path.join(ROOT, 'assets', 'styles.css'), path.join(OUT, 'assets', 'styles.css'));
  fs.copyFileSync(path.join(ROOT, 'assets', 'app.js'), path.join(OUT, 'assets', 'app.js'));
  fs.writeFileSync(path.join(OUT, '.nojekyll'), '');

  for (const page of PAGES) {
    const outFile = page.route === '/'
      ? path.join(OUT, 'index.html')
      : path.join(OUT, page.route.slice(1), 'index.html');
    fs.mkdirSync(path.dirname(outFile), { recursive: true });
    fs.writeFileSync(outFile, renderLayout(page), 'utf8');
  }

  const notFound = renderLayout({
    route: '/404',
    title: 'Página no encontrada — NEXUS',
    description: 'La ruta solicitada no existe.',
    body: `<section class="hero"><h1>404 · Ruta no encontrada</h1><p>El contenido que buscas no existe o fue movido.</p><a class="btn btn-primary" href="${href('/')}">Volver al inicio</a></section>`
  });
  fs.writeFileSync(path.join(OUT, '404.html'), notFound, 'utf8');

  const urls = PAGES.map((p) => `  <url><loc>${SITE_URL}${p.route === '/' ? '/' : `${p.route}/`}</loc></url>`).join('\n');
  fs.writeFileSync(
    path.join(OUT, 'sitemap.xml'),
    `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}\n</urlset>\n`,
    'utf8'
  );
  fs.writeFileSync(path.join(OUT, 'robots.txt'), `User-agent: *\nAllow: /\nSitemap: ${SITE_URL}/sitemap.xml\n`, 'utf8');
  console.log(`NEXUS Website generado en website/out (${PAGES.length} rutas + 404.html + sitemap.xml).`);
}

main();
