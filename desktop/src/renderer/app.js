let state = null;
let currentTab = 'dashboard';

const fmtBytes = (b) => `${((b || 0) / (1024 * 1024)).toFixed(1)} MB`;
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

async function loadState() {
  state = await window.nexusDesktop.getInitialState();
  document.body.classList.toggle('light', state.settings.theme === 'light');
  render();
}

function render() {
  const el = document.getElementById('content');
  if (!state) return;
  const hw = state.hardware;

  if (currentTab === 'dashboard') {
    el.innerHTML = `
      <h1>Panel principal</h1>
      <p class="subtitle">NEXUS Desktop v${esc(state.version)} · Administrador real de Android virtualizado (QEMU)</p>
      <div class="grid">
        <div class="card"><small>RAM total / libre</small><div class="kpi">${Math.round(hw.totalRamMb / 1024)} GB / ${Math.round(hw.freeRamMb / 1024)} GB</div></div>
        <div class="card"><small>Núcleos CPU</small><div class="kpi">${hw.cpuCores} · ${esc(hw.arch)}</div></div>
        <div class="card"><small>Virtualización</small><div class="kpi">${esc(hw.virtualization.accelerator.toUpperCase())}</div><div class="mono">${esc(hw.virtualization.label)}</div></div>
        <div class="card"><small>VMs registradas</small><div class="kpi">${state.vms.length}</div></div>
      </div>
      <div class="card">
        <h3>Recomendación según tu hardware</h3>
        <p>Perfil sugerido: <strong>${esc(hw.recommendations.recommendedProfile)}</strong> · Android ${esc(hw.recommendations.recommendedAndroidVersion)} · ${hw.recommendations.recommendedRamMb} MB RAM · ${hw.recommendations.recommendedCpuCores} núcleos.</p>
        ${hw.recommendations.notes.map((n) => `<p class="mono">• ${esc(n)}</p>`).join('')}
        ${!hw.qemuInstalled ? `<p><span class="badge warn">QEMU no detectado en PATH</span> Instala QEMU manualmente antes de iniciar una máquina virtual. NEXUS nunca instala controladores sin tu consentimiento.</p>` : `<p><span class="badge ok">QEMU disponible</span></p>`}
      </div>`;
    return;
  }

  if (currentTab === 'vms') {
    el.innerHTML = `
      <h1>Máquinas virtuales Android</h1>
      <p class="subtitle">Inicia, detén, configura o elimina tus instancias qcow2.</p>
      ${state.vms.length === 0 ? '<div class="card">Aún no hay máquinas virtuales. Usa el Asistente de instalación.</div>' : state.vms.map((vm) => `
        <div class="card">
          <div class="row" style="justify-content:space-between">
            <div><strong>${esc(vm.name)}</strong> <span class="badge ${vm.status === 'running' ? 'ok' : ''}">${esc(vm.status)}</span>
              <div class="mono">Android ${esc(vm.androidVersion)} · ${esc(vm.architecture)} · ${vm.ramMb} MB RAM · ${vm.cpuCores} CPU · ${vm.diskGb} GB · ${esc(vm.resolution)}</div>
            </div>
            <div class="row">
              ${vm.status === 'running'
                ? `<button class="btn secondary" data-stop="${esc(vm.id)}">Detener</button>`
                : `<button class="btn" data-start="${esc(vm.id)}">Iniciar</button>
                   <button class="btn secondary" data-iso="${esc(vm.id)}">Arrancar ISO</button>`}
              <button class="btn danger" data-del="${esc(vm.id)}" data-name="${esc(vm.name)}">Eliminar</button>
            </div>
          </div>
        </div>`).join('')}`;
    el.querySelectorAll('[data-start]').forEach((b) => b.onclick = async () => { await window.nexusDesktop.startVm(b.dataset.start); loadState(); });
    el.querySelectorAll('[data-iso]').forEach((b) => b.onclick = async () => { await window.nexusDesktop.startVm(b.dataset.iso, { bootFromIso: true }); loadState(); });
    el.querySelectorAll('[data-stop]').forEach((b) => b.onclick = async () => { await window.nexusDesktop.stopVm(b.dataset.stop); loadState(); });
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
        <h3>Crear nueva máquina virtual</h3>
        <label>Nombre</label><input id="vmName" value="NEXUS Android" required />
        <label>Imagen base</label>
        <select id="vmImage">${state.compatibleImages.map((i) => `<option value="${esc(i.id)}" data-ver="${esc(i.androidVersion)}" data-arch="${esc(i.architecture)}" data-ram="${i.recommendedRamMb}" data-cpu="${i.minCpuCores}" data-disk="${i.recommendedDiskGb}">${esc(i.name)} (${esc(i.architecture)})</option>`).join('')}</select>
        <label>Perfil</label>
        <select id="vmProfile"><option value="low_power">Bajo consumo</option><option value="balanced" selected>Equilibrado</option><option value="performance">Rendimiento</option></select>
        <label>RAM (MB)</label><input id="vmRam" type="number" min="1024" value="${hw.recommendations.recommendedRamMb}" />
        <label>Núcleos CPU</label><input id="vmCpu" type="number" min="1" max="${hw.cpuCores}" value="${hw.recommendations.recommendedCpuCores}" />
        <label>Disco virtual (GB)</label><input id="vmDisk" type="number" min="8" value="16" />
        <label>Resolución</label><select id="vmRes"><option>1024x600</option><option selected>1280x720</option><option>1600x900</option><option>1920x1080</option></select>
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
      try {
        await window.nexusDesktop.createVm({
          name: document.getElementById('vmName').value,
          imageId: opt.value,
          androidVersion: opt.dataset.ver,
          architecture: opt.dataset.arch,
          profile: document.getElementById('vmProfile').value,
          ramMb: Number(document.getElementById('vmRam').value),
          cpuCores: Number(document.getElementById('vmCpu').value),
          diskGb: Number(document.getElementById('vmDisk').value),
          resolution: document.getElementById('vmRes').value,
          isoPath
        });
        currentTab = 'vms';
        loadState();
      } catch (err) {
        alert(err.message);
      }
    };
    return;
  }

  if (currentTab === 'downloads') {
    el.innerHTML = `<h1>Descargas</h1><div class="card">${state.downloads.length === 0 ? 'No hay ISOs descargadas todavía.' : state.downloads.map((d) => `<div class="mono">${esc(d.fileName)} · ${esc(d.checksum?.reason || '')}</div>`).join('')}</div>`;
    return;
  }

  if (currentTab === 'storage') {
    const s = state.storage;
    el.innerHTML = `<h1>Almacenamiento</h1><div class="card"><div class="mono">Ruta: ${esc(s.storageDir)}</div><p>Discos VM: <strong>${fmtBytes(s.vmsBytes)}</strong> · Imágenes ISO: <strong>${fmtBytes(s.isosBytes)}</strong> · VMs: <strong>${s.vmCount}</strong></p></div>`;
    return;
  }

  if (currentTab === 'system') {
    el.innerHTML = `<h1>Información del sistema</h1><div class="card"><div class="mono">OS: ${esc(hw.platform)} ${esc(hw.osRelease)} (${esc(hw.arch)})<br>CPU: ${esc(hw.cpuModel)} (${hw.cpuCores} hilos)<br>RAM: ${hw.totalRamMb} MB (${hw.freeRamMb} MB libres)<br>Disco libre: ${hw.freeDiskGb ?? 'N/D'} GB<br>Virtualización: ${esc(hw.virtualization.label)}<br>QEMU: ${hw.qemuInstalled ? 'Instalado' : 'No detectado'} · qemu-img: ${hw.qemuImgInstalled ? 'Instalado' : 'No detectado'}</div></div>`;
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
      <label>URL de NEXUS Search Backend</label><input id="cfgSearch" value="${esc(state.settings.searchBackendUrl)}" />
      <div style="margin-top:16px"><button class="btn" id="saveCfg">Guardar cambios</button></div>
    </div>`;
    document.getElementById('cfgTheme').value = state.settings.theme;
    document.getElementById('cfgLang').value = state.settings.language;
    document.getElementById('saveCfg').onclick = async () => {
      await window.nexusDesktop.saveSettings({
        theme: document.getElementById('cfgTheme').value,
        language: document.getElementById('cfgLang').value,
        searchBackendUrl: document.getElementById('cfgSearch').value
      });
      loadState();
    };
  }
}

document.querySelectorAll('nav button').forEach((btn) => {
  btn.onclick = () => {
    document.querySelectorAll('nav button').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
    currentTab = btn.dataset.tab;
    render();
  };
});

loadState();
