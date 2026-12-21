let browserState = null;
let tabs = [];
let activeTabId = null;

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function createTab(url = 'nexus://newtab', title = 'Nueva pestaña') {
  const id = `tab-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`;
  tabs.push({ id, url, title });
  activeTabId = id;
  saveSession();
  render();
}

function activeTab() {
  return tabs.find((t) => t.id === activeTabId) || tabs[0];
}

function saveSession() {
  if (browserState?.settings?.restoreSession) {
    window.nexusBrowser.saveSession(tabs);
  }
}

function showBanner(msg) {
  const el = document.getElementById('securityBanner');
  if (!msg) { el.classList.add('hidden'); return; }
  el.textContent = msg;
  el.classList.remove('hidden');
}

async function navigate(rawInput) {
  const res = await window.nexusBrowser.resolveInput(rawInput);
  if (res.type === 'blocked') { showBanner(res.warning); return; }
  showBanner(res.warning);
  const tab = activeTab();
  if (!tab) return;
  tab.url = res.url;
  tab.title = res.type === 'newtab' ? 'Nueva pestaña' : res.url;
  saveSession();
  render();
}

function render() {
  document.body.classList.toggle('light', browserState.settings.theme === 'light');
  const tabBar = document.getElementById('tabBar');
  tabBar.innerHTML = tabs.map((t) => `
    <div class="tab ${t.id === activeTabId ? 'active' : ''}" data-select="${t.id}">
      <span>${esc(t.title).slice(0, 24)}</span>
      <span data-close="${t.id}">×</span>
    </div>`).join('') + `<button class="tab" id="btnNewTab">+</button>`;
  tabBar.querySelectorAll('[data-select]').forEach((el) => el.onclick = (e) => {
    if (e.target.dataset.close) return;
    activeTabId = el.dataset.select;
    render();
  });
  tabBar.querySelectorAll('[data-close]').forEach((el) => el.onclick = () => {
    if (tabs.length === 1) return;
    tabs = tabs.filter((t) => t.id !== el.dataset.close);
    if (activeTabId === el.dataset.close) activeTabId = tabs[0].id;
    saveSession();
    render();
  });
  document.getElementById('btnNewTab').onclick = () => createTab();

  const cur = activeTab();
  document.getElementById('omnibox').value = cur.url === 'nexus://newtab' ? '' : cur.url;
  const isBm = browserState.bookmarks.some((b) => b.url === cur.url);
  document.getElementById('btnBookmark').textContent = isBm ? '★' : '☆';

  document.getElementById('bookmarkBar').innerHTML = browserState.bookmarks.map((b) =>
    `<button data-bm="${esc(b.url)}">${esc(b.title)}</button>`
  ).join('');
  document.querySelectorAll('[data-bm]').forEach((b) => b.onclick = () => navigate(b.dataset.bm));

  const vp = document.getElementById('viewport');
  if (cur.url === 'nexus://newtab') {
    const engine = browserState.searchEngines.find((e) => e.id === browserState.settings.defaultSearchEngineId) || browserState.searchEngines[0];
    vp.innerHTML = `
      <div class="newtab">
        <h1>NEXUS Browser</h1>
        <p>Motor activo: <strong>${esc(engine.name)}</strong> · HTTPS-only ${browserState.settings.httpsOnly ? 'activo' : 'desactivado'}</p>
        <form id="ntForm"><input id="ntInput" placeholder="Buscar en ${esc(engine.name)}…" style="width:100%;max-width:520px;padding:14px 18px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--fg);margin-top:16px;" /></form>
        <div class="shortcuts">${browserState.bookmarks.map((b) => `<button class="shortcut" data-sc="${esc(b.url)}"><strong>${esc(b.title)}</strong></button>`).join('')}</div>
      </div>`;
    document.getElementById('ntForm').onsubmit = (e) => { e.preventDefault(); navigate(document.getElementById('ntInput').value); };
    vp.querySelectorAll('[data-sc]').forEach((b) => b.onclick = () => navigate(b.dataset.sc));
  } else {
    vp.innerHTML = `<webview id="wv" src="${esc(cur.url)}" allowpopups="false"></webview>`;
    const wv = document.getElementById('wv');
    wv.addEventListener('did-finish-load', () => {
      wv.setZoomFactor(browserState.settings.zoomFactor || 1.0);
    });
    wv.addEventListener('page-title-updated', async (ev) => {
      cur.title = ev.title || cur.url;
      cur.url = wv.getURL();
      browserState.history = await window.nexusBrowser.recordHistory(cur.title, cur.url);
      saveSession();
      renderTabLabelsOnly();
    });
  }
}

function renderTabLabelsOnly() {
  const cur = activeTab();
  const activeEl = document.querySelector(`.tab[data-select="${cur.id}"] span`);
  if (activeEl) activeEl.textContent = cur.title.slice(0, 24);
}

