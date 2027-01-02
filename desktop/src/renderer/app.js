'use strict';

const V = window.NEXUS_VIEWS;
const api = window.nexusDesktop;

let state = null;
let currentTab = 'dashboard';
let selectedProvisionVmId = '';
let selectedApkPath = null;
let provisionSteps = [];
let progressMap = {};
let vboxRelease = null;
let lastVboxExePath = null;
let lastExtPackPath = null;
let activeSnapVmId = null;
let snapshots = [];
let adbOutput = '';
let logFilter = 'all';
let updateStatusText = '';
let toastTimer = null;

const wizard = {
  step: 1,
  hypervisor: 'auto',
  vmName: 'NEXUS Android',
  imageId: '',
  profile: 'balanced',
  ramMb: 3072,
  cpuCores: 2,
  diskGb: 16,
  adbPort: 5555,
  resolution: '1280x720',
  runInBackground: true,
  isoPath: null,
  channel: 'development',
  replaceStockMode: 'disable',
  autoProvisionOnInstall: true
};

function showToast(message, type = 'info') {
  const el = document.getElementById('toast');
  if (!el) return;
  el.textContent = message;
  el.className = `toast show ${type === 'error' ? 'err' : type === 'ok' ? 'ok' : ''}`;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 3600);
}

function updateTitlebar() {
  if (!state) return;
  document.getElementById('tbVersion').textContent = `v${state.version}`;
  const pill = document.getElementById('tbVboxPill');
  const text = document.getElementById('tbVboxText');
  const vmwareOk = Boolean(state.hardware.effectiveVmrunPath);
  const vboxOk = Boolean(state.hardware.effectiveVboxPath);
  const anyOk = vmwareOk || vboxOk;
  pill.className = `tb-pill ${anyOk ? 'ok' : 'warn'}`;
  if (vmwareOk && vboxOk) {
    text.textContent = 'VMware + VBox listos';
  } else if (vmwareOk) {
    text.textContent = `VMware ${state.hardware.vmwareVersion || 'listo'}`;
  } else if (vboxOk) {
    text.textContent = `VirtualBox ${state.hardware.vboxVersion || 'listo'}`;
  } else {
    text.textContent = 'Sin hipervisor';
  }
}

function switchTab(tab) {
  currentTab = tab;
  document.querySelectorAll('#sidebarNav button').forEach((b) => {
    b.classList.toggle('active', b.dataset.tab === tab);
  });
  render();
}

async function loadState({ initial = false } = {}) {
  state = await api.getInitialState();
  document.body.classList.toggle('light', state.settings.theme === 'light');

  if (!selectedProvisionVmId && state.vms.length > 0) {
    selectedProvisionVmId = state.vms[0].id;
  }
  if (!wizard.imageId && state.compatibleImages.length > 0) {
    wizard.imageId = state.compatibleImages[0].id;
    wizard.hypervisor = state.settings.defaultHypervisor || 'auto';
    wizard.profile = state.hardware.recommendations.recommendedProfile || 'balanced';
    wizard.ramMb = state.hardware.recommendations.recommendedRamMb;
    wizard.cpuCores = state.hardware.recommendations.recommendedCpuCores;
    wizard.runInBackground = state.settings.keepVmsInBackground !== false;
    wizard.channel = state.settings.updateChannel || 'development';
    wizard.replaceStockMode = state.settings.stockLauncherAction || 'disable';
  }
  updateTitlebar();

  // En el primer arranque, abrir el instalador/asistente propio de NEXUS Desktop
  if (initial && !state.settings.setupCompleted && state.vms.length === 0) {
    switchTab('installer');
    return;
  }
  render();
}

