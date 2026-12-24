'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('nexusDesktop', {
  getInitialState: () => ipcRenderer.invoke('nexus:get-initial-state'),
  saveSettings: (patch) => ipcRenderer.invoke('nexus:save-settings', patch),
  createVm: (payload) => ipcRenderer.invoke('nexus:create-vm', payload),
  updateVm: (vmId, patch) => ipcRenderer.invoke('nexus:update-vm', vmId, patch),
  startVm: (vmId, options) => ipcRenderer.invoke('nexus:start-vm', vmId, options),
  stopVm: (vmId, options) => ipcRenderer.invoke('nexus:stop-vm', vmId, options),
  deleteVm: (vmId, opts) => ipcRenderer.invoke('nexus:delete-vm', vmId, opts),
  pickIso: () => ipcRenderer.invoke('nexus:pick-iso'),
  pickApk: () => ipcRenderer.invoke('nexus:pick-apk'),
  verifyIso: (filePath, expected, algo) => ipcRenderer.invoke('nexus:verify-iso', filePath, expected, algo),
  downloadImage: (payload) => ipcRenderer.invoke('nexus:download-image', payload),
  fetchNexusApkInfo: (channel) => ipcRenderer.invoke('nexus:fetch-nexus-apk-info', channel),
  downloadNexusApk: (payload) => ipcRenderer.invoke('nexus:download-nexus-apk', payload),
  listAdbDevices: () => ipcRenderer.invoke('nexus:list-adb-devices'),
  provisionNexus: (payload) => ipcRenderer.invoke('nexus:provision-nexus', payload),
  restoreStockLauncher: (payload) => ipcRenderer.invoke('nexus:restore-stock-launcher', payload),
  onProvisionStep: (cb) => ipcRenderer.on('nexus:provision-step', (_, data) => cb(data)),
  cancelDownload: (id) => ipcRenderer.invoke('nexus:cancel-download', id),
  onDownloadProgress: (cb) => ipcRenderer.on('nexus:download-progress', (_, data) => cb(data)),
  checkUpdates: (channel) => ipcRenderer.invoke('nexus:check-updates', channel),
  openExternal: (url) => ipcRenderer.invoke('nexus:open-external', url),
  getStorage: () => ipcRenderer.invoke('nexus:get-storage'),
  getLogs: () => ipcRenderer.invoke('nexus:get-logs')
});
