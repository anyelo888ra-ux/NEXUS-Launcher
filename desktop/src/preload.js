'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('nexusDesktop', {
  // Controles de ventana personalizados
  winMinimize: () => ipcRenderer.invoke('nexus:win-minimize'),
  winMaximizeToggle: () => ipcRenderer.invoke('nexus:win-maximize-toggle'),
  winIsMaximized: () => ipcRenderer.invoke('nexus:win-is-maximized'),
  winClose: () => ipcRenderer.invoke('nexus:win-close'),
  onMaximizedChanged: (cb) => ipcRenderer.on('nexus:win-maximized-changed', (_, isMax) => cb(isMax)),

  // Estado y preferencias
  getInitialState: () => ipcRenderer.invoke('nexus:get-initial-state'),
  refreshHardware: () => ipcRenderer.invoke('nexus:refresh-hardware'),
  saveSettings: (patch) => ipcRenderer.invoke('nexus:save-settings', patch),

  // Oracle VirtualBox & VMware
  vboxFetchLatest: () => ipcRenderer.invoke('nexus:vbox-fetch-latest'),
  vboxDownload: (payload) => ipcRenderer.invoke('nexus:vbox-download', payload),
  vboxLaunchInstaller: (installerPath) => ipcRenderer.invoke('nexus:vbox-launch-installer', installerPath),
  vboxInstallExtPack: (payload) => ipcRenderer.invoke('nexus:vbox-install-extpack', payload),
  vboxOpenGui: () => ipcRenderer.invoke('nexus:vbox-open-gui'),
  vmwareOpenGui: () => ipcRenderer.invoke('nexus:vmware-open-gui'),

  // VMs (VMware / VirtualBox)
  createVm: (payload) => ipcRenderer.invoke('nexus:create-vm', payload),
  updateVm: (vmId, patch) => ipcRenderer.invoke('nexus:update-vm', vmId, patch),
  startVm: (vmId, options) => ipcRenderer.invoke('nexus:start-vm', vmId, options),
  pauseVm: (vmId) => ipcRenderer.invoke('nexus:pause-vm', vmId),
  resumeVm: (vmId) => ipcRenderer.invoke('nexus:resume-vm', vmId),
  resetVm: (vmId) => ipcRenderer.invoke('nexus:reset-vm', vmId),
  stopVm: (vmId, options) => ipcRenderer.invoke('nexus:stop-vm', vmId, options),
  deleteVm: (vmId, opts) => ipcRenderer.invoke('nexus:delete-vm', vmId, opts),
  vmOpenGui: (vmId) => ipcRenderer.invoke('nexus:vm-open-gui', vmId),
  vmGetGuestIp: (vmId) => ipcRenderer.invoke('nexus:vm-guest-ip', vmId),

  // Snapshots (VMware / VirtualBox)
  vboxListSnapshots: (vmId) => ipcRenderer.invoke('nexus:vbox-snapshots-list', vmId),
  vboxTakeSnapshot: (payload) => ipcRenderer.invoke('nexus:vbox-snapshot-take', payload),
  vboxRestoreSnapshot: (payload) => ipcRenderer.invoke('nexus:vbox-snapshot-restore', payload),
  vboxDeleteSnapshot: (payload) => ipcRenderer.invoke('nexus:vbox-snapshot-delete', payload),

  // Archivos, descargas y ADB
  pickIso: () => ipcRenderer.invoke('nexus:pick-iso'),
  pickApk: () => ipcRenderer.invoke('nexus:pick-apk'),
  verifyIso: (filePath, expected, algo) => ipcRenderer.invoke('nexus:verify-iso', filePath, expected, algo),
  downloadImage: (payload) => ipcRenderer.invoke('nexus:download-image', payload),
  fetchNexusApkInfo: (channel) => ipcRenderer.invoke('nexus:fetch-nexus-apk-info', channel),
  downloadNexusApk: (payload) => ipcRenderer.invoke('nexus:download-nexus-apk', payload),
  listAdbDevices: () => ipcRenderer.invoke('nexus:list-adb-devices'),
  adbInstallApk: (payload) => ipcRenderer.invoke('nexus:adb-install-apk', payload),
  adbQuickAction: (payload) => ipcRenderer.invoke('nexus:adb-quick-action', payload),
  provisionNexus: (payload) => ipcRenderer.invoke('nexus:provision-nexus', payload),
  restoreStockLauncher: (payload) => ipcRenderer.invoke('nexus:restore-stock-launcher', payload),
  installBootAnimation: (payload) => ipcRenderer.invoke('nexus:install-bootanimation', payload),
  restoreBootAnimation: (payload) => ipcRenderer.invoke('nexus:restore-bootanimation', payload),
  onProvisionStep: (cb) => ipcRenderer.on('nexus:provision-step', (_, data) => cb(data)),
  cancelDownload: (id) => ipcRenderer.invoke('nexus:cancel-download', id),
  onDownloadProgress: (cb) => ipcRenderer.on('nexus:download-progress', (_, data) => cb(data)),

  // Utilidades y sistema
  checkUpdates: (channel) => ipcRenderer.invoke('nexus:check-updates', channel),
  openExternal: (url) => ipcRenderer.invoke('nexus:open-external', url),
  openFolder: (subPath) => ipcRenderer.invoke('nexus:open-folder', subPath),
  exportDiagnostics: () => ipcRenderer.invoke('nexus:export-diagnostics'),
  clearLogs: () => ipcRenderer.invoke('nexus:clear-logs'),
  getStorage: () => ipcRenderer.invoke('nexus:get-storage'),
  getLogs: () => ipcRenderer.invoke('nexus:get-logs')
});
