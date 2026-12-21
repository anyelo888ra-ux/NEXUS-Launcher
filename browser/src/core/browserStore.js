'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { DEFAULT_SEARCH_ENGINES } = require('./urlUtils');

const DEFAULT_BROWSER_STATE = {
  settings: {
    theme: 'dark',
    homeUrl: 'nexus://newtab',
    defaultSearchEngineId: 'nexus_search',
    httpsOnly: true,
    blockThirdPartyCookies: true,
    sendDoNotTrack: true,
    restoreSession: true,
    zoomFactor: 1.0
  },
  searchEngines: DEFAULT_SEARCH_ENGINES,
  bookmarks: [
    { id: 'bm-nexus', title: 'NEXUS Search', url: 'http://127.0.0.1:8787/' },
    { id: 'bm-gh', title: 'NEXUS GitHub', url: 'https://github.com/anyelo888ra-ux/NEXUS-Launcher' },
    { id: 'bm-ax86', title: 'Android-x86', url: 'https://www.android-x86.org/' }
  ],
  history: [],
  downloads: [],
  permissions: {}, // { origin: { camera: 'ask'|'allow'|'deny', microphone: ..., geolocation: ..., notifications: ... } }
  lastSessionTabs: [{ title: 'Nueva pestaña', url: 'nexus://newtab' }]
};

class BrowserStore {
  constructor(storageDir) {
    this.filePath = path.join(storageDir, 'nexus-browser-state.json');
    fs.mkdirSync(storageDir, { recursive: true });
    this.state = this._load();
  }

  _load() {
    if (!fs.existsSync(this.filePath)) return structuredClone(DEFAULT_BROWSER_STATE);
    try {
      const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
      return {
        settings: { ...DEFAULT_BROWSER_STATE.settings, ...(parsed.settings || {}) },
        searchEngines: Array.isArray(parsed.searchEngines) && parsed.searchEngines.length ? parsed.searchEngines : structuredClone(DEFAULT_SEARCH_ENGINES),
        bookmarks: Array.isArray(parsed.bookmarks) ? parsed.bookmarks : structuredClone(DEFAULT_BROWSER_STATE.bookmarks),
        history: Array.isArray(parsed.history) ? parsed.history.slice(-300) : [],
        downloads: Array.isArray(parsed.downloads) ? parsed.downloads.slice(-100) : [],
        permissions: parsed.permissions && typeof parsed.permissions === 'object' ? parsed.permissions : {},
        lastSessionTabs: Array.isArray(parsed.lastSessionTabs) && parsed.lastSessionTabs.length ? parsed.lastSessionTabs : [{ title: 'Nueva pestaña', url: 'nexus://newtab' }]
      };
    } catch {
      return structuredClone(DEFAULT_BROWSER_STATE);
    }
  }

  save() {
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  getActiveSearchEngine() {
    return this.state.searchEngines.find((e) => e.id === this.state.settings.defaultSearchEngineId)
      || this.state.searchEngines[0];
  }

  addBookmark(title, url) {
    if (this.state.bookmarks.some((b) => b.url === url)) return false;
    this.state.bookmarks.push({ id: `bm-${Date.now()}`, title: title || url, url });
    this.save();
    return true;
  }

  removeBookmark(url) {
    this.state.bookmarks = this.state.bookmarks.filter((b) => b.url !== url);
    this.save();
  }

  recordHistory(title, url) {
    if (!url || url === 'nexus://newtab') return;
    this.state.history.push({ title: title || url, url, visitedAt: new Date().toISOString() });
    if (this.state.history.length > 300) this.state.history = this.state.history.slice(-300);
    this.save();
  }

  clearHistory() {
    this.state.history = [];
    this.save();
  }

  setPermission(origin, permission, decision) {
    if (!['ask', 'allow', 'deny'].includes(decision)) return;
    if (!this.state.permissions[origin]) this.state.permissions[origin] = {};
    this.state.permissions[origin][permission] = decision;
    this.save();
  }

  checkPermission(origin, permission) {
    return this.state.permissions[origin]?.[permission] || 'ask';
  }

  saveSession(tabs) {
    this.state.lastSessionTabs = (tabs || []).slice(0, 20).map((t) => ({ title: t.title || 'Pestaña', url: t.url || 'nexus://newtab' }));
    this.save();
  }
}

module.exports = { BrowserStore, DEFAULT_BROWSER_STATE };
