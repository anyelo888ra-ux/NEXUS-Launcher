'use strict';

const { app, BrowserWindow, ipcMain, dialog, shell } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const { detectHardware } = require('./core/hardware');
const { loadImageCatalog, getCompatibleImages, getSupportedMatrix } = require('./core/imageCatalog');
const { downloadFileWithProgress, verifyChecksum } = require('./core/downloader');
const { VM_PROFILES, createVmRecord, createVirtualDisk, QemuVmManager } = require('./core/vmEngine');
const { VirtualBoxVmManager } = require('./core/vboxEngine');
const {
  fetchLatestNexusApkInfo,
  downloadNexusLauncherApk,
  listAdbDevices,
  provisionNexusLauncherInVm,
  restoreStockLauncher
} = require('./core/launcherProvisioner');
const { DesktopStore } = require('./core/store');
const { checkForUpdates } = require('./core/updater');

let mainWindow = null;
let store = null;
const qemuManager = new QemuVmManager();
const vboxManager = new VirtualBoxVmManager();
const activeDownloads = new Map();

function getEffectiveBins(hw) {
  return {
    adbBin: store?.state?.settings?.adbPath?.trim() || hw.adbPath || null,
    vboxBin: store?.state?.settings?.vboxManagePath?.trim() || hw.vboxManagePath || null
  };
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 860,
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
  ipcMain.handle('nexus:get-initial-state', async () => {
    const hardware = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hardware);
    if (bins.vboxBin) vboxManager.setBinary(bins.vboxBin);
    const runningVboxNames = hardware.virtualboxInstalled || bins.vboxBin
      ? await vboxManager.listRunningNames()
      : [];

    const catalog = loadImageCatalog();
    return {
      version: app.getVersion(),
      hardware: {
        ...hardware,
        effectiveAdbPath: bins.adbBin,
        effectiveVboxPath: bins.vboxBin
      },
      catalogPolicy: catalog.policy,
      supportedMatrix: getSupportedMatrix(catalog),
      compatibleImages: getCompatibleImages(catalog, hardware),
      unsupportedCombinations: catalog.unsupportedCombinations || [],
      vmProfiles: VM_PROFILES,
      vms: store.state.vms.map((vm) => ({
        ...vm,
        status: vm.hypervisor === 'virtualbox'
          ? (runningVboxNames.includes(vm.vboxVmName) ? 'running' : 'stopped')
          : (qemuManager.isRunning(vm.id) ? 'running' : 'stopped')
      })),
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
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (bins.vboxBin) vboxManager.setBinary(bins.vboxBin);

    const vm = createVmRecord(payload, store.storageDir);
    if (vm.hypervisor === 'virtualbox') {
      if (!bins.vboxBin) {
        throw new Error('VirtualBox (VBoxManage) no está instalado o no se configuró su ruta.');
      }
      await vboxManager.create(vm);
    } else if (payload.createDisk !== false) {
      await createVirtualDisk(vm.diskPath, vm.diskGb);
    }

    store.state.vms.push(vm);
    store.log('info', `Máquina virtual creada: ${vm.name}`, {
      version: vm.androidVersion,
      arch: vm.architecture,
      hypervisor: vm.hypervisor,
      adbPort: vm.adbPort
    });
    return vm;
  });

  ipcMain.handle('nexus:update-vm', (_, vmId, patch) => {
    const idx = store.state.vms.findIndex((v) => v.id === vmId);
    if (idx < 0) throw new Error('Máquina virtual no encontrada.');
    store.state.vms[idx] = { ...store.state.vms[idx], ...patch, id: vmId };
    store.save();
    return store.state.vms[idx];
  });

  ipcMain.handle('nexus:start-vm', async (_, vmId, options = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);

    if (vm.hypervisor === 'virtualbox') {
      if (!bins.vboxBin) throw new Error('VirtualBox (VBoxManage) no disponible.');
      vboxManager.setBinary(bins.vboxBin);
      const res = await vboxManager.start(vm, { bootFromIso: Boolean(options.bootFromIso) });
      store.log('info', `VM VirtualBox iniciada: ${vm.name}`, res);
      return { ok: true, hypervisor: 'virtualbox', name: res.name };
    }

    const res = qemuManager.start(vm, {
      accelerator: hw.virtualization.accelerator,
      bootFromIso: Boolean(options.bootFromIso)
    });
    store.log('info', `VM QEMU iniciada: ${vm.name}`, res);
    return { ok: true, hypervisor: 'qemu', pid: res.pid };
  });

  ipcMain.handle('nexus:stop-vm', async (_, vmId, options = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (vm?.hypervisor === 'virtualbox') {
      const hw = detectHardware({ targetDir: store.storageDir });
      const bins = getEffectiveBins(hw);
      if (bins.vboxBin) vboxManager.setBinary(bins.vboxBin);
      await vboxManager.stop(vm, { force: Boolean(options.force) });
      store.log('info', `VM VirtualBox detenida: ${vm.name}`);
      return { ok: true };
    }
    const stopped = qemuManager.stop(vmId);
    store.log('info', `VM QEMU detenida: ${vmId}`);
    return { ok: stopped };
  });

  ipcMain.handle('nexus:delete-vm', async (_, vmId, opts = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (vm?.hypervisor === 'virtualbox' && opts.confirmed) {
      const hw = detectHardware({ targetDir: store.storageDir });
      const bins = getEffectiveBins(hw);
      if (bins.vboxBin) {
        vboxManager.setBinary(bins.vboxBin);
        await vboxManager.remove(vm, { deleteFiles: Boolean(opts.removeFiles) }).catch(() => {});
      }
    } else if (qemuManager.isRunning(vmId)) {
      qemuManager.stop(vmId);
    }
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

  ipcMain.handle('nexus:pick-apk', async () => {
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Seleccionar APK de NEXUS Launcher',
      filters: [{ name: 'Paquete Android', extensions: ['apk'] }],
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

  ipcMain.handle('nexus:fetch-nexus-apk-info', (_, channel) => {
    return fetchLatestNexusApkInfo(channel || store.state.settings.updateChannel);
  });

  ipcMain.handle('nexus:download-nexus-apk', async (event, { channel } = {}) => {
    const id = 'nexus-launcher-apk';
    const controller = new AbortController();
    activeDownloads.set(id, controller);
    try {
      const result = await downloadNexusLauncherApk({
        destDir: path.join(store.storageDir, 'apks'),
        channel: channel || store.state.settings.updateChannel,
        signal: controller.signal,
        onProgress: (p) => event.sender.send('nexus:download-progress', { id, ...p })
      });
      store.state.downloads.push({
        id: `${id}-${Date.now()}`,
        fileName: result.apkName,
        path: result.apkPath,
        checksum: result.checksum,
        completedAt: new Date().toISOString()
      });
      store.log('info', `NEXUS Launcher APK descargado: ${result.apkName}`, result.checksum);
      return result;
    } finally {
      activeDownloads.delete(id);
    }
  });

  ipcMain.handle('nexus:list-adb-devices', async () => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.adbBin) throw new Error('ADB no encontrado. Instala Android Platform Tools o define su ruta en Configuración.');
    return listAdbDevices(bins.adbBin);
  });

  ipcMain.handle('nexus:provision-nexus', async (event, payload) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    const vm = payload.vmId ? store.state.vms.find((v) => v.id === payload.vmId) : null;
    const serial = payload.serial || (vm ? `127.0.0.1:${vm.adbPort || 5555}` : '');

    let apkPath = payload.apkPath;
    if (!apkPath && payload.downloadLatestApk) {
      const downloaded = await downloadNexusLauncherApk({
        destDir: path.join(store.storageDir, 'apks'),
        channel: payload.channel || store.state.settings.updateChannel,
        onProgress: (p) => event.sender.send('nexus:download-progress', { id: 'nexus-launcher-apk', ...p })
      });
      apkPath = downloaded.apkPath;
      event.sender.send('nexus:provision-step', {
        step: 'download_apk',
        status: 'done',
        detail: `APK descargado (${downloaded.tagName}) · SHA-256: ${downloaded.checksum.verified ? 'verificado' : 'no publicado'}.`
      });
    }

    const report = await provisionNexusLauncherInVm({
      adbBin: bins.adbBin,
      serial,
      apkPath,
      useRoot: payload.useRoot !== false,
      replaceStockMode: payload.replaceStockMode || 'disable',
      confirmed: Boolean(payload.confirmed),
      onStep: (entry) => event.sender.send('nexus:provision-step', entry)
    });

    if (vm) {
      vm.nexusProvisioned = true;
      vm.stockLauncherPackage = report.previousLauncher || vm.stockLauncherPackage;
      vm.replaceStockMode = payload.replaceStockMode || vm.replaceStockMode;
      vm.rootEnabled = report.rootGranted;
      store.save();
    }
    store.log('info', `Aprovisionamiento NEXUS completado en ${serial}`, {
      rootGranted: report.rootGranted,
      previousLauncher: report.previousLauncher,
      stockAction: report.stockAction
    });
    return report;
  });

  ipcMain.handle('nexus:restore-stock-launcher', async (_, payload) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    const vm = payload.vmId ? store.state.vms.find((v) => v.id === payload.vmId) : null;
    const serial = payload.serial || (vm ? `127.0.0.1:${vm.adbPort || 5555}` : '');
    const stockPackage = payload.stockPackage || vm?.stockLauncherPackage;
    const mode = payload.mode || vm?.replaceStockMode || 'disable';
    const res = await restoreStockLauncher({
      adbBin: bins.adbBin,
      serial,
      stockPackage,
      mode
    });
    store.log('info', `Launcher anterior restaurado: ${stockPackage}`, res);
    return res;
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
    qemuManager.stopAll();
  }
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
