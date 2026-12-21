'use strict';

(function () {
  const THEME_KEY = 'nexus-web-theme';

  function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    const btn = document.getElementById('theme-toggle');
    if (btn) btn.textContent = theme === 'light' ? 'Modo oscuro' : 'Modo claro';
  }

  const saved = localStorage.getItem(THEME_KEY);
  const initial = saved === 'light' || saved === 'dark' ? saved : 'dark';
  applyTheme(initial);

  document.addEventListener('DOMContentLoaded', () => {
    const btn = document.getElementById('theme-toggle');
    if (btn) {
      btn.addEventListener('click', () => {
        const next = document.documentElement.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
        localStorage.setItem(THEME_KEY, next);
        applyTheme(next);
      });
    }

    initPreviewTabs();
    if (document.getElementById('releases-root')) {
      loadGitHubReleases();
    }
  });

  function initPreviewTabs() {
    const tabs = document.querySelectorAll('[data-demo-target]');
    const panels = document.querySelectorAll('[data-demo-panel]');
    if (!tabs.length) return;
    tabs.forEach((tab) => {
      tab.addEventListener('click', () => {
        const target = tab.getAttribute('data-demo-target');
        tabs.forEach((t) => t.classList.toggle('active', t === tab));
        panels.forEach((p) => {
          p.hidden = p.getAttribute('data-demo-panel') !== target;
        });
      });
    });
  }

  function createEl(tag, className, text) {
    const el = document.createElement(tag);
    if (className) el.className = className;
    if (text !== undefined && text !== null) el.textContent = String(text);
    return el;
  }

  function extractSha256(body) {
    const m = String(body || '').match(/\b([a-fA-F0-9]{64})\b/);
    return m ? m[1].toLowerCase() : null;
  }

  function formatBytes(bytes) {
    const n = Number(bytes || 0);
    if (n <= 0) return '—';
    const mb = n / (1024 * 1024);
    return `${mb.toFixed(1)} MB`;
  }

  function isTrustedReleaseUrl(raw) {
    try {
      const u = new URL(raw);
      return u.protocol === 'https:' && (u.hostname === 'github.com' || u.hostname.endsWith('.githubusercontent.com'));
    } catch {
      return false;
    }
  }

  async function loadGitHubReleases() {
    const root = document.getElementById('releases-root');
    const status = document.getElementById('releases-status');
    if (!root || !status) return;

    try {
      const res = await fetch('https://api.github.com/repos/anyelo888ra-ux/NEXUS-Launcher/releases?per_page=10', {
        headers: { Accept: 'application/vnd.github+json' }
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const releases = await res.json();
      const published = Array.isArray(releases) ? releases.filter((r) => r && !r.draft) : [];

      if (published.length === 0) {
        status.textContent = 'Todavía no hay releases publicadas en GitHub Releases. No se muestran descargas ficticias.';
        return;
      }

      const stable = published.find((r) => !r.prerelease) || published[0];
      status.textContent = `Última versión detectada en GitHub Releases: ${stable.tag_name}`;

      root.innerHTML = '';
      for (const rel of published) {
        const card = createEl('article', 'card');
        const heading = createEl('h3', '', `${rel.name || rel.tag_name} (${rel.tag_name})`);
        const date = rel.published_at ? String(rel.published_at).slice(0, 10) : 'Sin fecha';
        const meta = createEl('p', 'muted', `Publicado: ${date} · Canal: ${rel.prerelease ? 'Beta / Prerelease' : 'Stable'}`);
        const notes = createEl('p', '', String(rel.body || 'Sin notas de versión publicadas.').slice(0, 320));
        card.append(heading, meta, notes);

        const releaseSha = extractSha256(rel.body);
        const assets = Array.isArray(rel.assets) ? rel.assets : [];
        if (assets.length > 0) {
          const list = createEl('div', 'actions');
          for (const asset of assets) {
            if (!isTrustedReleaseUrl(asset.browser_download_url)) continue;
            const link = createEl('a', 'btn btn-primary', `${asset.name} (${formatBytes(asset.size)})`);
            link.href = asset.browser_download_url;
            link.rel = 'noopener noreferrer';
            list.appendChild(link);
          }
          card.appendChild(list);
          if (releaseSha) {
            card.appendChild(createEl('p', 'code-box', `SHA-256: ${releaseSha}`));
          }
        } else {
          card.appendChild(createEl('p', 'muted', 'Esta versión aún no tiene binarios adjuntos.'));
        }

        if (isTrustedReleaseUrl(rel.html_url)) {
          const gh = createEl('a', 'btn btn-secondary', 'Ver en GitHub Releases');
          gh.href = rel.html_url;
          gh.rel = 'noopener noreferrer';
          gh.style.marginTop = '12px';
          card.appendChild(gh);
        }
        root.appendChild(card);
      }
    } catch {
      status.textContent = 'No se pudo consultar GitHub Releases en este momento. Abre directamente github.com/anyelo888ra-ux/NEXUS-Launcher/releases.';
    }
  }
})();
