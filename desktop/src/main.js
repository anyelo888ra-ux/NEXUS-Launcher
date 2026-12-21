'use strict';

const { app, BrowserWindow, ipcMain, dialog, shell } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const { detectHardware } = require('./core/hardware');
const { loadImageCatalog, getCompatibleImages, getSupportedMatrix } = require('./core/imageCatalog');
const { downloadFileWithProgress, verifyChecksum } = require('./core/downloader');
const { VM_PROFILES, createVmRecord, createVirtualDisk, QemuVmManager } = require('./core/vmEngine');
const { DesktopStore } = require('./core/store');
const { checkForUpdates } = require('./core/updater');

let mainWindow = null;
let store = null;
const vmManager = new QemuVmManager();
const activeDownloads = new Map();

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1240,
    height: 820,
    minWidth: 960,
    minHeight: 640,
    backgroundColor: '#090D16',
    title: 'NEXUS Desktop',
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });
  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

function registerIpc() {
  ipcMain.handle('nexus:get-initial-state', () => {
    const hardware = detectHardware({ targetDir: store.storageDir });
    const catalog = loadImageCatalog();
    return {
      version: app.getVersion(),
      hardware,
      catalogPolicy: catalog.policy,
      supportedMatrix: getSupportedMatrix(catalog),
      compatibleImages: getCompatibleImages(catalog, hardware),
      unsupportedCombinations: catalog.unsupportedCombinations || [],
      vmProfiles: VM_PROFILES,
      vms: store.state.vms.map((vm) => ({ ...vm, status: vmManager.isRunning(vm.id) ? 'running' : 'stopped' })),
      settings: store.state.settings,
      downloads: store.state.downloads,
      logs: store.state.logs,
      storage: store.getStorageSummary()
    };
  });

  ipcMain.handle('nexus:save-settings', (_, patch) => {
    store.state.settings = { ...store.state.settings, ...patch };
    store.save();
    store.log('info', 'Preferencias de NEXUS Desktop actualizadas');
    return store.state.settings;
  });

  ipcMain.handle('nexus:create-vm', async (_, payload) => {
    const vm = createVmRecord(payload, store.storageDir);
    if (payload.createDisk !== false) {
      await createVirtualDisk(vm.diskPath, vm.diskGb);
    }
    store.state.vms.push(vm);
    store.log('info', `Máquina virtual creada: ${vm.name}`, { version: vm.androidVersion, arch: vm.architecture });
    return vm;
  });

  ipcMain.handle('nexus:update-vm', (_, vmId, patch) => {
    const idx = store.state.vms.findIndex((v) => v.id === vmId);
    if (idx < 0) throw new Error('Máquina virtual no encontrada.');
    store.state.vms[idx] = { ...store.state.vms[idx], ...patch, id: vmId };
    store.save();
    return store.state.vms[idx];
  });

  ipcMain.handle('nexus:start-vm', (_, vmId, options = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const res = vmManager.start(vm, {
      accelerator: hw.virtualization.accelerator,
      bootFromIso: Boolean(options.bootFromIso)
    });
    store.log('info', `VM iniciada: ${vm.name}`, res);
    return { ok: true, pid: res.pid };
  });

  ipcMain.handle('nexus:stop-vm', (_, vmId) => {
    const stopped = vmManager.stop(vmId);
    store.log('info', `VM detenida: ${vmId}`);
    return { ok: stopped };
  });

  ipcMain.handle('nexus:delete-vm', (_, vmId, opts = {}) => {
    if (vmManager.isRunning(vmId)) vmManager.stop(vmId);
    return store.deleteVm(vmId, { confirmed: Boolean(opts.confirmed), removeFiles: Boolean(opts.removeFiles) });
  });

  ipcMain.handle('nexus:pick-iso', async () => {
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Seleccionar imagen ISO oficial de Android',
      filters: [{ name: 'Imágenes ISO', extensions: ['iso'] }],
      properties: ['openFile']
    });
    if (res.canceled || !res.filePaths[0]) return null;
    return res.filePaths[0];
  });

  ipcMain.handle('nexus:verify-iso', async (_, filePath, expectedChecksum, algorithm) => {
    return verifyChecksum(filePath, expectedChecksum, algorithm || 'sha1');
  });

  ipcMain.handle('nexus:download-image', async (event, { id, url, fileName, expectedChecksum, checksumType }) => {
    const safeName = String(fileName || 'android.iso').replace(/[^a-zA-Z0-9._-]/g, '_');
    const dest = path.join(store.storageDir, 'isos', safeName);
    const controller = new AbortController();
    activeDownloads.set(id, controller);
    try {
      await downloadFileWithProgress({
        url,
        destinationPath: dest,
        signal: controller.signal,
        onProgress: (p) => event.sender.send('nexus:download-progress', { id, ...p })
      });
      const checksum = await verifyChecksum(dest, expectedChecksum, checksumType || 'sha256');
      store.state.downloads.push({ id, fileName: safeName, path: dest, checksum, completedAt: new Date().toISOString() });
      store.log('info', `Descarga finalizada: ${safeName}`, checksum);
      return { ok: true, path: dest, checksum };
    } finally {
      activeDownloads.delete(id);
    }
  });

  ipcMain.handle('nexus:cancel-download', (_, id) => {
    const ctrl = activeDownloads.get(id);
    if (!ctrl) return false;
    ctrl.abort();
    activeDownloads.delete(id);
    return true;
  });

  ipcMain.handle('nexus:check-updates', (_, channel) => {
    return checkForUpdates(app.getVersion(), channel || store.state.settings.updateChannel);
  });

  ipcMain.handle('nexus:open-external', (_, url) => {
    if (typeof url === 'string' && (url.startsWith('https://') || url.startsWith('http://'))) {
      return shell.openExternal(url);
    }
    throw new Error('Esquema de URL bloqueado.');
  });

  ipcMain.handle('nexus:get-storage', () => store.getStorageSummary());
  ipcMain.handle('nexus:get-logs', () => store.state.logs);
}

app.whenReady().then(() => {
  store = new DesktopStore(path.join(app.getPath('userData'), 'nexus-desktop'));
  registerIpc();
  createWindow();
});

app.on('before-quit', () => {
  if (!store?.state?.settings?.keepVmsInBackground) {
    vmManager.stopAll();
  }
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
