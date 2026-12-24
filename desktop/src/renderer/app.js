let state = null;
let currentTab = 'dashboard';
let selectedProvisionVmId = '';
let selectedApkPath = null;
let provisionSteps = [];
let downloadProgress = null;

const fmtBytes = (b) => `${((b || 0) / (1024 * 1024)).toFixed(1)} MB`;
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function switchTab(tab) {
  currentTab = tab;
  document.querySelectorAll('nav button').forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
  render();
}

async function loadState() {
  state = await window.nexusDesktop.getInitialState();
  document.body.classList.toggle('light', state.settings.theme === 'light');
  if (!selectedProvisionVmId && state.vms.length > 0) {
    selectedProvisionVmId = state.vms[0].id;
  }
  render();
}

function renderStepList() {
  if (provisionSteps.length === 0) return '<div class="mono">Aún no se ha ejecutado ningún aprovisionamiento en esta sesión.</div>';
  return `<div class="step-list">${provisionSteps.map((s) => {
    const cls = s.status === 'done' ? 'ok' : s.status === 'warn' ? 'warn' : s.status === 'error' ? 'err' : '';
    return `<div class="step-item"><span><strong>${esc(s.step)}</strong> — ${esc(s.detail)}</span><span class="badge ${cls}">${esc(s.status)}</span></div>`;
  }).join('')}</div>`;
}

