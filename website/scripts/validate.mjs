import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const OUT = path.resolve(__dirname, '..', 'out');
const BASE_PATH = String(process.env.NEXUS_BASE_PATH || '').replace(/\/+$/, '');
const REQUIRED_ROUTES = [
  '/', '/launcher', '/desktop', '/browser', '/search', '/ai',
  '/os', '/preview', '/downloads', '/install', '/docs', '/changelog', '/about'
];

const errors = [];

function checkExists(rel, label) {
  const full = path.join(OUT, rel);
  if (!fs.existsSync(full)) errors.push(`Falta ${label}: ${rel}`);
  return full;
}

checkExists('404.html', 'página 404');
checkExists('sitemap.xml', 'sitemap');
checkExists('robots.txt', 'robots.txt');
checkExists('.nojekyll', 'marcador .nojekyll');
checkExists('assets/styles.css', 'hoja de estilos');
checkExists('assets/app.js', 'script cliente');

const secretPatterns = [/AIza[0-9A-Za-z\-_]{20,}/, /sk-[0-9A-Za-z]{20,}/, /ghp_[0-9A-Za-z]{20,}/];

for (const route of REQUIRED_ROUTES) {
  const fileRel = route === '/' ? 'index.html' : path.join(route.slice(1), 'index.html');
  const full = checkExists(fileRel, `ruta ${route}`);
  if (!fs.existsSync(full)) continue;
  const html = fs.readFileSync(full, 'utf8');
  if (!html.includes('<title>') || !html.includes('name="description"')) {
    errors.push(`Faltan metadatos SEO en ${route}`);
  }
  for (const pat of secretPatterns) {
    if (pat.test(html)) errors.push(`Posible secreto detectado en ${route}`);
  }
  const hrefMatches = [...html.matchAll(/href="([^"]+)"/g)].map((m) => m[1]);
  for (const rawHref of hrefMatches) {
    if (/^https?:\/\//i.test(rawHref) || rawHref.startsWith('#')) continue;
    let rel = rawHref;
    if (BASE_PATH && rel.startsWith(BASE_PATH)) rel = rel.slice(BASE_PATH.length);
    if (!rel.startsWith('/')) continue;
    const cleanRel = rel.replace(/^\/+/, '').replace(/\/+$/, '');
    const target = cleanRel === ''
      ? path.join(OUT, 'index.html')
      : (path.extname(cleanRel) ? path.join(OUT, cleanRel) : path.join(OUT, cleanRel, 'index.html'));
    if (!fs.existsSync(target)) {
      errors.push(`Enlace interno roto en ${route}: ${rawHref}`);
    }
  }
}

const appJs = path.join(OUT, 'assets/app.js');
if (fs.existsSync(appJs)) {
  const content = fs.readFileSync(appJs, 'utf8');
  for (const pat of secretPatterns) {
    if (pat.test(content)) errors.push('Posible secreto detectado en assets/app.js');
  }
}

if (errors.length > 0) {
  console.error('Validación de website falló:\n' + errors.map((e) => ` - ${e}`).join('\n'));
  process.exit(1);
}

console.log(`NEXUS Website validado correctamente: ${REQUIRED_ROUTES.length} rutas, enlaces, SEO, assets y 0 secretos.`);
