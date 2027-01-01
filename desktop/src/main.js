'use strict';

const { app, BrowserWindow, Menu, ipcMain, dialog, shell } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const { detectHardware } = require('./core/hardware');
const { loadImageCatalog, getCompatibleImages, getSupportedMatrix } = require('./core/imageCatalog');
const { downloadFileWithProgress, verifyChecksum } = require('./core/downloader');
const { VM_PROFILES, createVmRecord } = require('./core/vmEngine');
const { VirtualBoxVmManager } = require('./core/vboxEngine');
const {
  VBOX_DOWNLOADS_PAGE,
  fetchLatestVirtualBoxRelease,
  downloadVirtualBoxComponent,
  launchVirtualBoxInstaller,
  installVirtualBoxExtPack
} = require('./core/virtualboxInstaller');
const {
  fetchLatestNexusApkInfo,
  downloadNexusLauncherApk,
  listAdbDevices,
  provisionNexusLauncherInVm,
  restoreStockLauncher,
  installAnyApk,
  runSafeAdbQuickAction
} = require('./core/launcherProvisioner');
const { DesktopStore } = require('./core/store');
const { REPO_URL, LATEST_RELEASE_TAG, LATEST_RELEASE_URL, checkForUpdates } = require('./core/updater');

let mainWindow = null;
let store = null;
const vboxManager = new VirtualBoxVmManager();
const activeDownloads = new Map();

function getEffectiveBins(hw) {
  return {
    adbBin: store?.state?.settings?.adbPath?.trim() || hw.adbPath || null,
    vboxBin: store?.state?.settings?.vboxManagePath?.trim() || hw.vboxManagePath || null
  };
}

function getCreditsList() {
  return [
    {
      name: 'NEXUS Ecosystem (NEXUS Launcher & Desktop)',
      author: 'anyelo888ra-ux',
      role: 'Desarrollo principal, UI, aprovisionamiento root y automatización CI/CD',
      license: 'Proyecto NEXUS',
      url: REPO_URL
    },
    {
      name: 'Oracle VM VirtualBox',
      author: 'Oracle Corporation',
      role: 'Hipervisor oficial utilizado para ejecutar máquinas virtuales Android en Windows',
      license: 'GPLv3 (base) · Oracle PUEL (Extension Pack)',
      url: VBOX_DOWNLOADS_PAGE
    },
    {
      name: 'Android-x86 / Bliss OS / AOSP',
      author: 'Proyectos Open Source Android',
      role: 'Imágenes base oficiales Android para arquitectura x86 / x86_64',
      license: 'Apache 2.0 / GPL',
      url: 'https://www.android-x86.org/'
    },
    {
      name: 'Android SDK Platform Tools (ADB)',
      author: 'Google LLC',
      role: 'Comunicación segura con la VM Android, instalación de APKs y cambio de launcher',
      license: 'Android SDK License',
      url: 'https://developer.android.com/tools/releases/platform-tools'
    },
    {
      name: 'Electron & electron-builder',
      author: 'OpenJS Foundation & colaboradores',
      role: 'Entorno de escritorio multiplataforma e instalador NSIS personalizado para Windows',
      license: 'MIT',
      url: 'https://www.electronjs.org/'
    }
  ];
}