function render() {
  const el = document.getElementById('content');
  if (!state) return;
  const hw = state.hardware;

  if (currentTab === 'dashboard') {
    el.innerHTML = `
      <h1>Panel principal</h1>
      <p class="subtitle">NEXUS Desktop v${esc(state.version)} · Android virtual con QEMU (hipervisor propio) o VirtualBox + aprovisionamiento root de NEXUS Launcher</p>
      <div class="grid">
        <div class="card"><small>RAM total / libre</small><div class="kpi">${Math.round(hw.totalRamMb / 1024)} GB / ${Math.round(hw.freeRamMb / 1024)} GB</div></div>
        <div class="card"><small>Núcleos CPU</small><div class="kpi">${hw.cpuCores} · ${esc(hw.arch)}</div></div>
        <div class="card"><small>Virtualización</small><div class="kpi">${esc(hw.virtualization.accelerator.toUpperCase())}</div><div class="mono">${esc(hw.virtualization.label)}</div></div>
        <div class="card"><small>VMs registradas</small><div class="kpi">${state.vms.length}</div></div>
      </div>
      <div class="card">
        <h3>Motores y herramientas detectadas</h3>
        <div class="row">
          <span class="badge ${hw.qemuInstalled ? 'ok' : 'warn'}">QEMU propio: ${hw.qemuInstalled ? 'Listo' : 'No detectado'}</span>
          <span class="badge ${hw.effectiveVboxPath ? 'ok' : 'warn'}">VirtualBox: ${hw.effectiveVboxPath ? 'Listo' : 'No detectado'}</span>
          <span class="badge ${hw.effectiveAdbPath ? 'ok' : 'warn'}">ADB: ${hw.effectiveAdbPath ? 'Listo' : 'No detectado'}</span>
        </div>
        <p style="margin-top:12px">Perfil sugerido: <strong>${esc(hw.recommendations.recommendedProfile)}</strong> · Android ${esc(hw.recommendations.recommendedAndroidVersion)} · ${hw.recommendations.recommendedRamMb} MB RAM · ${hw.recommendations.recommendedCpuCores} núcleos.</p>
        ${hw.recommendations.notes.map((n) => `<p class="mono">• ${esc(n)}</p>`).join('')}
        <div class="row" style="margin-top:12px">
          <button class="btn" id="goWizard">Crear VM Android</button>
          <button class="btn secondary" id="goProvision">Aprovisionar NEXUS (Root)</button>
        </div>
      </div>`;
    document.getElementById('goWizard').onclick = () => switchTab('wizard');
    document.getElementById('goProvision').onclick = () => switchTab('provision');
    return;
  }

  if (currentTab === 'vms') {
    el.innerHTML = `
      <h1>Máquinas virtuales Android</h1>
      <p class="subtitle">Inicia, detén, aprovisiona NEXUS Launcher con root o elimina tus instancias QEMU / VirtualBox.</p>
      ${state.vms.length === 0 ? '<div class="card">Aún no hay máquinas virtuales. Usa el Asistente de instalación.</div>' : state.vms.map((vm) => `
        <div class="card">
          <div class="row" style="justify-content:space-between">
            <div>
              <strong>${esc(vm.name)}</strong>
              <span class="badge ${vm.status === 'running' ? 'ok' : ''}">${esc(vm.status)}</span>
              <span class="badge">${vm.hypervisor === 'virtualbox' ? 'VirtualBox' : 'QEMU propio'}</span>
              ${vm.nexusProvisioned ? '<span class="badge ok">NEXUS instalado</span>' : ''}
              <div class="mono">Android ${esc(vm.androidVersion)} · ${esc(vm.architecture)} · ${vm.ramMb} MB RAM · ${vm.cpuCores} CPU · ${vm.diskGb} GB · ADB :${esc(vm.adbPort || 5555)}</div>
              ${vm.stockLauncherPackage ? `<div class="mono">Launcher anterior guardado: ${esc(vm.stockLauncherPackage)} (${esc(vm.replaceStockMode)})</div>` : ''}
            </div>
            <div class="row">
              ${vm.status === 'running'
                ? `<button class="btn secondary" data-stop="${esc(vm.id)}">Detener</button>`
                : `<button class="btn" data-start="${esc(vm.id)}">Iniciar</button>
                   <button class="btn secondary" data-iso="${esc(vm.id)}">Arrancar ISO</button>`}
              <button class="btn secondary" data-prov="${esc(vm.id)}">Instalar NEXUS (Root)</button>
              <button class="btn danger" data-del="${esc(vm.id)}" data-name="${esc(vm.name)}">Eliminar</button>
            </div>
          </div>
        </div>`).join('')}`;
    el.querySelectorAll('[data-start]').forEach((b) => b.onclick = async () => {
      try { await window.nexusDesktop.startVm(b.dataset.start); loadState(); } catch (err) { alert(err.message); }
    });
    el.querySelectorAll('[data-iso]').forEach((b) => b.onclick = async () => {
      try { await window.nexusDesktop.startVm(b.dataset.iso, { bootFromIso: true }); loadState(); } catch (err) { alert(err.message); }
    });
    el.querySelectorAll('[data-stop]').forEach((b) => b.onclick = async () => {
      try { await window.nexusDesktop.stopVm(b.dataset.stop); loadState(); } catch (err) { alert(err.message); }
    });
    el.querySelectorAll('[data-prov]').forEach((b) => b.onclick = () => {
      selectedProvisionVmId = b.dataset.prov;
      switchTab('provision');
    });
    el.querySelectorAll('[data-del]').forEach((b) => b.onclick = async () => {
      if (confirm(`¿Eliminar definitivamente la máquina virtual "${b.dataset.name}" y su disco?`)) {
        await window.nexusDesktop.deleteVm(b.dataset.del, { confirmed: true, removeFiles: true });
        loadState();
      }
    });
    return;
  }

  if (currentTab === 'wizard') {
    el.innerHTML = `
      <h1>Asistente de instalación Android</h1>
      <p class="subtitle">${esc(state.catalogPolicy)}</p>
      <div class="card">
        <h3>Imágenes compatibles y verificadas</h3>
        ${state.compatibleImages.map((img) => `
          <div style="border-top:1px solid var(--line);padding:12px 0">
            <div class="row" style="justify-content:space-between">
              <div>
                <strong>${esc(img.name)}</strong> <span class="badge ${img.compatible ? 'ok' : 'warn'}">${esc(img.architecture)}</span>
                <div class="mono">Descarga ~${img.downloadSizeMb} MB · Disco ${img.recommendedDiskGb} GB · RAM mín ${img.minRamMb} MB · ${esc(img.project)}</div>
                <div class="mono">Checksum: ${img.checksum ? `${esc(img.checksumType)}: ${esc(img.checksum)}` : 'Verificar manualmente en la página oficial'}</div>
              </div>
              <button class="btn secondary" data-open="${esc(img.downloadSourcePage)}">Abrir fuente oficial</button>
            </div>
          </div>`).join('')}
      </div>
      <form id="vmForm" class="card">
        <h3>Crear nueva máquina virtual para NEXUS Launcher</h3>
        <label>Nombre</label><input id="vmName" value="NEXUS Android" required />
        <label>Hipervisor</label>
        <select id="vmHypervisor">
          <option value="qemu" ${state.settings.defaultHypervisor !== 'virtualbox' ? 'selected' : ''}>QEMU (Hipervisor propio: WHPX / KVM / TCG) ${hw.qemuInstalled ? '✓' : '— no detectado'}</option>
          <option value="virtualbox" ${state.settings.defaultHypervisor === 'virtualbox' ? 'selected' : ''}>Oracle VirtualBox ${hw.effectiveVboxPath ? '✓' : '— no detectado'}</option>
        </select>
        <label>Versión Android verificada</label>
        <select id="vmImage">${state.compatibleImages.map((i) => `<option value="${esc(i.id)}" data-ver="${esc(i.androidVersion)}" data-arch="${esc(i.architecture)}" data-ram="${i.recommendedRamMb}" data-cpu="${i.minCpuCores}" data-disk="${i.recommendedDiskGb}">${esc(i.name)} (${esc(i.architecture)})</option>`).join('')}</select>
        <label>Perfil</label>
        <select id="vmProfile"><option value="low_power">Bajo consumo</option><option value="balanced" selected>Equilibrado</option><option value="performance">Rendimiento</option></select>
        <label>RAM (MB)</label><input id="vmRam" type="number" min="1024" value="${hw.recommendations.recommendedRamMb}" />
        <label>Núcleos CPU</label><input id="vmCpu" type="number" min="1" max="${hw.cpuCores}" value="${hw.recommendations.recommendedCpuCores}" />
        <label>Disco virtual (GB)</label><input id="vmDisk" type="number" min="8" value="16" />
        <label>Puerto ADB local (NAT hostfwd)</label><input id="vmAdbPort" type="number" min="1024" max="65535" value="5555" />
        <label>Resolución</label><select id="vmRes"><option>1024x600</option><option selected>1280x720</option><option>1600x900</option><option>1920x1080</option></select>
        <label class="check-row"><input id="vmAutoProv" type="checkbox" ${state.settings.autoProvisionNexusOnInstall ? 'checked' : ''} /> Al terminar la instalación de Android, abrir el aprovisionador de NEXUS Launcher (root)</label>
        <label>Al instalar NEXUS Launcher, ¿qué hacer con el launcher por defecto de la VM?</label>
        <select id="vmReplaceMode">
          <option value="disable" ${state.settings.stockLauncherAction === 'disable' ? 'selected' : ''}>Desactivar launcher por defecto (reversible con root/ADB — recomendado)</option>
          <option value="uninstall_user0" ${state.settings.stockLauncherAction === 'uninstall_user0' ? 'selected' : ''}>Desinstalar launcher por defecto para usuario 0 (root)</option>
          <option value="keep" ${state.settings.stockLauncherAction === 'keep' ? 'selected' : ''}>Conservar ambos launchers</option>
        </select>
        <div class="row" style="margin-top:14px">
          <button type="button" class="btn secondary" id="pickIsoBtn">Seleccionar ISO local</button>
          <span id="isoLabel" class="mono">Sin ISO seleccionada</span>
        </div>
        <div style="margin-top:16px"><button type="submit" class="btn">Crear máquina virtual</button></div>
      </form>`;
    el.querySelectorAll('[data-open]').forEach((b) => b.onclick = () => window.nexusDesktop.openExternal(b.dataset.open));
    let isoPath = null;
    document.getElementById('pickIsoBtn').onclick = async () => {
      isoPath = await window.nexusDesktop.pickIso();
      document.getElementById('isoLabel').textContent = isoPath || 'Sin ISO seleccionada';
    };
    document.getElementById('vmForm').onsubmit = async (e) => {
      e.preventDefault();
      const opt = document.getElementById('vmImage').selectedOptions[0];
      const autoProv = document.getElementById('vmAutoProv').checked;
      try {
        const vm = await window.nexusDesktop.createVm({
          name: document.getElementById('vmName').value,
          hypervisor: document.getElementById('vmHypervisor').value,
          imageId: opt.value,
          androidVersion: opt.dataset.ver,
          architecture: opt.dataset.arch,
          profile: document.getElementById('vmProfile').value,
          ramMb: Number(document.getElementById('vmRam').value),
          cpuCores: Number(document.getElementById('vmCpu').value),
          diskGb: Number(document.getElementById('vmDisk').value),
          adbPort: Number(document.getElementById('vmAdbPort').value),
          resolution: document.getElementById('vmRes').value,
          autoProvisionOnInstall: autoProv,
          useRootForLauncherSwap: true,
          replaceStockMode: document.getElementById('vmReplaceMode').value,
          isoPath
        });
        selectedProvisionVmId = vm.id;
        switchTab(autoProv ? 'provision' : 'vms');
        loadState();
      } catch (err) {
        alert(err.message);
      }
    };
    return;
  }

  if (currentTab === 'provision') {
    const activeVm = state.vms.find((v) => v.id === selectedProvisionVmId) || null;
    const defaultSerial = activeVm ? `127.0.0.1:${activeVm.adbPort || 5555}` : '127.0.0.1:5555';
    el.innerHTML = `
      <h1>Aprovisionar NEXUS Launcher (Root en VM)</h1>
      <p class="subtitle">Descarga el APK oficial desde GitHub Releases, activa root dentro de tu VM Android, instala NEXUS Launcher y reemplaza el launcher por defecto de forma segura.</p>
      <div class="callout">
        <strong>Alcance y seguridad:</strong> los permisos de root se aplican únicamente dentro de la máquina virtual Android seleccionada (nunca en tu Windows). NEXUS guarda el nombre del launcher anterior para poder restaurarlo si lo necesitas.
      </div>
      <div class="card">
        <h3>1. Destino (VM Android o ADB local)</h3>
        <label>Máquina virtual registrada</label>
        <select id="provVm">
          <option value="">Conexión manual ADB</option>
          ${state.vms.map((vm) => `<option value="${esc(vm.id)}" ${vm.id === selectedProvisionVmId ? 'selected' : ''}>${esc(vm.name)} (${vm.hypervisor === 'virtualbox' ? 'VirtualBox' : 'QEMU'} · Android ${esc(vm.androidVersion)} · :${esc(vm.adbPort || 5555)})</option>`).join('')}
        </select>
        <label>Dirección / serial ADB</label>
        <div class="row">
          <input id="provSerial" value="${esc(defaultSerial)}" />
          <button class="btn secondary" id="btnListAdb" type="button">Detectar ADB</button>
        </div>
        <div id="adbDevicesOut" class="mono" style="margin-top:8px"></div>
      </div>

      <div class="card">
        <h3>2. APK de NEXUS Launcher</h3>
        <label>Canal de GitHub Releases</label>
        <select id="provChannel">
          <option value="stable" ${state.settings.updateChannel === 'stable' ? 'selected' : ''}>Stable</option>
          <option value="beta" ${state.settings.updateChannel === 'beta' ? 'selected' : ''}>Beta</option>
          <option value="development" ${state.settings.updateChannel === 'development' ? 'selected' : ''}>Development</option>
        </select>
        <div class="row" style="margin-top:12px">
          <button class="btn" id="btnDlApk" type="button">Descargar APK oficial (SHA-256)</button>
          <button class="btn secondary" id="btnPickApk" type="button">Usar APK local</button>
        </div>
        <div id="apkStatus" class="mono" style="margin-top:10px">${selectedApkPath ? `APK listo: ${esc(selectedApkPath)}` : 'Ningún APK seleccionado todavía (puedes descargarlo automáticamente al ejecutar).'}</div>
        ${downloadProgress ? `<div class="progress-bar"><div style="width:${downloadProgress.percent || 0}%"></div></div><div class="mono">${fmtBytes(downloadProgress.downloadedBytes)} / ${fmtBytes(downloadProgress.totalBytes)} (${downloadProgress.percent ?? 0}%)</div>` : ''}
      </div>

      <div class="card">
        <h3>3. Permisos de root y cambio de launcher</h3>
        <label class="check-row"><input id="provUseRoot" type="checkbox" checked /> Solicitar permisos de root en la VM Android (adb root / su)</label>
        <label>Acción sobre el launcher por defecto de la VM</label>
        <select id="provReplaceMode">
          <option value="disable" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'disable' ? 'selected' : ''}>Desactivar launcher por defecto (reversible — recomendado)</option>
          <option value="uninstall_user0" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'uninstall_user0' ? 'selected' : ''}>Desinstalar launcher por defecto para usuario 0 (root)</option>
          <option value="keep" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'keep' ? 'selected' : ''}>Conservar ambos y solo establecer NEXUS como inicio</option>
        </select>
        <label class="check-row"><input id="provConfirm" type="checkbox" /> Confirmo que deseo instalar NEXUS Launcher y reemplazar el launcher por defecto dentro de esta VM Android.</label>
        <div class="row" style="margin-top:14px">
          <button class="btn" id="btnRunProvision" type="button">Instalar y cambiar launcher ahora</button>
          ${activeVm?.stockLauncherPackage ? `<button class="btn secondary" id="btnRestoreStock" type="button">Restaurar ${esc(activeVm.stockLauncherPackage)}</button>` : ''}
        </div>
      </div>

      <div class="card">
        <h3>Progreso de ejecución</h3>
        <div id="provStepsBox">${renderStepList()}</div>
      </div>`;

    document.getElementById('provVm').onchange = (e) => {
      selectedProvisionVmId = e.target.value;
      render();
    };
    document.getElementById('btnListAdb').onclick = async () => {
      try {
        const list = await window.nexusDesktop.listAdbDevices();
        document.getElementById('adbDevicesOut').textContent = list.length === 0
          ? 'No hay dispositivos ADB conectados todavía. Inicia la VM y activa Depuración USB/ADB.'
          : list.map((d) => `${d.serial} (${d.state})`).join(' · ');
      } catch (err) {
        document.getElementById('adbDevicesOut').textContent = `Error: ${err.message}`;
      }
    };
    document.getElementById('btnPickApk').onclick = async () => {
      const picked = await window.nexusDesktop.pickApk();
      if (picked) {
        selectedApkPath = picked;
        render();
      }
    };
    document.getElementById('btnDlApk').onclick = async () => {
      const channel = document.getElementById('provChannel').value;
      document.getElementById('apkStatus').textContent = 'Consultando GitHub Releases y descargando APK...';
      try {
        const res = await window.nexusDesktop.downloadNexusApk({ channel });
        selectedApkPath = res.apkPath;
        downloadProgress = null;
        render();
      } catch (err) {
        downloadProgress = null;
        document.getElementById('apkStatus').textContent = `Error al descargar APK: ${err.message}`;
      }
    };
    document.getElementById('btnRunProvision').onclick = async () => {
      const replaceStockMode = document.getElementById('provReplaceMode').value;
      const confirmed = document.getElementById('provConfirm').checked;
      if (replaceStockMode !== 'keep' && !confirmed) {
        alert('Marca la casilla de confirmación antes de desactivar o desinstalar el launcher por defecto.');
        return;
      }
      provisionSteps = [];
      render();
      try {
        await window.nexusDesktop.provisionNexus({
          vmId: selectedProvisionVmId || null,
          serial: document.getElementById('provSerial').value.trim(),
          apkPath: selectedApkPath,
          downloadLatestApk: !selectedApkPath,
          channel: document.getElementById('provChannel').value,
          useRoot: document.getElementById('provUseRoot').checked,
          replaceStockMode,
          confirmed
        });
        await loadState();
      } catch (err) {
        provisionSteps.push({ step: 'error', status: 'error', detail: err.message });
        render();
      }
    };
    const restoreBtn = document.getElementById('btnRestoreStock');
    if (restoreBtn && activeVm?.stockLauncherPackage) {
      restoreBtn.onclick = async () => {
        try {
          await window.nexusDesktop.restoreStockLauncher({
            vmId: activeVm.id,
            serial: document.getElementById('provSerial').value.trim(),
            stockPackage: activeVm.stockLauncherPackage,
            mode: activeVm.replaceStockMode || 'disable'
          });
          alert(`Launcher restaurado: ${activeVm.stockLauncherPackage}`);
        } catch (err) {
          alert(`Error al restaurar: ${err.message}`);
        }
      };
    }
    return;
  }

  if (currentTab === 'downloads') {
    el.innerHTML = `<h1>Descargas</h1><div class="card">${state.downloads.length === 0 ? 'No hay ISOs ni APKs descargados todavía.' : state.downloads.map((d) => `<div class="mono">${esc(d.fileName)} · ${esc(d.checksum?.reason || '')}</div>`).join('')}</div>`;
    return;
  }

  if (currentTab === 'storage') {
    const s = state.storage;
    el.innerHTML = `<h1>Almacenamiento</h1><div class="card"><div class="mono">Ruta: ${esc(s.storageDir)}</div><p>Discos VM: <strong>${fmtBytes(s.vmsBytes)}</strong> · Imágenes ISO: <strong>${fmtBytes(s.isosBytes)}</strong> · VMs: <strong>${s.vmCount}</strong></p></div>`;
    return;
  }

  if (currentTab === 'system') {
    el.innerHTML = `<h1>Información del sistema</h1><div class="card"><div class="mono">OS: ${esc(hw.platform)} ${esc(hw.osRelease)} (${esc(hw.arch)})<br>CPU: ${esc(hw.cpuModel)} (${hw.cpuCores} hilos)<br>RAM: ${hw.totalRamMb} MB (${hw.freeRamMb} MB libres)<br>Disco libre: ${hw.freeDiskGb ?? 'N/D'} GB<br>Virtualización: ${esc(hw.virtualization.label)}<br>QEMU: ${hw.qemuInstalled ? esc(hw.qemuPath) : 'No detectado'}<br>VirtualBox: ${hw.effectiveVboxPath ? esc(hw.effectiveVboxPath) : 'No detectado'}<br>ADB: ${hw.effectiveAdbPath ? esc(hw.effectiveAdbPath) : 'No detectado'}</div></div>`;
    return;
  }

  if (currentTab === 'logs') {
    el.innerHTML = `<h1>Registro de errores y eventos</h1><div class="card">${state.logs.length === 0 ? 'Sin eventos.' : state.logs.slice().reverse().map((l) => `<div class="mono">[${esc(l.timestamp)}] ${esc(l.level.toUpperCase())}: ${esc(l.message)}</div>`).join('')}</div>`;
    return;
  }

  if (currentTab === 'updates') {
    el.innerHTML = `<h1>Actualizaciones</h1><div class="card"><label>Canal</label><select id="updChannel"><option value="stable">Stable</option><option value="beta">Beta</option><option value="development">Development</option></select><div style="margin-top:12px"><button class="btn" id="btnCheckUpd">Comprobar en GitHub Releases</button></div><p id="updOut" class="mono"></p></div>`;
    document.getElementById('updChannel').value = state.settings.updateChannel;
    document.getElementById('btnCheckUpd').onclick = async () => {
      const ch = document.getElementById('updChannel').value;
      await window.nexusDesktop.saveSettings({ updateChannel: ch });
      try {
        const res = await window.nexusDesktop.checkUpdates(ch);
        document.getElementById('updOut').textContent = res.available ? `Nueva versión disponible: ${res.latestTag}` : `Actualizado (${res.currentVersion}) en canal ${ch}.`;
      } catch (err) {
        document.getElementById('updOut').textContent = `Error: ${err.message}`;
      }
    };
    return;
  }

  if (currentTab === 'settings') {
    el.innerHTML = `<h1>Configuración</h1><div class="card">
      <label>Tema</label><select id="cfgTheme"><option value="dark">Oscuro</option><option value="light">Claro</option></select>
      <label>Idioma</label><select id="cfgLang"><option value="es">Español</option><option value="en">English</option></select>
      <label>Hipervisor predeterminado</label><select id="cfgHypervisor"><option value="qemu">QEMU (propio)</option><option value="virtualbox">Oracle VirtualBox</option></select>
      <label>Acción por defecto sobre launcher stock</label><select id="cfgStockAction"><option value="disable">Desactivar (reversible)</option><option value="uninstall_user0">Desinstalar (usuario 0, root)</option><option value="keep">Conservar</option></select>
      <label>Ruta personalizada de VBoxManage.exe (opcional)</label><input id="cfgVboxPath" value="${esc(state.settings.vboxManagePath || '')}" placeholder="Detección automática" />
      <label>Ruta personalizada de adb.exe (opcional)</label><input id="cfgAdbPath" value="${esc(state.settings.adbPath || '')}" placeholder="Detección automática" />
      <label>URL de NEXUS Search Backend</label><input id="cfgSearch" value="${esc(state.settings.searchBackendUrl)}" />
      <div style="margin-top:16px"><button class="btn" id="saveCfg">Guardar cambios</button></div>
    </div>`;
    document.getElementById('cfgTheme').value = state.settings.theme;
    document.getElementById('cfgLang').value = state.settings.language;
    document.getElementById('cfgHypervisor').value = state.settings.defaultHypervisor || 'qemu';
    document.getElementById('cfgStockAction').value = state.settings.stockLauncherAction || 'disable';
    document.getElementById('saveCfg').onclick = async () => {
      await window.nexusDesktop.saveSettings({
        theme: document.getElementById('cfgTheme').value,
        language: document.getElementById('cfgLang').value,
        defaultHypervisor: document.getElementById('cfgHypervisor').value,
        stockLauncherAction: document.getElementById('cfgStockAction').value,
        vboxManagePath: document.getElementById('cfgVboxPath').value.trim(),
        adbPath: document.getElementById('cfgAdbPath').value.trim(),
        searchBackendUrl: document.getElementById('cfgSearch').value.trim()
      });
      loadState();
    };
  }
}

document.querySelectorAll('nav button').forEach((btn) => {
  btn.onclick = () => switchTab(btn.dataset.tab);
});

window.nexusDesktop.onProvisionStep((entry) => {
  provisionSteps.push(entry);
  const box = document.getElementById('provStepsBox');
  if (box) box.innerHTML = renderStepList();
});

window.nexusDesktop.onDownloadProgress((prog) => {
  if (prog.id === 'nexus-launcher-apk') {
    downloadProgress = prog;
    if (currentTab === 'provision') render();
  }
});

loadState();
