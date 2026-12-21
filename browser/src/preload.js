'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('nexusBrowser', {
  getState: () => ipcRenderer.invoke('browser:get-state'),
  resolveInput: (raw) => ipcRenderer.invoke('browser:resolve-input', raw),
  saveSettings: (patch) => ipcRenderer.invoke('browser:save-settings', patch),
  toggleBookmark: (title, url) => ipcRenderer.invoke('browser:toggle-bookmark', title, url),
  recordHistory: (title, url) => ipcRenderer.invoke('browser:record-history', title, url),
  clearHistory: () => ipcRenderer.invoke('browser:clear-history'),
  clearCookies: () => ipcRenderer.invoke('browser:clear-cookies'),
  setPermission: (origin, perm, decision) => ipcRenderer.invoke('browser:set-permission', origin, perm, decision),
  saveSession: (tabs) => ipcRenderer.invoke('browser:save-session', tabs),
  onDownloadsUpdated: (cb) => ipcRenderer.on('browser:downloads-updated', (_, list) => cb(list))
});