function render() {
  if (!state) return;
  const host = document.getElementById('content');
  const ctx = {
    state,
    wizard,
    progressMap,
    vboxRelease,
    lastVboxExePath,
    lastExtPackPath,
    activeSnapVmId,
    snapshots,
    selectedProvisionVmId,
    selectedApkPath,
    provisionSteps,
    adbOutput,
    logFilter,
    updateStatusText
  };

  let html = '';
  switch (currentTab) {
    case 'dashboard': html = V.renderDashboard(ctx); break;
    case 'installer': html = V.renderInstallerWizard(ctx); break;
    case 'virtualbox': html = V.renderVirtualBoxHub(ctx); break;
    case 'vms': html = V.renderVms(ctx); break;
    case 'provision': html = V.renderProvision(ctx); break;
    case 'downloads': html = V.renderDownloads(ctx); break;
    case 'storage': html = V.renderStorage(ctx); break;
    case 'system': html = V.renderSystem(ctx); break;
    case 'logs': html = V.renderLogs(ctx); break;
    case 'updates': html = V.renderUpdates(ctx); break;
    case 'settings': html = V.renderSettings(ctx); break;
    case 'credits': html = V.renderCredits(ctx); break;
    default: html = V.renderDashboard(ctx);
  }

  host.innerHTML = `<div class="content-inner">${html}</div>`;
  bindTabEvents();
}

function captureWizardStep1() {
  const hv = document.getElementById('wizHypervisor');
  if (!hv) return;
  wizard.hypervisor = hv.value || 'auto';
}

function captureWizardStep2() {
  const name = document.getElementById('wizVmName');
  if (!name) return;
  wizard.vmName = name.value.trim() || 'NEXUS Android';
  wizard.imageId = document.getElementById('wizImage').value;
  wizard.profile = document.getElementById('wizProfile').value;
  wizard.ramMb = Number(document.getElementById('wizRam').value) || 3072;
  wizard.cpuCores = Number(document.getElementById('wizCpu').value) || 2;
  wizard.diskGb = Number(document.getElementById('wizDisk').value) || 16;
  wizard.adbPort = Number(document.getElementById('wizAdbPort').value) || 5555;
  wizard.resolution = document.getElementById('wizRes').value || '1280x720';
  const bg = document.getElementById('wizRunBg');
  if (bg) wizard.runInBackground = Boolean(bg.checked);
}

function captureWizardStep3() {
  const ch = document.getElementById('wizChannel');
  if (!ch) return;
  wizard.channel = ch.value;
  wizard.replaceStockMode = document.getElementById('wizReplaceMode').value;
  wizard.autoProvisionOnInstall = document.getElementById('wizAutoProv').checked;
}

function captureWizardAll() {
  captureWizardStep1();
  captureWizardStep2();
  captureWizardStep3();
}

