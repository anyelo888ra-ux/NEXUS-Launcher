'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('nexusDesktop', {
  getInitialState: () => ipcRenderer.invoke('nexus:get-initial-state'),
  saveSettings: (patch) => ipcRenderer.invoke('nexus:save-settings', patch),
  createVm: (payload) => ipcRenderer.invoke('nexus:create-vm', payload),
  updateVm: (vmId, patch) => ipcRenderer.invoke('nexus:update-vm', vmId, patch),
  startVm: (vmId, options) => ipcRenderer.invoke('nexus:start-vm', vmId, options),
  stopVm: (vmId) => ipcRenderer.invoke('nexus:stop-vm', vmId),
  deleteVm: (vmId, opts) => ipcRenderer.invoke('nexus:delete-vm', vmId, opts),
  pickIso: () => ipcRenderer.invoke('nexus:pick-iso'),
  verifyIso: (filePath, expected, algo) => ipcRenderer.invoke('nexus:verify-iso', filePath, expected, algo),
  downloadImage: (payload) => ipcRenderer.invoke('nexus:download-image', payload),
  cancelDownload: (id) => ipcRenderer.invoke('nexus:cancel-download', id),
  onDownloadProgress: (cb) => ipcRenderer.on('nexus:download-progress', (_, data) => cb(data)),
  checkUpdates: (channel) => ipcRenderer.invoke('nexus:check-updates', channel),
  openExternal: (url) => ipcRenderer.invoke('nexus:open-external', url),
  getStorage: () => ipcRenderer.invoke('nexus:get-storage'),
  getLogs: () => ipcRenderer.invoke('nexus:get-logs')
});