function togglePanel() {
  const p = document.getElementById('sidePanel');
  p.classList.toggle('hidden');
  if (p.classList.contains('hidden')) return;
  p.innerHTML = `
    <h3>Privacidad y motor</h3>
    <div class="panel-item"><label><input type="checkbox" id="optHttps" ${browserState.settings.httpsOnly ? 'checked' : ''}/> Solo HTTPS</label></div>
    <div class="panel-item"><label><input type="checkbox" id="optCookies" ${browserState.settings.blockThirdPartyCookies ? 'checked' : ''}/> Bloquear cookies de terceros</label></div>
    <div class="panel-item">Motor: <select id="optEngine">${browserState.searchEngines.map((e) => `<option value="${esc(e.id)}" ${e.id === browserState.settings.defaultSearchEngineId ? 'selected' : ''}>${esc(e.name)}</option>`).join('')}</select></div>
    <div class="panel-item"><button id="btnClearCookies">Limpiar cookies</button> <button id="btnClearHist">Limpiar historial</button></div>
    <div class="panel-item"><button id="btnTheme">Cambiar modo oscuro/claro</button></div>
    <h3>Descargas (${browserState.downloads.length})</h3>
    ${browserState.downloads.slice(-8).reverse().map((d) => `<div class="panel-item">${esc(d.fileName)} · ${esc(d.state)}</div>`).join('') || '<div class="panel-item">Sin descargas.</div>'}
    <h3>Historial reciente</h3>
    ${browserState.history.slice(-10).reverse().map((h) => `<div class="panel-item"><a href="#" data-hist="${esc(h.url)}" style="color:var(--accent)">${esc(h.title)}</a></div>`).join('') || '<div class="panel-item">Sin historial.</div>'}`;
  document.getElementById('optHttps').onchange = async (e) => { browserState.settings = await window.nexusBrowser.saveSettings({ httpsOnly: e.target.checked }); };
  document.getElementById('optCookies').onchange = async (e) => { browserState.settings = await window.nexusBrowser.saveSettings({ blockThirdPartyCookies: e.target.checked }); };
  document.getElementById('optEngine').onchange = async (e) => { browserState.settings = await window.nexusBrowser.saveSettings({ defaultSearchEngineId: e.target.value }); render(); };
  document.getElementById('btnClearCookies').onclick = () => window.nexusBrowser.clearCookies();
  document.getElementById('btnClearHist').onclick = async () => { browserState.history = await window.nexusBrowser.clearHistory(); togglePanel(); togglePanel(); };
  document.getElementById('btnTheme').onclick = async () => {
    const next = browserState.settings.theme === 'dark' ? 'light' : 'dark';
    browserState.settings = await window.nexusBrowser.saveSettings({ theme: next });
    render();
  };
  p.querySelectorAll('[data-hist]').forEach((a) => a.onclick = (e) => { e.preventDefault(); navigate(a.dataset.hist); });
}

document.getElementById('omniForm').onsubmit = (e) => { e.preventDefault(); navigate(document.getElementById('omnibox').value); };
document.getElementById('btnBack').onclick = () => document.getElementById('wv')?.goBack?.();
document.getElementById('btnFwd').onclick = () => document.getElementById('wv')?.goForward?.();
document.getElementById('btnReload').onclick = () => document.getElementById('wv')?.reload?.();
document.getElementById('btnBookmark').onclick = async () => {
  const cur = activeTab();
  browserState.bookmarks = await window.nexusBrowser.toggleBookmark(cur.title, cur.url);
  render();
};
document.getElementById('btnZoomIn').onclick = async () => {
  const z = Math.min(2.0, (browserState.settings.zoomFactor || 1.0) + 0.1);
  browserState.settings = await window.nexusBrowser.saveSettings({ zoomFactor: z });
  document.getElementById('wv')?.setZoomFactor?.(z);
};
document.getElementById('btnZoomOut').onclick = async () => {
  const z = Math.max(0.5, (browserState.settings.zoomFactor || 1.0) - 0.1);
  browserState.settings = await window.nexusBrowser.saveSettings({ zoomFactor: z });
  document.getElementById('wv')?.setZoomFactor?.(z);
};
document.getElementById('btnPanel').onclick = togglePanel;

window.addEventListener('keydown', (e) => {
  if (!e.ctrlKey) return;
  if (e.key.toLowerCase() === 't') { e.preventDefault(); createTab(); }
  if (e.key.toLowerCase() === 'l') { e.preventDefault(); document.getElementById('omnibox').select(); }
  if (e.key.toLowerCase() === 'r') { e.preventDefault(); document.getElementById('wv')?.reload?.(); }
  if (e.key.toLowerCase() === 'w' && tabs.length > 1) {
    e.preventDefault();
    tabs = tabs.filter((t) => t.id !== activeTabId);
    activeTabId = tabs[0].id;
    render();
  }
});

(async () => {
  browserState = await window.nexusBrowser.getState();
  tabs = (browserState.settings.restoreSession && browserState.lastSessionTabs.length)
    ? browserState.lastSessionTabs.map((t, i) => ({ id: `tab-init-${i}`, title: t.title, url: t.url }))
    : [{ id: 'tab-init-0', title: 'Nueva pestaña', url: 'nexus://newtab' }];
  activeTabId = tabs[0].id;
  window.nexusBrowser.onDownloadsUpdated((list) => { browserState.downloads = list; });
  render();
})();