function createWindow() {
  Menu.setApplicationMenu(null);

  const iconPath = path.join(__dirname, '..', 'installer', 'icon.png');
  mainWindow = new BrowserWindow({
    width: 1320,
    height: 860,
    minWidth: 980,
    minHeight: 650,
    frame: false,
    autoHideMenuBar: true,
    show: false,
    backgroundColor: '#070B14',
    title: 'NEXUS Desktop',
    ...(fs.existsSync(iconPath) ? { icon: iconPath } : {}),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  mainWindow.setMenuBarVisibility(false);
  mainWindow.once('ready-to-show', () => mainWindow.show());
  mainWindow.on('maximize', () => mainWindow.webContents.send('nexus:win-maximized-changed', true));
  mainWindow.on('unmaximize', () => mainWindow.webContents.send('nexus:win-maximized-changed', false));
  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

async function buildInitialState() {
  const hardware = detectHardware({ targetDir: store.storageDir });
  const bins = getEffectiveBins(hardware);
  if (bins.vboxBin) vboxManager.setBinary(bins.vboxBin);
  const runningVboxNames = bins.vboxBin ? await vboxManager.listRunningNames() : [];

  const catalog = loadImageCatalog();
  return {
    version: app.getVersion(),
    latestReleaseTag: LATEST_RELEASE_TAG,
    latestReleaseUrl: LATEST_RELEASE_URL,
    repoUrl: REPO_URL,
    vboxDownloadsPage: VBOX_DOWNLOADS_PAGE,
    credits: getCreditsList(),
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
      hypervisor: 'virtualbox',
      status: runningVboxNames.includes(vm.vboxVmName) ? 'running' : 'stopped'
    })),
    settings: store.state.settings,
    downloads: store.state.downloads,
    logs: store.state.logs,
    storage: store.getStorageSummary()
  };
}