function bindTabEvents() {
  const byId = (id) => document.getElementById(id);

  // Dashboard
  if (byId('heroWizardBtn')) byId('heroWizardBtn').onclick = () => switchTab('installer');
  if (byId('heroVboxBtn')) byId('heroVboxBtn').onclick = () => switchTab('virtualbox');
  if (byId('qaVms')) byId('qaVms').onclick = () => switchTab('vms');
  if (byId('qaProvision')) byId('qaProvision').onclick = () => switchTab('provision');
  if (byId('qaRelease')) byId('qaRelease').onclick = () => api.openExternal(state.latestReleaseUrl);
  if (byId('qaCredits')) byId('qaCredits').onclick = () => switchTab('credits');

  // Asistente NEXUS
  document.querySelectorAll('[data-wiz-step]').forEach((el) => {
    el.onclick = () => {
      captureWizardAll();
      wizard.step = Number(el.dataset.wizStep);
      render();
    };
  });
  if (byId('wizHypervisor')) byId('wizHypervisor').onchange = (e) => {
    wizard.hypervisor = e.target.value;
    render();
  };
  if (byId('wizProfile')) byId('wizProfile').onchange = (e) => {
    captureWizardStep2();
    const prof = state.vmProfiles?.[e.target.value];
    if (prof) {
      wizard.profile = prof.id;
      wizard.ramMb = prof.ramMb;
      wizard.cpuCores = Math.min(prof.cpuCores, state.hardware.cpuCores || prof.cpuCores);
      wizard.diskGb = prof.diskGb;
      wizard.resolution = prof.resolution;
    }
    render();
  };
  if (byId('wizDlVbox')) byId('wizDlVbox').onclick = () => {
    captureWizardStep1();
    downloadVboxExe();
  };
  if (byId('wizOpenVboxWeb')) byId('wizOpenVboxWeb').onclick = () => api.openExternal(state.vboxDownloadsPage);
  if (byId('wizRefresh')) byId('wizRefresh').onclick = () => {
    captureWizardAll();
    loadState();
  };
  if (byId('wizNext1')) byId('wizNext1').onclick = () => { captureWizardStep1(); wizard.step = 2; render(); };
  if (byId('wizPrev2')) byId('wizPrev2').onclick = () => { captureWizardStep2(); wizard.step = 1; render(); };
  if (byId('wizNext2')) byId('wizNext2').onclick = () => { captureWizardStep2(); wizard.step = 3; render(); };
  if (byId('wizPickIso')) byId('wizPickIso').onclick = async () => {
    captureWizardStep2();
    const picked = await api.pickIso();
    if (picked) { wizard.isoPath = picked; render(); }
  };
  if (byId('wizPrev3')) byId('wizPrev3').onclick = () => { captureWizardStep3(); wizard.step = 2; render(); };
  if (byId('wizNext3')) byId('wizNext3').onclick = () => { captureWizardStep3(); wizard.step = 4; render(); };
  if (byId('wizDlApk')) byId('wizDlApk').onclick = async () => {
    captureWizardStep3();
    try {
      showToast('Descargando APK oficial de NEXUS Launcher…');
      const res = await api.downloadNexusApk({ channel: wizard.channel });
      selectedApkPath = res.apkPath;
      delete progressMap['nexus-launcher-apk'];
      showToast(`APK listo: ${res.apkName}`, 'ok');
      render();
    } catch (err) {
      delete progressMap['nexus-launcher-apk'];
      showToast(`Error APK: ${err.message}`, 'error');
      render();
    }
  };
  if (byId('wizPickApk')) byId('wizPickApk').onclick = async () => {
    captureWizardStep3();
    const picked = await api.pickApk();
    if (picked) { selectedApkPath = picked; render(); }
  };
  if (byId('wizOpenRelease')) byId('wizOpenRelease').onclick = () => api.openExternal(state.latestReleaseUrl);
  if (byId('wizPrev4')) byId('wizPrev4').onclick = () => { wizard.step = 3; render(); };
  if (byId('wizFinishBtn')) byId('wizFinishBtn').onclick = async () => {
    const img = state.compatibleImages.find((i) => i.id === wizard.imageId) || state.compatibleImages[0];
    const resolved = V.getResolvedEngine(state.hardware, wizard.hypervisor);
    try {
      const vm = await api.createVm({
        name: wizard.vmName,
        hypervisor: resolved || wizard.hypervisor,
        imageId: img?.id || null,
        androidVersion: img?.androidVersion || '9',
        architecture: img?.architecture || 'x86_64',
        profile: wizard.profile,
        ramMb: wizard.ramMb,
        cpuCores: wizard.cpuCores,
        diskGb: wizard.diskGb,
        adbPort: wizard.adbPort,
        resolution: wizard.resolution,
        runInBackground: wizard.runInBackground,
        isoPath: wizard.isoPath,
        autoProvisionOnInstall: wizard.autoProvisionOnInstall,
        replaceStockMode: wizard.replaceStockMode
      });
      await api.saveSettings({
        setupCompleted: true,
        defaultHypervisor: wizard.hypervisor,
        keepVmsInBackground: wizard.runInBackground,
        updateChannel: wizard.channel,
        stockLauncherAction: wizard.replaceStockMode
      });
      selectedProvisionVmId = vm.id;
      showToast(`VM "${vm.name}" creada en ${V.engineLabel(vm.hypervisor)}`, 'ok');
      wizard.step = 1;
      await loadState();
      switchTab(wizard.autoProvisionOnInstall ? 'provision' : 'vms');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  // Hub Motores VM (VMware & VirtualBox)
  if (byId('vmwareRefreshBtn')) byId('vmwareRefreshBtn').onclick = () => loadState();
  if (byId('vmwareOpenGuiBtn')) byId('vmwareOpenGuiBtn').onclick = async () => {
    try { await api.vmwareOpenGui(); showToast('Abriendo VMware…', 'ok'); } catch (e) { showToast(e.message, 'error'); }
  };
  if (byId('vmwareSettingsBtn')) byId('vmwareSettingsBtn').onclick = () => switchTab('settings');
  if (byId('vboxRefreshBtn')) byId('vboxRefreshBtn').onclick = () => loadState();
  if (byId('vboxOpenGuiBtn')) byId('vboxOpenGuiBtn').onclick = async () => {
    try { await api.vboxOpenGui(); showToast('Abriendo Oracle VirtualBox…', 'ok'); } catch (e) { showToast(e.message, 'error'); }
  };
  if (byId('vboxOpenWebBtn')) byId('vboxOpenWebBtn').onclick = () => api.openExternal(state.vboxDownloadsPage);
  if (byId('vboxCheckLatestBtn')) byId('vboxCheckLatestBtn').onclick = async () => {
    try {
      showToast('Consultando Oracle VirtualBox…');
      vboxRelease = await api.vboxFetchLatest();
      showToast(`Versión oficial: VirtualBox ${vboxRelease.version}`, 'ok');
      render();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };
  if (byId('vboxDlExeBtn')) byId('vboxDlExeBtn').onclick = () => downloadVboxExe();
  if (byId('vboxRunExeBtn')) byId('vboxRunExeBtn').onclick = async () => {
    try {
      await api.vboxLaunchInstaller(lastVboxExePath);
      showToast('Instalador de Oracle VirtualBox iniciado', 'ok');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };
  if (byId('vboxDlExtBtn')) byId('vboxDlExtBtn').onclick = async () => {
    try {
      showToast('Descargando VirtualBox Extension Pack…');
      const res = await api.vboxDownload({ component: 'extPack' });
      lastExtPackPath = res.filePath;
      delete progressMap['virtualbox-extPack'];
      showToast(`Extension Pack v${res.version} verificado (SHA-256)`, 'ok');
      await loadState();
    } catch (err) {
      delete progressMap['virtualbox-extPack'];
      showToast(err.message, 'error');
      render();
    }
  };
  if (byId('vboxInstallExtBtn')) byId('vboxInstallExtBtn').onclick = async () => {
    const confirmed = byId('extPackAccept')?.checked;
    try {
      await api.vboxInstallExtPack({ extPackPath: lastExtPackPath, confirmed });
      showToast('Extension Pack instalado en VirtualBox', 'ok');
      await loadState();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  // Máquinas virtuales + Snapshots
  if (byId('vmsNewBtn')) byId('vmsNewBtn').onclick = () => switchTab('installer');
  if (byId('vmsEmptyWizard')) byId('vmsEmptyWizard').onclick = () => switchTab('installer');
  document.querySelectorAll('[data-start-bg]').forEach((b) => b.onclick = async () => {
    try { await api.startVm(b.dataset.startBg, { headless: true }); showToast('VM iniciada en segundo plano', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-start-gui]').forEach((b) => b.onclick = async () => {
    try { await api.startVm(b.dataset.startGui, { headless: false }); showToast('VM iniciada con ventana', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-iso]').forEach((b) => b.onclick = async () => {
    try { await api.startVm(b.dataset.iso, { bootFromIso: true, headless: false }); showToast('Arrancando desde ISO…', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-pause]').forEach((b) => b.onclick = async () => {
    try { await api.pauseVm(b.dataset.pause); showToast('VM suspendida/pausada', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-resume-bg]').forEach((b) => b.onclick = async () => {
    try { await api.resumeVm(b.dataset.resumeBg, { headless: true }); showToast('VM reanudada en segundo plano', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-resume-gui]').forEach((b) => b.onclick = async () => {
    try { await api.resumeVm(b.dataset.resumeGui, { headless: false }); showToast('VM reanudada con ventana', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-reset]').forEach((b) => b.onclick = async () => {
    try { await api.resetVm(b.dataset.reset); showToast('VM reiniciada', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-vm-gui]').forEach((b) => b.onclick = async () => {
    try { await api.vmOpenGui(b.dataset.vmGui); showToast('Abriendo ventana del hipervisor…', 'ok'); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-guest-ip]').forEach((b) => b.onclick = async () => {
    try {
      const res = await api.vmGetGuestIp(b.dataset.guestIp);
      if (res.ip) {
        showToast(`IP ADB detectada: ${res.ip}:${res.port}`, 'ok');
        loadState();
      } else {
        showToast('Aún sin IP reportada (espera a que arranque Android).', 'error');
      }
    } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-stop]').forEach((b) => b.onclick = async () => {
    try { await api.stopVm(b.dataset.stop); showToast('Señal de apagado enviada', 'ok'); loadState(); } catch (e) { showToast(e.message, 'error'); }
  });
  document.querySelectorAll('[data-force]').forEach((b) => b.onclick = async () => {
    if (confirm('¿Forzar el apagado inmediato de esta VM?')) {
      try { await api.stopVm(b.dataset.force, { force: true }); loadState(); } catch (e) { showToast(e.message, 'error'); }
    }
  });
  document.querySelectorAll('[data-prov]').forEach((b) => b.onclick = () => {
    selectedProvisionVmId = b.dataset.prov;
    switchTab('provision');
  });
  document.querySelectorAll('[data-folder]').forEach((b) => b.onclick = () => {
    api.openFolder(`vms/${b.dataset.folder}`).catch((e) => showToast(e.message, 'error'));
  });
  document.querySelectorAll('[data-del]').forEach((b) => b.onclick = async () => {
    const ext = b.dataset.hv === 'vmware' ? 'VMDK' : 'VDI';
    if (confirm(`¿Eliminar definitivamente la máquina virtual "${b.dataset.name}" y su disco ${ext}?`)) {
      await api.deleteVm(b.dataset.del, { confirmed: true, removeFiles: true });
      if (selectedProvisionVmId === b.dataset.del) selectedProvisionVmId = '';
      showToast('VM eliminada', 'ok');
      loadState();
    }
  });
  document.querySelectorAll('[data-snaps]').forEach((b) => b.onclick = async () => {
    activeSnapVmId = b.dataset.snaps;
    try { snapshots = await api.vboxListSnapshots(activeSnapVmId); } catch { snapshots = []; }
    render();
  });
  if (byId('closeSnapsBtn')) byId('closeSnapsBtn').onclick = () => { activeSnapVmId = null; render(); };
  if (byId('takeSnapBtn')) byId('takeSnapBtn').onclick = async () => {
    const name = byId('snapNameInput')?.value.trim();
    if (!name) return showToast('Escribe un nombre para el snapshot.', 'error');
    try {
      await api.vboxTakeSnapshot({ vmId: activeSnapVmId, name });
      snapshots = await api.vboxListSnapshots(activeSnapVmId);
      showToast(`Snapshot "${name}" creado`, 'ok');
      render();
    } catch (e) { showToast(e.message, 'error'); }
  };
  document.querySelectorAll('[data-snap-restore]').forEach((b) => b.onclick = async () => {
    if (confirm(`¿Restaurar la VM al snapshot "${b.dataset.snapRestore}"?`)) {
      try {
        await api.vboxRestoreSnapshot({ vmId: b.dataset.vm, name: b.dataset.snapRestore });
        showToast('Snapshot restaurado', 'ok');
        loadState();
      } catch (e) { showToast(e.message, 'error'); }
    }
  });
  document.querySelectorAll('[data-snap-del]').forEach((b) => b.onclick = async () => {
    if (confirm(`¿Eliminar el snapshot "${b.dataset.snapDel}"?`)) {
      try {
        await api.vboxDeleteSnapshot({ vmId: b.dataset.vm, name: b.dataset.snapDel });
        snapshots = await api.vboxListSnapshots(b.dataset.vm);
        render();
      } catch (e) { showToast(e.message, 'error'); }
    }
  });

  // Aprovisionamiento NEXUS (Root)
  if (byId('provVm')) byId('provVm').onchange = (e) => { selectedProvisionVmId = e.target.value; render(); };
  if (byId('btnListAdb')) byId('btnListAdb').onclick = async () => {
    try {
      const list = await api.listAdbDevices();
      adbOutput = list.length ? list.map((d) => `${d.serial} (${d.state})`).join(' · ') : 'No hay dispositivos ADB conectados todavía.';
    } catch (err) { adbOutput = `Error: ${err.message}`; }
    render();
  };
  if (byId('btnDetectVmwareIp')) byId('btnDetectVmwareIp').onclick = async () => {
    if (!selectedProvisionVmId) return;
    try {
      const res = await api.vmGetGuestIp(selectedProvisionVmId);
      if (res.ip) {
        adbOutput = `IP VMware detectada: ${res.ip}:${res.port}`;
        showToast(`IP lista: ${res.ip}:${res.port}`, 'ok');
        await loadState();
        const serialInput = byId('provSerial');
        if (serialInput) serialInput.value = `${res.ip}:${res.port}`;
      } else {
        adbOutput = 'No se obtuvo IP del invitado todavía. Verifica que Android esté iniciado en VMware.';
        showToast(adbOutput, 'error');
        render();
      }
    } catch (err) {
      adbOutput = `Error: ${err.message}`;
      showToast(err.message, 'error');
      render();
    }
  };
  document.querySelectorAll('[data-adb-act]').forEach((b) => b.onclick = async () => {
    const serial = byId('provSerial')?.value.trim();
    try {
      const res = await api.adbQuickAction({ serial, action: b.dataset.adbAct });
      adbOutput = `${res.action}: ${res.output}`;
      showToast(`Acción ADB ejecutada (${res.action})`, 'ok');
    } catch (err) {
      adbOutput = `Error: ${err.message}`;
      showToast(err.message, 'error');
    }
    render();
  });
  if (byId('btnPickApk')) byId('btnPickApk').onclick = async () => {
    const picked = await api.pickApk();
    if (picked) { selectedApkPath = picked; render(); }
  };
  if (byId('btnInstallAnyApk')) byId('btnInstallAnyApk').onclick = async () => {
    const picked = await api.pickApk();
    if (!picked) return;
    const serial = byId('provSerial')?.value.trim();
    try {
      const res = await api.adbInstallApk({ serial, apkPath: picked });
      adbOutput = `APK instalado: ${res.apkName} (${res.output})`;
      showToast(`APK instalado: ${res.apkName}`, 'ok');
    } catch (err) {
      adbOutput = `Error: ${err.message}`;
      showToast(err.message, 'error');
    }
    render();
  };
  if (byId('btnDlApk')) byId('btnDlApk').onclick = async () => {
    const channel = byId('provChannel').value;
    try {
      showToast('Descargando APK desde GitHub Releases…');
      const res = await api.downloadNexusApk({ channel });
      selectedApkPath = res.apkPath;
      delete progressMap['nexus-launcher-apk'];
      showToast(`APK listo: ${res.apkName}`, 'ok');
      render();
    } catch (err) {
      delete progressMap['nexus-launcher-apk'];
      adbOutput = `Error al descargar APK: ${err.message}`;
      showToast(err.message, 'error');
      render();
    }
  };
  if (byId('btnRunProvision')) byId('btnRunProvision').onclick = async () => {
    const replaceStockMode = byId('provReplaceMode').value;
    const confirmed = byId('provConfirm').checked;
    if (replaceStockMode !== 'keep' && !confirmed) {
      return showToast('Marca la casilla de confirmación antes de cambiar el launcher por defecto.', 'error');
    }
    provisionSteps = [];
    render();
    try {
      await api.provisionNexus({
        vmId: selectedProvisionVmId || null,
        serial: byId('provSerial').value.trim(),
        apkPath: selectedApkPath,
        downloadLatestApk: !selectedApkPath,
        channel: byId('provChannel').value,
        useRoot: byId('provUseRoot').checked,
        replaceStockMode,
        confirmed
      });
      showToast('NEXUS Launcher instalado como inicio', 'ok');
      await loadState();
    } catch (err) {
      provisionSteps.push({ step: 'error', status: 'error', detail: err.message });
      showToast(err.message, 'error');
      render();
    }
  };
  if (byId('btnRestoreStock')) byId('btnRestoreStock').onclick = async () => {
    const activeVm = state.vms.find((v) => v.id === selectedProvisionVmId);
    if (!activeVm?.stockLauncherPackage) return;
    try {
      await api.restoreStockLauncher({
        vmId: activeVm.id,
        serial: byId('provSerial').value.trim(),
        stockPackage: activeVm.stockLauncherPackage,
        mode: activeVm.replaceStockMode || 'disable'
      });
      showToast(`Launcher restaurado: ${activeVm.stockLauncherPackage}`, 'ok');
    } catch (err) { showToast(err.message, 'error'); }
  };
  if (byId('btnInstallBootAnim')) byId('btnInstallBootAnim').onclick = async () => {
    const serial = byId('provSerial')?.value.trim();
    const version = byId('bootAnimVersion')?.value || '9';
    const confirmed = Boolean(byId('bootAnimConfirm')?.checked);
    if (!confirmed) {
      return showToast('Marca la casilla de confirmación antes de instalar la bootanimation.', 'error');
    }
    try {
      showToast(`Instalando bootanimation Android ${version}…`);
      const res = await api.installBootAnimation({ serial, version, confirmed });
      adbOutput = `Bootanimation instalada: ${res.fileName} → ${res.targetPath} (reinicia la VM para verla)`;
      showToast(`Bootanimation Android ${res.version} instalada`, 'ok');
    } catch (err) {
      adbOutput = `Error bootanimation: ${err.message}`;
      showToast(err.message, 'error');
    }
    render();
  };
  if (byId('btnRestoreBootAnim')) byId('btnRestoreBootAnim').onclick = async () => {
    const serial = byId('provSerial')?.value.trim();
    const confirmed = Boolean(byId('bootAnimConfirm')?.checked);
    if (!confirmed) {
      return showToast('Marca la casilla de confirmación antes de restaurar la bootanimation.', 'error');
    }
    try {
      const res = await api.restoreBootAnimation({ serial, confirmed });
      adbOutput = `Bootanimation restaurada: ${res.output || 'listo'}`;
      showToast('Bootanimation original restaurada', 'ok');
    } catch (err) {
      adbOutput = `Error al restaurar: ${err.message}`;
      showToast(err.message, 'error');
    }
    render();
  };

  // Descargas, almacenamiento, sistema, logs
  if (byId('dlOpenFolderBtn')) byId('dlOpenFolderBtn').onclick = () => api.openFolder('');
  if (byId('stOpenFolderBtn')) byId('stOpenFolderBtn').onclick = () => api.openFolder('');
  if (byId('sysExportBtn')) byId('sysExportBtn').onclick = async () => {
    const res = await api.exportDiagnostics();
    if (res.saved) showToast('Diagnóstico JSON exportado', 'ok');
  };
  document.querySelectorAll('[data-logf]').forEach((b) => b.onclick = () => { logFilter = b.dataset.logf; render(); });
  if (byId('clearLogsBtn')) byId('clearLogsBtn').onclick = async () => {
    await api.clearLogs();
    showToast('Registro limpiado', 'ok');
    loadState();
  };

  // Actualizaciones
  if (byId('updOpenLatestBtn')) byId('updOpenLatestBtn').onclick = () => api.openExternal(state.latestReleaseUrl);
  if (byId('btnCheckUpd')) byId('btnCheckUpd').onclick = async () => {
    const ch = byId('updChannel').value;
    await api.saveSettings({ updateChannel: ch });
    try {
      const res = await api.checkUpdates(ch);
      updateStatusText = res.available
        ? `Nueva versión disponible: ${res.latestTag} (${res.htmlUrl})`
        : `Actualizado (v${res.currentVersion}) en canal ${ch}.`;
      showToast(res.available ? `Disponible ${res.latestTag}` : 'Estás al día', 'ok');
    } catch (err) {
      updateStatusText = `Error: ${err.message}`;
      showToast(err.message, 'error');
    }
    render();
  };

  // Configuración
  if (byId('saveCfg')) byId('saveCfg').onclick = async () => {
    await api.saveSettings({
      theme: byId('cfgTheme').value,
      language: byId('cfgLang').value,
      defaultHypervisor: byId('cfgHypervisor').value,
      stockLauncherAction: byId('cfgStockAction').value,
      vmwareVmrunPath: byId('cfgVmrunPath').value.trim(),
      vmwareVdiskPath: byId('cfgVdiskPath').value.trim(),
      vboxManagePath: byId('cfgVboxPath').value.trim(),
      adbPath: byId('cfgAdbPath').value.trim(),
      searchBackendUrl: byId('cfgSearch').value.trim(),
      keepVmsInBackground: Boolean(byId('cfgKeepBg').checked)
    });
    showToast('Configuración guardada', 'ok');
    loadState();
  };
  if (byId('reopenWizardBtn')) byId('reopenWizardBtn').onclick = () => switchTab('installer');

  // Créditos
  if (byId('credOpenRelease')) byId('credOpenRelease').onclick = () => api.openExternal(state.latestReleaseUrl);
  if (byId('credOpenVbox')) byId('credOpenVbox').onclick = () => api.openExternal(state.vboxDownloadsPage);
  document.querySelectorAll('[data-ext]').forEach((b) => b.onclick = () => api.openExternal(b.dataset.ext));
}

async function downloadVboxExe() {
  try {
    showToast('Descargando Oracle VirtualBox desde download.virtualbox.org…');
    const res = await api.vboxDownload({ component: 'windowsExe' });
    lastVboxExePath = res.filePath;
    delete progressMap['virtualbox-windowsExe'];
    showToast(`VirtualBox ${res.version} verificado (SHA-256).`, 'ok');
    if (confirm(`VirtualBox ${res.version} se descargó y verificó correctamente. ¿Quieres abrir el instalador oficial ahora?`)) {
      await api.vboxLaunchInstaller(res.filePath);
    }
    await loadState();
  } catch (err) {
    delete progressMap['virtualbox-windowsExe'];
    showToast(err.message, 'error');
    render();
  }
}

// Eventos globales (barra de título y sidebar)
document.querySelectorAll('#sidebarNav button').forEach((btn) => {
  btn.onclick = () => switchTab(btn.dataset.tab);
});
document.getElementById('tbVboxPill').onclick = () => switchTab('virtualbox');
document.getElementById('tbRefreshBtn').onclick = () => loadState().then(() => showToast('Estado actualizado', 'ok'));
document.getElementById('tbThemeBtn').onclick = async () => {
  if (!state) return;
  const next = state.settings.theme === 'light' ? 'dark' : 'light';
  await api.saveSettings({ theme: next });
  loadState();
};
document.getElementById('winMinBtn').onclick = () => api.winMinimize();
document.getElementById('winMaxBtn').onclick = () => api.winMaximizeToggle();
document.getElementById('winCloseBtn').onclick = () => api.winClose();

api.onMaximizedChanged((isMax) => {
  const icon = document.getElementById('winMaxIcon');
  if (!icon) return;
  icon.innerHTML = isMax
    ? '<path d="M3 4.5h5.5V10H3z" fill="none" stroke="currentColor" stroke-width="1.2"/><path d="M4.5 4.5V2.5h5V8H8.5" fill="none" stroke="currentColor" stroke-width="1.2"/>'
    : '<rect x="2" y="2" width="8" height="8" fill="none" stroke="currentColor" stroke-width="1.3"/>';
});

api.onProvisionStep((entry) => {
  provisionSteps.push(entry);
  const box = document.getElementById('provStepsBox');
  if (box) box.innerHTML = V.renderStepList(provisionSteps);
});

// Actualización in-place de barras de progreso para no perder foco ni campos del formulario
api.onDownloadProgress((prog) => {
  progressMap[prog.id] = prog;
  const slot = document.querySelector(`[data-progress-for="${prog.id}"]`);
  if (slot) {
    slot.innerHTML = V.renderProgressInner(prog);
  }
});

loadState({ initial: true });
