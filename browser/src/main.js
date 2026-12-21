'use strict';

const { app, BrowserWindow, ipcMain, session } = require('electron');
const path = require('node:path');
const { BrowserStore } = require('./core/browserStore');
const { resolveOmniboxInput } = require('./core/urlUtils');

let mainWindow = null;
let store = null;

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1320,
    height: 860,
    minWidth: 900,
    minHeight: 600,
    backgroundColor: '#090D16',
    title: 'NEXUS Browser',
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      webviewTag: true,
      sandbox: true
    }
  });
  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

function setupPrivacyAndPermissions() {
  const ses = session.defaultSession;

  ses.setPermissionRequestHandler((webContents, permission, callback, details) => {
    try {
      const origin = new URL(details.requestingUrl || webContents.getURL()).origin;
      const decision = store.checkPermission(origin, permission);
      if (decision === 'allow') callback(true);
      else callback(false); // Política segura por defecto hasta que el usuario autorice en el panel
    } catch {
      callback(false);
    }
  });

  ses.on('will-download', (_, item) => {
    const entry = {
      id: `dl-${Date.now()}`,
      fileName: item.getFilename(),
      url: item.getURL(),
      totalBytes: item.getTotalBytes(),
      receivedBytes: 0,
      state: 'progressing',
      startedAt: new Date().toISOString()
    };
    store.state.downloads.push(entry);
    store.save();

    item.on('updated', () => {
      entry.receivedBytes = item.getReceivedBytes();
      entry.state = item.isPaused() ? 'paused' : 'progressing';
      mainWindow?.webContents.send('browser:downloads-updated', store.state.downloads);
    });
    item.once('done', (_, state) => {
      entry.state = state;
      entry.receivedBytes = item.getReceivedBytes();
      store.save();
      mainWindow?.webContents.send('browser:downloads-updated', store.state.downloads);
    });
  });

  ses.webRequest.onBeforeSendHeaders((details, callback) => {
    if (store.state.settings.sendDoNotTrack) {
      details.requestHeaders.DNT = '1';
    }
    if (store.state.settings.blockThirdPartyCookies && details.resourceType !== 'mainFrame') {
      try {
        const ref = details.referrer ? new URL(details.referrer).hostname : '';
        const reqHost = new URL(details.url).hostname;
        if (ref && ref !== reqHost) delete details.requestHeaders.Cookie;
      } catch {
        // Ignorar errores de parseo de cabecera
      }
    }
    callback({ requestHeaders: details.requestHeaders });
  });
}

function registerIpc() {
  ipcMain.handle('browser:get-state', () => store.state);
  ipcMain.handle('browser:resolve-input', (_, raw) => {
    const engine = store.getActiveSearchEngine();
    return resolveOmniboxInput(raw, {
      searchEngineUrl: engine.queryUrl,
      httpsOnly: store.state.settings.httpsOnly
    });
  });
  ipcMain.handle('browser:save-settings', (_, patch) => {
    store.state.settings = { ...store.state.settings, ...patch };
    store.save();
    return store.state.settings;
  });
  ipcMain.handle('browser:toggle-bookmark', (_, title, url) => {
    if (store.state.bookmarks.some((b) => b.url === url)) store.removeBookmark(url);
    else store.addBookmark(title, url);
    return store.state.bookmarks;
  });
  ipcMain.handle('browser:record-history', (_, title, url) => {
    store.recordHistory(title, url);
    return store.state.history;
  });
  ipcMain.handle('browser:clear-history', () => {
    store.clearHistory();
    return [];
  });
  ipcMain.handle('browser:clear-cookies', async () => {
    await session.defaultSession.clearStorageData({ storages: ['cookies'] });
    return true;
  });
  ipcMain.handle('browser:set-permission', (_, origin, perm, decision) => {
    store.setPermission(origin, perm, decision);
    return store.state.permissions;
  });
  ipcMain.handle('browser:save-session', (_, tabs) => {
    store.saveSession(tabs);
    return true;
  });
}

app.whenReady().then(() => {
  store = new BrowserStore(path.join(app.getPath('userData'), 'nexus-browser'));
  setupPrivacyAndPermissions();
  registerIpc();
  createWindow();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