function registerIpc() {
  // Controles de ventana personalizados (sin barra File/Edit/View/Window/Help)
  ipcMain.handle('nexus:win-minimize', () => mainWindow?.minimize());
  ipcMain.handle('nexus:win-maximize-toggle', () => {
    if (!mainWindow) return false;
    if (mainWindow.isMaximized()) {
      mainWindow.unmaximize();
      return false;
    }
    mainWindow.maximize();
    return true;
  });
  ipcMain.handle('nexus:win-is-maximized', () => Boolean(mainWindow?.isMaximized()));
  ipcMain.handle('nexus:win-close', () => mainWindow?.close());

  ipcMain.handle('nexus:get-initial-state', () => buildInitialState());
  ipcMain.handle('nexus:refresh-hardware', () => buildInitialState());

  ipcMain.handle('nexus:save-settings', (_, patch) => {
    const safePatch = { ...patch, defaultHypervisor: 'virtualbox' };
    store.state.settings = { ...store.state.settings, ...safePatch };
    store.save();
    store.log('info', 'Preferencias de NEXUS Desktop actualizadas');
    return store.state.settings;
  });

  // Oracle VirtualBox — descarga oficial, instalación, Extension Pack y GUI
  ipcMain.handle('nexus:vbox-fetch-latest', () => fetchLatestVirtualBoxRelease());

  ipcMain.handle('nexus:vbox-download', async (event, { component = 'windowsExe' } = {}) => {
    const id = `virtualbox-${component}`;
    const controller = new AbortController();
    activeDownloads.set(id, controller);
    try {
      const result = await downloadVirtualBoxComponent({
        component,
        destDir: path.join(store.storageDir, 'virtualbox'),
        signal: controller.signal,
        onProgress: (p) => event.sender.send('nexus:download-progress', { id, ...p })
      });
      store.state.downloads.push({
        id: `${id}-${Date.now()}`,
        fileName: result.fileName,
        path: result.filePath,
        checksum: result.checksum,
        kind: 'virtualbox',
        version: result.version,
        completedAt: new Date().toISOString()
      });
      store.log('info', `Oracle VirtualBox ${result.version} (${component}) descargado y verificado`, result.checksum);
      return result;
    } finally {
      activeDownloads.delete(id);
    }
  });

  ipcMain.handle('nexus:vbox-launch-installer', (_, installerPath) => {
    const res = launchVirtualBoxInstaller(installerPath);
    store.log('info', `Instalador oficial de Oracle VirtualBox iniciado: ${path.basename(installerPath)}`);
    return res;
  });

  ipcMain.handle('nexus:vbox-install-extpack', async (_, { extPackPath, confirmed } = {}) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    const res = await installVirtualBoxExtPack(bins.vboxBin, extPackPath, { confirmed: Boolean(confirmed) });
    store.log('info', 'VirtualBox Extension Pack instalado correctamente');
    return res;
  });

  ipcMain.handle('nexus:vbox-open-gui', () => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no está instalado.');
    vboxManager.setBinary(bins.vboxBin);
    return vboxManager.openGui();
  });

  // Ciclo de vida de VMs VirtualBox
  ipcMain.handle('nexus:create-vm', async (_, payload) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) {
      throw new Error('Oracle VirtualBox (VBoxManage) no está instalado. Instálalo primero desde la sección VirtualBox o el Asistente.');
    }
    vboxManager.setBinary(bins.vboxBin);

    const vm = createVmRecord({ ...payload, hypervisor: 'virtualbox' }, store.storageDir);
    await vboxManager.create(vm);

    store.state.vms.push(vm);
    store.log('info', `Máquina virtual VirtualBox creada: ${vm.name}`, {
      version: vm.androidVersion,
      arch: vm.architecture,
      adbPort: vm.adbPort
    });
    return vm;
  });

  ipcMain.handle('nexus:update-vm', (_, vmId, patch) => {
    const idx = store.state.vms.findIndex((v) => v.id === vmId);
    if (idx < 0) throw new Error('Máquina virtual no encontrada.');
    store.state.vms[idx] = { ...store.state.vms[idx], ...patch, id: vmId, hypervisor: 'virtualbox' };
    store.save();
    return store.state.vms[idx];
  });

  ipcMain.handle('nexus:start-vm', async (_, vmId, options = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox (VBoxManage) no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    const res = await vboxManager.start(vm, {
      bootFromIso: Boolean(options.bootFromIso),
      headless: Boolean(options.headless)
    });
    store.log('info', `VM VirtualBox iniciada: ${vm.name}`, res);
    return { ok: true, hypervisor: 'virtualbox', name: res.name };
  });

  ipcMain.handle('nexus:pause-vm', async (_, vmId) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    await vboxManager.pause(vm);
    store.log('info', `VM VirtualBox pausada: ${vm.name}`);
    return { ok: true };
  });

  ipcMain.handle('nexus:resume-vm', async (_, vmId) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    await vboxManager.resume(vm);
    store.log('info', `VM VirtualBox reanudada: ${vm.name}`);
    return { ok: true };
  });

  ipcMain.handle('nexus:stop-vm', async (_, vmId, options = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (bins.vboxBin) vboxManager.setBinary(bins.vboxBin);
    await vboxManager.stop(vm, { force: Boolean(options.force) });
    store.log('info', `VM VirtualBox detenida: ${vm.name}`);
    return { ok: true };
  });

  ipcMain.handle('nexus:delete-vm', async (_, vmId, opts = {}) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (vm && opts.confirmed) {
      const hw = detectHardware({ targetDir: store.storageDir });
      const bins = getEffectiveBins(hw);
      if (bins.vboxBin) {
        vboxManager.setBinary(bins.vboxBin);
        await vboxManager.remove(vm, { deleteFiles: Boolean(opts.removeFiles) }).catch(() => {});
      }
    }
    return store.deleteVm(vmId, { confirmed: Boolean(opts.confirmed), removeFiles: Boolean(opts.removeFiles) });
  });

  // Snapshots de VirtualBox
  ipcMain.handle('nexus:vbox-snapshots-list', async (_, vmId) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    return vboxManager.listSnapshots(vm);
  });

  ipcMain.handle('nexus:vbox-snapshot-take', async (_, { vmId, name, description }) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    const res = await vboxManager.takeSnapshot(vm, name, description);
    store.log('info', `Snapshot creado en ${vm.name}: ${res.name}`);
    return res;
  });

  ipcMain.handle('nexus:vbox-snapshot-restore', async (_, { vmId, name }) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    const res = await vboxManager.restoreSnapshot(vm, name);
    store.log('info', `Snapshot restaurado en ${vm.name}: ${res.name}`);
    return res;
  });

  ipcMain.handle('nexus:vbox-snapshot-delete', async (_, { vmId, name }) => {
    const vm = store.state.vms.find((v) => v.id === vmId);
    if (!vm) throw new Error('Máquina virtual no encontrada.');
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    if (!bins.vboxBin) throw new Error('Oracle VirtualBox no disponible.');
    vboxManager.setBinary(bins.vboxBin);
    const res = await vboxManager.deleteSnapshot(vm, name);
    store.log('info', `Snapshot eliminado en ${vm.name}: ${res.name}`);
    return res;
  });

  // Selectores de archivos y utilidades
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
      title: 'Seleccionar archivo APK',
      filters: [{ name: 'Paquete Android', extensions: ['apk'] }],
      properties: ['openFile']
    });
    if (res.canceled || !res.filePaths[0]) return null;
    return res.filePaths[0];
  });

  ipcMain.handle('nexus:verify-iso', (_, filePath, expectedChecksum, algorithm) => {
    return verifyChecksum(filePath, expectedChecksum, algorithm || 'sha256');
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
      store.state.downloads.push({ id, fileName: safeName, path: dest, checksum, kind: 'iso', completedAt: new Date().toISOString() });
      store.log('info', `Descarga ISO finalizada: ${safeName}`, checksum);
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
        kind: 'apk',
        version: result.tagName,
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

  ipcMain.handle('nexus:adb-install-apk', async (_, { serial, apkPath }) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    const res = await installAnyApk({ adbBin: bins.adbBin, serial, apkPath });
    store.log('info', `APK instalado en ${serial}: ${res.apkName}`);
    return res;
  });

  ipcMain.handle('nexus:adb-quick-action', async (_, { serial, action }) => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const bins = getEffectiveBins(hw);
    return runSafeAdbQuickAction({ adbBin: bins.adbBin, serial, action });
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

  ipcMain.handle('nexus:open-folder', (_, subPath = '') => {
    const base = path.resolve(store.storageDir);
    const target = subPath ? path.resolve(base, subPath) : base;
    if (target !== base && !target.startsWith(base + path.sep)) {
      throw new Error('Acceso fuera del directorio de NEXUS Desktop bloqueado.');
    }
    fs.mkdirSync(target, { recursive: true });
    return shell.openPath(target);
  });

  ipcMain.handle('nexus:export-diagnostics', async () => {
    const hw = detectHardware({ targetDir: store.storageDir });
    const res = await dialog.showSaveDialog(mainWindow, {
      title: 'Exportar diagnóstico de NEXUS Desktop',
      defaultPath: `nexus-desktop-diagnostics-${Date.now()}.json`,
      filters: [{ name: 'JSON', extensions: ['json'] }]
    });
    if (res.canceled || !res.filePath) return { saved: false };
    const report = {
      exportedAt: new Date().toISOString(),
      version: app.getVersion(),
      latestReleaseTag: LATEST_RELEASE_TAG,
      hypervisorEngine: 'Oracle VirtualBox',
      hardware: hw,
      vmCount: store.state.vms.length,
      storage: store.getStorageSummary(),
      recentLogs: store.state.logs.slice(-50)
    };
    fs.writeFileSync(res.filePath, JSON.stringify(report, null, 2), 'utf8');
    store.log('info', `Diagnóstico exportado a ${path.basename(res.filePath)}`);
    return { saved: true, path: res.filePath };
  });

  ipcMain.handle('nexus:clear-logs', () => store.clearLogs());
  ipcMain.handle('nexus:get-storage', () => store.getStorageSummary());
  ipcMain.handle('nexus:get-logs', () => store.state.logs);
}

app.whenReady().then(() => {
  if (process.platform === 'win32') {
    app.setAppUserModelId('ai.nexus.desktop');
  }
  store = new DesktopStore(path.join(app.getPath('userData'), 'nexus-desktop'));
  registerIpc();
  createWindow();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
