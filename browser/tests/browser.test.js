'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { resolveOmniboxInput, DEFAULT_SEARCH_ENGINES } = require('../src/core/urlUtils');
const { BrowserStore } = require('../src/core/browserStore');

test('resolveOmniboxInput resolves URLs, queries, HTTPS upgrades and blocks unsafe schemes', () => {
  const search = resolveOmniboxInput('android x86 qemu', {
    searchEngineUrl: DEFAULT_SEARCH_ENGINES[0].queryUrl
  });
  assert.equal(search.type, 'search');
  assert.ok(search.url.includes('android%20x86%20qemu'));

  const upgraded = resolveOmniboxInput('http://example.org', { httpsOnly: true });
  assert.equal(upgraded.type, 'url');
  assert.equal(upgraded.url, 'https://example.org');
  assert.ok(upgraded.warning);

  const local = resolveOmniboxInput('http://127.0.0.1:8787/', { httpsOnly: true });
  assert.equal(local.url, 'http://127.0.0.1:8787/');

  const blocked = resolveOmniboxInput('javascript:alert(1)');
  assert.equal(blocked.type, 'blocked');
});

test('BrowserStore persists bookmarks, history, permissions, and session restoration', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-browser-'));
  try {
    const store = new BrowserStore(dir);
    assert.equal(store.addBookmark('QEMU', 'https://www.qemu.org/'), true);
    assert.equal(store.addBookmark('QEMU dup', 'https://www.qemu.org/'), false);
    store.recordHistory('QEMU Docs', 'https://www.qemu.org/documentation/');
    store.setPermission('https://example.org', 'camera', 'deny');
    store.saveSession([{ title: 'QEMU', url: 'https://www.qemu.org/' }]);

    const reloaded = new BrowserStore(dir);
    assert.ok(reloaded.state.bookmarks.some((b) => b.url === 'https://www.qemu.org/'));
    assert.equal(reloaded.state.history.length, 1);
    assert.equal(reloaded.checkPermission('https://example.org', 'camera'), 'deny');
    assert.equal(reloaded.state.lastSessionTabs[0].url, 'https://www.qemu.org/');
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});
