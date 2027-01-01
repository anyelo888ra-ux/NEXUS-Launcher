'use strict';

window.NEXUS_VIEWS = (() => {
  const fmtBytes = (b) => {
    const val = Number(b || 0);
    if (val >= 1024 * 1024 * 1024) return `${(val / (1024 * 1024 * 1024)).toFixed(2)} GB`;
    return `${(val / (1024 * 1024)).toFixed(1)} MB`;
  };
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[c]));

  function renderStepList(provisionSteps) {
    if (!provisionSteps.length) {
      return '<div class="mono">Aún no se ha ejecutado ningún aprovisionamiento en esta sesión.</div>';
    }
    return `<div class="step-list">${provisionSteps.map((s) => {
      const cls = s.status === 'done' ? 'ok' : s.status === 'warn' ? 'warn' : s.status === 'error' ? 'err' : 'info';
      return `<div class="step-item"><span><strong>${esc(s.step)}</strong> — ${esc(s.detail)}</span><span class="badge ${cls}">${esc(s.status)}</span></div>`;
    }).join('')}</div>`;
  }

  function renderProgressBar(prog) {
    if (!prog) return '';
    return `
      <div class="progress-bar"><div style="width:${Number(prog.percent || 0)}%"></div></div>
      <div class="mono" style="margin-top:4px">${fmtBytes(prog.downloadedBytes)} / ${fmtBytes(prog.totalBytes)} (${prog.percent ?? 0}%)</div>`;
  }

  function renderDashboard(ctx) {
    const { state } = ctx;
    const hw = state.hardware;
    const vboxOk = Boolean(hw.effectiveVboxPath);
    const runningCount = state.vms.filter((v) => v.status === 'running').length;

    return `
      <div class="hero-banner">
        <div>
          <div class="hero-tag">● NEXUS Ecosystem · ${esc(state.latestReleaseTag || 'v2.0.0-dev.2')}</div>
          <h1>Bienvenido a NEXUS Desktop</h1>
          <p>Administra e instala Android virtual usando exclusivamente <strong>Oracle VirtualBox</strong>, aprovisiona <strong>NEXUS Launcher</strong> con permisos root dentro de la VM y controla snapshots desde una interfaz moderna.</p>
        </div>
        <div class="row">
          <button class="btn" id="heroWizardBtn">Abrir Asistente NEXUS</button>
          <button class="btn secondary" id="heroVboxBtn">${vboxOk ? 'Gestionar VirtualBox' : 'Instalar VirtualBox'}</button>
        </div>
      </div>

      ${!vboxOk ? `
        <div class="callout">
          <strong>Acción recomendada:</strong> Oracle VirtualBox no se detectó en este equipo. Puedes descargarlo e instalarlo directamente desde la sección <strong>Motor VirtualBox</strong> (fuente oficial: virtualbox.org/wiki/Downloads) con verificación SHA-256.
        </div>` : ''}

      <div class="grid">
        <div class="card compact">
          <small>Oracle VirtualBox</small>
          <div class="kpi">${vboxOk ? esc(hw.vboxVersion || 'Listo') : 'No instalado'}</div>
          <div class="kpi-sub">${vboxOk ? `${hw.vboxExtPacks?.length || 0} Extension Pack(s)` : 'Requerido para iniciar VMs'}</div>
        </div>
        <div class="card compact">
          <small>Memoria RAM</small>
          <div class="kpi">${Math.round(hw.totalRamMb / 1024)} GB</div>
          <div class="kpi-sub">${Math.round(hw.freeRamMb / 1024)} GB libres ahora</div>
        </div>
        <div class="card compact">
          <small>Procesador y VT-x</small>
          <div class="kpi">${hw.cpuCores} hilos</div>
          <div class="kpi-sub">${esc(hw.virtualization.supported ? 'VT-x / AMD-V listo' : 'Revisar BIOS/UEFI')} · ${esc(hw.arch)}</div>
        </div>
        <div class="card compact">
          <small>Máquinas virtuales</small>
          <div class="kpi">${state.vms.length}</div>
          <div class="kpi-sub">${runningCount} en ejecución · ADB ${hw.effectiveAdbPath ? '✓' : 'no detectado'}</div>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>Configuración recomendada para tu PC</h3>
          <div class="row" style="margin-bottom:10px">
            <span class="badge info">Perfil: ${esc(hw.recommendations.recommendedProfile)}</span>
            <span class="badge ok">Android ${esc(hw.recommendations.recommendedAndroidVersion)}</span>
            <span class="badge">${hw.recommendations.recommendedRamMb} MB RAM</span>
            <span class="badge">${hw.recommendations.recommendedCpuCores} CPU</span>
          </div>
          ${hw.recommendations.notes.length
            ? hw.recommendations.notes.map((n) => `<div class="mono" style="margin:5px 0">• ${esc(n)}</div>`).join('')
            : '<div class="mono">Tu hardware cumple todos los requisitos recomendados para VirtualBox + Android.</div>'}
        </div>
        <div class="card">
          <h3>Accesos rápidos</h3>
          <div class="row" style="margin-top:8px">
            <button class="btn secondary sm" id="qaVms">Ver VMs (${state.vms.length})</button>
            <button class="btn secondary sm" id="qaProvision">Instalar Launcher (Root)</button>
            <button class="btn secondary sm" id="qaRelease">Release ${esc(state.latestReleaseTag)}</button>
            <button class="btn secondary sm" id="qaCredits">Créditos y licencias</button>
          </div>
          <div class="mono" style="margin-top:14px">Última versión publicada: ${esc(state.latestReleaseUrl)}</div>
        </div>
      </div>`;
  }

  function renderInstallerWizard(ctx) {
    const { state, wizard, progressMap } = ctx;
    const hw = state.hardware;
    const vboxOk = Boolean(hw.effectiveVboxPath);
    const steps = [
      { n: 1, label: 'VirtualBox' },
      { n: 2, label: 'Android VM' },
      { n: 3, label: 'NEXUS APK' },
      { n: 4, label: 'Finalizar' }
    ];

    const stepperHtml = `
      <div class="wizard-stepper">
        ${steps.map((s) => `
          <div class="wiz-step ${wizard.step === s.n ? 'active' : wizard.step > s.n ? 'done' : ''}" data-wiz-step="${s.n}">
            <div class="num">${wizard.step > s.n ? '✓' : s.n}</div>
            <span>${esc(s.label)}</span>
          </div>`).join('')}
      </div>`;

    let body = '';
    if (wizard.step === 1) {
      body = `
        <div class="card">
          <h2>Paso 1 · Motor Oracle VirtualBox</h2>
          <p class="subtitle">NEXUS Desktop usa exclusivamente Oracle VirtualBox para garantizar estabilidad, snapshots y redirección NAT de ADB en Windows 10/11.</p>
          <div class="row" style="margin-bottom:12px">
            <span class="badge ${vboxOk ? 'ok' : 'warn'}">VirtualBox: ${vboxOk ? esc(hw.vboxVersion || 'Detectado') : 'No instalado'}</span>
            <span class="badge ${hw.effectiveAdbPath ? 'ok' : 'warn'}">ADB: ${hw.effectiveAdbPath ? 'Listo' : 'Opcional (recomendado para root)'}</span>
            <span class="badge ${hw.virtualization.supported ? 'ok' : 'warn'}">${esc(hw.virtualization.label)}</span>
          </div>
          ${!vboxOk ? `
            <div class="callout">
              Descarga e instala VirtualBox desde el servidor oficial de Oracle (<strong>download.virtualbox.org</strong>) con verificación automática de SHA-256.
            </div>
            <div class="row">
              <button class="btn" id="wizDlVbox">Descargar VirtualBox oficial</button>
              <button class="btn secondary" id="wizOpenVboxWeb">Abrir virtualbox.org/wiki/Downloads</button>
              <button class="btn secondary" id="wizRefresh">Ya lo instalé, refrescar</button>
            </div>
            ${renderProgressBar(progressMap['virtualbox-windowsExe'])}
          ` : `
            <div class="callout ok">Oracle VirtualBox está listo en <strong>${esc(hw.effectiveVboxPath)}</strong>. Puedes continuar al siguiente paso.</div>
          `}
          <div class="row" style="margin-top:18px; justify-content:flex-end">
            <button class="btn" id="wizNext1">Continuar a Android VM →</button>
          </div>
        </div>`;
    } else if (wizard.step === 2) {
      body = `
        <div class="card">
          <h2>Paso 2 · Configurar tu máquina virtual Android</h2>
          <div class="form-grid">
            <div><label>Nombre de la VM</label><input id="wizVmName" value="${esc(wizard.vmName)}" /></div>
            <div><label>Imagen Android verificada</label>
              <select id="wizImage">
                ${state.compatibleImages.map((img) => `<option value="${esc(img.id)}" data-ver="${esc(img.androidVersion)}" data-arch="${esc(img.architecture)}" ${wizard.imageId === img.id ? 'selected' : ''}>${esc(img.name)} (${esc(img.architecture)})</option>`).join('')}
              </select>
            </div>
            <div><label>Perfil de rendimiento</label>
              <select id="wizProfile">
                <option value="low_power" ${wizard.profile === 'low_power' ? 'selected' : ''}>Bajo consumo (2 GB RAM · 2 CPU)</option>
                <option value="balanced" ${wizard.profile === 'balanced' ? 'selected' : ''}>Equilibrado (3 GB RAM · 2 CPU)</option>
                <option value="performance" ${wizard.profile === 'performance' ? 'selected' : ''}>Rendimiento (4 GB RAM · 4 CPU)</option>
              </select>
            </div>
            <div><label>RAM (MB)</label><input id="wizRam" type="number" min="1024" value="${esc(wizard.ramMb)}" /></div>
            <div><label>Núcleos CPU</label><input id="wizCpu" type="number" min="1" max="${hw.cpuCores}" value="${esc(wizard.cpuCores)}" /></div>
            <div><label>Disco virtual VDI (GB)</label><input id="wizDisk" type="number" min="8" value="${esc(wizard.diskGb)}" /></div>
            <div><label>Puerto ADB local (NAT)</label><input id="wizAdbPort" type="number" min="1024" max="65535" value="${esc(wizard.adbPort)}" /></div>
            <div><label>Resolución de pantalla</label>
              <select id="wizRes">
                ${['1024x600', '1280x720', '1600x900', '1920x1080'].map((r) => `<option ${wizard.resolution === r ? 'selected' : ''}>${r}</option>`).join('')}
              </select>
            </div>
          </div>
          <div class="row" style="margin-top:14px">
            <button type="button" class="btn secondary" id="wizPickIso">Seleccionar ISO Android local</button>
            <span class="mono">${wizard.isoPath ? esc(wizard.isoPath) : 'Sin ISO seleccionada (puedes añadirla después)'}</span>
          </div>
          <div class="between" style="margin-top:18px">
            <button class="btn secondary" id="wizPrev2">← Atrás</button>
            <button class="btn" id="wizNext2">Continuar a NEXUS APK →</button>
          </div>
        </div>`;
    } else if (wizard.step === 3) {
      body = `
        <div class="card">
          <h2>Paso 3 · NEXUS Launcher (${esc(state.latestReleaseTag)})</h2>
          <p class="subtitle">Al iniciar Android en VirtualBox, NEXUS Desktop descargará o usará tu APK, activará root dentro de la VM y reemplazará el launcher por defecto de forma reversible.</p>
          <div class="form-grid">
            <div>
              <label>Canal de GitHub Releases</label>
              <select id="wizChannel">
                <option value="development" ${wizard.channel === 'development' ? 'selected' : ''}>Development (incluye ${esc(state.latestReleaseTag)})</option>
                <option value="beta" ${wizard.channel === 'beta' ? 'selected' : ''}>Beta</option>
                <option value="stable" ${wizard.channel === 'stable' ? 'selected' : ''}>Stable</option>
              </select>
            </div>
            <div>
              <label>Acción sobre el launcher por defecto</label>
              <select id="wizReplaceMode">
                <option value="disable" ${wizard.replaceStockMode === 'disable' ? 'selected' : ''}>Desactivar (reversible — recomendado)</option>
                <option value="uninstall_user0" ${wizard.replaceStockMode === 'uninstall_user0' ? 'selected' : ''}>Desinstalar usuario 0 (root)</option>
                <option value="keep" ${wizard.replaceStockMode === 'keep' ? 'selected' : ''}>Conservar ambos launchers</option>
              </select>
            </div>
          </div>
          <div class="row" style="margin-top:14px">
            <button class="btn secondary" id="wizDlApk">Descargar APK oficial</button>
            <button class="btn secondary" id="wizPickApk">Usar APK local</button>
            <button class="btn ghost" id="wizOpenRelease">Ver ${esc(state.latestReleaseTag)}</button>
          </div>
          <div class="mono" style="margin-top:8px">${ctx.selectedApkPath ? `APK seleccionado: ${esc(ctx.selectedApkPath)}` : 'Opcional: se puede descargar automáticamente en la pestaña Launcher (Root).'}</div>
          ${renderProgressBar(progressMap['nexus-launcher-apk'])}
          <label class="check-row"><input id="wizAutoProv" type="checkbox" ${wizard.autoProvisionOnInstall ? 'checked' : ''} /> Abrir automáticamente el aprovisionador de NEXUS Launcher al crear la VM</label>
          <div class="between" style="margin-top:18px">
            <button class="btn secondary" id="wizPrev3">← Atrás</button>
            <button class="btn" id="wizNext3">Revisar y crear →</button>
          </div>
        </div>`;
    } else {
      body = `
        <div class="card">
          <h2>Paso 4 · Resumen de instalación</h2>
          <p class="subtitle">Todo listo para registrar tu máquina virtual en Oracle VirtualBox y completar el asistente integrado de NEXUS Desktop.</p>
          <div class="step-list">
            <div class="step-item"><span><strong>Hipervisor</strong></span><span class="badge info">Oracle VirtualBox ${esc(hw.vboxVersion || '(no detectado)')}</span></div>
            <div class="step-item"><span><strong>Nombre de VM</strong></span><span class="mono">${esc(wizard.vmName)}</span></div>
            <div class="step-item"><span><strong>Recursos</strong></span><span class="mono">${wizard.ramMb} MB RAM · ${wizard.cpuCores} CPU · ${wizard.diskGb} GB VDI · ${esc(wizard.resolution)}</span></div>
            <div class="step-item"><span><strong>Red / ADB</strong></span><span class="mono">NAT 127.0.0.1:${esc(wizard.adbPort)} → 5555</span></div>
            <div class="step-item"><span><strong>ISO Android</strong></span><span class="mono">${wizard.isoPath ? esc(wizard.isoPath) : 'Ninguna adjunta aún'}</span></div>
            <div class="step-item"><span><strong>Cambio de launcher</strong></span><span class="badge ok">${esc(wizard.replaceStockMode)}</span></div>
          </div>
          ${!vboxOk ? '<div class="callout">Instala primero Oracle VirtualBox en el Paso 1 para poder crear la VM automáticamente.</div>' : ''}
          <div class="between" style="margin-top:18px">
            <button class="btn secondary" id="wizPrev4">← Atrás</button>
            <button class="btn" id="wizFinishBtn" ${!vboxOk ? 'disabled' : ''}>Crear VM en VirtualBox y finalizar</button>
          </div>
        </div>`;
    }

    return `
      <h1>Asistente de instalación NEXUS</h1>
      <p class="subtitle">Instalador interactivo integrado de NEXUS Desktop + Oracle VirtualBox.</p>
      ${stepperHtml}
      ${body}`;
  }

  function renderVirtualBoxHub(ctx) {
    const { state, vboxRelease, lastVboxExePath, lastExtPackPath, progressMap } = ctx;
    const hw = state.hardware;
    const vboxOk = Boolean(hw.effectiveVboxPath);

    return `
      <h1>Motor Oracle VirtualBox</h1>
      <p class="subtitle">NEXUS Desktop utiliza exclusivamente Oracle VirtualBox. Aquí puedes detectar, descargar con verificación SHA-256 oficial, instalar y abrir VirtualBox.</p>

      <div class="grid-2">
        <div class="card">
          <h3>Estado local</h3>
          <div class="row" style="margin:8px 0 12px">
            <span class="badge ${vboxOk ? 'ok' : 'warn'}">${vboxOk ? 'Instalado' : 'No detectado'}</span>
            ${hw.vboxVersion ? `<span class="badge info">v${esc(hw.vboxVersion)}</span>` : ''}
          </div>
          <div class="mono">VBoxManage: ${hw.effectiveVboxPath ? esc(hw.effectiveVboxPath) : 'No encontrado en el sistema'}</div>
          <div class="mono" style="margin-top:6px">Virtualización: ${esc(hw.virtualization.label)}</div>
          <div class="mono" style="margin-top:6px">Extension Packs: ${hw.vboxExtPacks?.length ? hw.vboxExtPacks.map((p) => `${esc(p.name)} (${esc(p.version)})`).join(', ') : 'Ninguno instalado'}</div>
          <div class="row" style="margin-top:14px">
            <button class="btn secondary sm" id="vboxRefreshBtn">Refrescar</button>
            ${vboxOk ? '<button class="btn sm" id="vboxOpenGuiBtn">Abrir VirtualBox GUI</button>' : ''}
            <button class="btn ghost sm" id="vboxOpenWebBtn">virtualbox.org/wiki/Downloads ↗</button>
          </div>
        </div>

        <div class="card">
          <h3>Última versión oficial (Oracle)</h3>
          <p class="subtitle" style="margin-bottom:10px">Consulta en vivo <code>LATEST-STABLE.TXT</code> y <code>SHA256SUMS</code> directamente desde <code>download.virtualbox.org</code>.</p>
          <button class="btn sm" id="vboxCheckLatestBtn">Consultar última versión oficial</button>
          ${vboxRelease ? `
            <div style="margin-top:12px">
              <div class="row"><span class="badge info">VirtualBox ${esc(vboxRelease.version)}</span><span class="badge ${vboxRelease.live ? 'ok' : 'warn'}">${vboxRelease.live ? 'Verificado en vivo' : 'Modo sin conexión'}</span></div>
              ${vboxRelease.windowsExe ? `<div class="mono" style="margin-top:8px">Windows EXE: ${esc(vboxRelease.windowsExe.fileName)}<br>SHA-256: ${esc(vboxRelease.windowsExe.sha256 || 'No disponible offline')}</div>` : ''}
              ${vboxRelease.extPack ? `<div class="mono" style="margin-top:8px">Extension Pack: ${esc(vboxRelease.extPack.fileName)}<br>SHA-256: ${esc(vboxRelease.extPack.sha256 || 'No disponible offline')}</div>` : ''}
            </div>
          ` : '<div class="mono" style="margin-top:10px">Pulsa el botón para consultar la versión oficial más reciente.</div>'}
        </div>
      </div>

      <div class="card">
        <h3>Descargar e instalar componentes oficiales</h3>
        <div class="row">
          <button class="btn" id="vboxDlExeBtn">Descargar VirtualBox Windows (.exe)</button>
          ${lastVboxExePath ? '<button class="btn secondary" id="vboxRunExeBtn">Ejecutar instalador descargado</button>' : ''}
          <button class="btn secondary" id="vboxDlExtBtn">Descargar Extension Pack (.vbox-extpack)</button>
        </div>
        ${renderProgressBar(progressMap['virtualbox-windowsExe'])}
        ${renderProgressBar(progressMap['virtualbox-extPack'])}
        ${lastVboxExePath ? `<div class="mono" style="margin-top:8px">Instalador listo: ${esc(lastVboxExePath)}</div>` : ''}
        ${lastExtPackPath ? `
          <div class="snap-panel">
            <div class="mono">Extension Pack listo: ${esc(lastExtPackPath)}</div>
            <label class="check-row"><input id="extPackAccept" type="checkbox" /> Acepto la licencia de uso personal/evaluación de Oracle VirtualBox (PUEL) para instalar el Extension Pack.</label>
            <button class="btn secondary sm" id="vboxInstallExtBtn">Instalar Extension Pack con VBoxManage</button>
          </div>` : ''}
      </div>

      <div class="callout info">
        <strong>Créditos:</strong> Oracle VM VirtualBox es desarrollado por Oracle Corporation. El instalador oficial se obtiene directamente desde <strong>https://www.virtualbox.org/wiki/Downloads</strong> y se valida por SHA-256 antes de ejecutarse.
      </div>`;
  }

  function renderVms(ctx) {
    const { state, activeSnapVmId, snapshots } = ctx;
    return `
      <div class="between" style="margin-bottom:14px">
        <div>
          <h1>Máquinas virtuales (VirtualBox)</h1>
          <p class="subtitle" style="margin-bottom:0">Gestiona tus dispositivos Android virtuales, snapshots, energía y aprovisionamiento de NEXUS Launcher.</p>
        </div>
        <button class="btn" id="vmsNewBtn">+ Nueva VM Android</button>
      </div>
      ${state.vms.length === 0 ? `
        <div class="card">
          <h3>Sin máquinas virtuales todavía</h3>
          <p class="subtitle">Usa el Asistente NEXUS para crear tu primera máquina virtual Android en Oracle VirtualBox.</p>
          <button class="btn sm" id="vmsEmptyWizard">Ir al Asistente NEXUS</button>
        </div>` : state.vms.map((vm) => `
        <div class="card">
          <div class="between">
            <div>
              <div class="row">
                <strong>${esc(vm.name)}</strong>
                <span class="badge ${vm.status === 'running' ? 'ok' : ''}">${vm.status === 'running' ? 'En ejecución' : 'Detenida'}</span>
                <span class="badge info">VirtualBox</span>
                ${vm.nexusProvisioned ? '<span class="badge ok">NEXUS instalado</span>' : ''}
              </div>
              <div class="mono" style="margin-top:6px">Android ${esc(vm.androidVersion)} · ${esc(vm.architecture)} · ${vm.ramMb} MB RAM · ${vm.cpuCores} CPU · ${vm.diskGb} GB VDI · ${esc(vm.resolution || '1280x720')} · ADB :${esc(vm.adbPort || 5555)}</div>
              ${vm.stockLauncherPackage ? `<div class="mono" style="margin-top:3px">Launcher anterior guardado: ${esc(vm.stockLauncherPackage)} (${esc(vm.replaceStockMode)})</div>` : ''}
            </div>
            <div class="row">
              ${vm.status === 'running'
                ? `<button class="btn secondary sm" data-pause="${esc(vm.id)}">Pausar</button>
                   <button class="btn secondary sm" data-resume="${esc(vm.id)}">Reanudar</button>
                   <button class="btn secondary sm" data-stop="${esc(vm.id)}">Apagar</button>
                   <button class="btn danger sm" data-force="${esc(vm.id)}">Forzar</button>`
                : `<button class="btn sm" data-start="${esc(vm.id)}">Iniciar</button>
                   <button class="btn secondary sm" data-iso="${esc(vm.id)}">Arrancar ISO</button>`}
              <button class="btn secondary sm" data-snaps="${esc(vm.id)}">Snapshots</button>
              <button class="btn secondary sm" data-prov="${esc(vm.id)}">Launcher (Root)</button>
              <button class="btn ghost sm" data-folder="${esc(vm.id)}">Carpeta</button>
              <button class="btn danger sm" data-del="${esc(vm.id)}" data-name="${esc(vm.name)}">Eliminar</button>
            </div>
          </div>
          ${activeSnapVmId === vm.id ? `
            <div class="snap-panel">
              <div class="between" style="margin-bottom:8px">
                <h3>Snapshots de ${esc(vm.name)}</h3>
                <button class="btn ghost sm" id="closeSnapsBtn">Cerrar</button>
              </div>
              <div class="row">
                <input id="snapNameInput" placeholder="Nombre (ej. antes-de-nexus)" style="max-width:260px" />
                <button class="btn sm" id="takeSnapBtn" data-vm="${esc(vm.id)}">Crear snapshot</button>
              </div>
              <div class="step-list">
                ${snapshots.length ? snapshots.map((s) => `
                  <div class="step-item">
                    <span><strong>${esc(s.name)}</strong> ${s.description ? `— <span class="mono">${esc(s.description)}</span>` : ''}</span>
                    <div class="row">
                      <button class="btn secondary sm" data-snap-restore="${esc(s.name)}" data-vm="${esc(vm.id)}">Restaurar</button>
                      <button class="btn danger sm" data-snap-del="${esc(s.name)}" data-vm="${esc(vm.id)}">Borrar</button>
                    </div>
                  </div>`).join('') : '<div class="mono">No hay snapshots creados en esta VM todavía.</div>'}
              </div>
            </div>` : ''}
        </div>`).join('')}`;
  }

  function renderProvision(ctx) {
    const { state, selectedProvisionVmId, selectedApkPath, provisionSteps, progressMap, adbOutput } = ctx;
    const activeVm = state.vms.find((v) => v.id === selectedProvisionVmId) || null;
    const defaultSerial = activeVm ? `127.0.0.1:${activeVm.adbPort || 5555}` : '127.0.0.1:5555';

    return `
      <h1>Aprovisionar NEXUS Launcher (Root en VM)</h1>
      <p class="subtitle">Descarga el APK oficial desde GitHub Releases (última: <strong>${esc(state.latestReleaseTag)}</strong>), activa root dentro de tu VM VirtualBox e instala NEXUS Launcher como pantalla principal.</p>
      <div class="callout">
        <strong>Seguridad:</strong> los permisos de root se aplican únicamente dentro de la máquina virtual Android seleccionada (nunca en tu Windows). NEXUS guarda el launcher anterior para poder restaurarlo.
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>1. VM VirtualBox / ADB</h3>
          <label>Máquina virtual registrada</label>
          <select id="provVm">
            <option value="">Conexión manual ADB</option>
            ${state.vms.map((vm) => `<option value="${esc(vm.id)}" ${vm.id === selectedProvisionVmId ? 'selected' : ''}>${esc(vm.name)} (Android ${esc(vm.androidVersion)} · :${esc(vm.adbPort || 5555)})</option>`).join('')}
          </select>
          <label>Dirección / serial ADB</label>
          <div class="row">
            <input id="provSerial" value="${esc(defaultSerial)}" style="max-width:220px" />
            <button class="btn secondary sm" id="btnListAdb" type="button">Detectar ADB</button>
          </div>
          <div class="row" style="margin-top:12px">
            <button class="btn ghost sm" data-adb-act="home">Inicio</button>
            <button class="btn ghost sm" data-adb-act="settings">Ajustes</button>
            <button class="btn ghost sm" data-adb-act="shell_id">Verificar root</button>
            <button class="btn ghost sm" data-adb-act="android_version">Versión Android</button>
            <button class="btn ghost sm" data-adb-act="packages_home">Ver launchers</button>
            <button class="btn ghost sm" data-adb-act="reboot">Reiniciar VM</button>
          </div>
          <div id="adbDevicesOut" class="mono" style="margin-top:10px">${esc(adbOutput || '')}</div>
        </div>

        <div class="card">
          <h3>2. APK de NEXUS Launcher u otra app</h3>
          <label>Canal de GitHub Releases</label>
          <select id="provChannel">
            <option value="development" ${state.settings.updateChannel === 'development' ? 'selected' : ''}>Development (${esc(state.latestReleaseTag)})</option>
            <option value="beta" ${state.settings.updateChannel === 'beta' ? 'selected' : ''}>Beta</option>
            <option value="stable" ${state.settings.updateChannel === 'stable' ? 'selected' : ''}>Stable</option>
          </select>
          <div class="row" style="margin-top:12px">
            <button class="btn sm" id="btnDlApk" type="button">Descargar APK oficial</button>
            <button class="btn secondary sm" id="btnPickApk" type="button">Usar APK local</button>
            <button class="btn ghost sm" id="btnInstallAnyApk" type="button">Instalar cualquier APK</button>
          </div>
          <div id="apkStatus" class="mono" style="margin-top:10px">${selectedApkPath ? `APK listo: ${esc(selectedApkPath)}` : 'Ningún APK seleccionado todavía (se descargará automáticamente al ejecutar).'}</div>
          ${renderProgressBar(progressMap['nexus-launcher-apk'])}
        </div>
      </div>

      <div class="card">
        <h3>3. Permisos root y reemplazo del launcher por defecto</h3>
        <label class="check-row"><input id="provUseRoot" type="checkbox" checked /> Solicitar permisos de root en la VM Android (adb root / su)</label>
        <label>Acción sobre el launcher por defecto de la VM</label>
        <select id="provReplaceMode">
          <option value="disable" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'disable' ? 'selected' : ''}>Desactivar launcher por defecto (reversible — recomendado)</option>
          <option value="uninstall_user0" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'uninstall_user0' ? 'selected' : ''}>Desinstalar launcher por defecto para usuario 0 (root)</option>
          <option value="keep" ${(activeVm?.replaceStockMode || state.settings.stockLauncherAction) === 'keep' ? 'selected' : ''}>Conservar ambos y solo establecer NEXUS como inicio</option>
        </select>
        <label class="check-row"><input id="provConfirm" type="checkbox" /> Confirmo que deseo instalar NEXUS Launcher y reemplazar el launcher por defecto dentro de esta VM VirtualBox.</label>
        <div class="row" style="margin-top:14px">
          <button class="btn" id="btnRunProvision" type="button">Instalar y cambiar launcher ahora</button>
          ${activeVm?.stockLauncherPackage ? `<button class="btn secondary" id="btnRestoreStock" type="button">Restaurar ${esc(activeVm.stockLauncherPackage)}</button>` : ''}
        </div>
      </div>

      <div class="card">
        <h3>Progreso de ejecución</h3>
        <div id="provStepsBox">${renderStepList(provisionSteps)}</div>
      </div>`;
  }

  function renderDownloads(ctx) {
    const { state } = ctx;
    return `
      <div class="between" style="margin-bottom:14px">
        <h1>Descargas verificadas</h1>
        <button class="btn secondary sm" id="dlOpenFolderBtn">Abrir carpeta</button>
      </div>
      <div class="card">
        ${state.downloads.length === 0 ? '<div class="mono">No hay descargas registradas todavía.</div>' : `
          <div class="step-list">
            ${state.downloads.slice().reverse().map((d) => `
              <div class="step-item">
                <div>
                  <strong>${esc(d.fileName)}</strong>
                  ${d.kind ? `<span class="badge info">${esc(d.kind)}</span>` : ''}
                  <div class="mono">${esc(d.checksum?.reason || 'Verificado')} · ${esc(d.completedAt || '')}</div>
                </div>
                <span class="badge ${d.checksum?.verified ? 'ok' : 'warn'}">${d.checksum?.verified ? 'SHA-256 OK' : 'Sin hash'}</span>
              </div>`).join('')}
          </div>`}
      </div>`;
  }

  function renderStorage(ctx) {
    const s = ctx.state.storage;
    const total = Math.max(1, (s.vmsBytes || 0) + (s.isosBytes || 0) + (s.apksBytes || 0) + (s.vboxBytes || 0));
    const pct = (v) => `${Math.max(0, Math.round(((v || 0) / total) * 100))}%`;
    return `
      <div class="between" style="margin-bottom:14px">
        <h1>Almacenamiento</h1>
        <button class="btn secondary sm" id="stOpenFolderBtn">Abrir carpeta NEXUS</button>
      </div>
      <div class="card">
        <div class="mono">Ruta base: ${esc(s.storageDir)}</div>
        <div class="stack-bar">
          <div class="seg-vms" style="width:${pct(s.vmsBytes)}" title="VMs"></div>
          <div class="seg-isos" style="width:${pct(s.isosBytes)}" title="ISOs"></div>
          <div class="seg-apks" style="width:${pct(s.apksBytes)}" title="APKs"></div>
          <div class="seg-vbox" style="width:${pct(s.vboxBytes)}" title="VirtualBox"></div>
        </div>
        <div class="grid">
          <div class="card compact"><small>Discos VDI (VMs)</small><div class="kpi">${fmtBytes(s.vmsBytes)}</div></div>
          <div class="card compact"><small>Imágenes ISO</small><div class="kpi">${fmtBytes(s.isosBytes)}</div></div>
          <div class="card compact"><small>APKs descargados</small><div class="kpi">${fmtBytes(s.apksBytes)}</div></div>
          <div class="card compact"><small>Instaladores VirtualBox</small><div class="kpi">${fmtBytes(s.vboxBytes)}</div></div>
        </div>
      </div>`;
  }

  function renderSystem(ctx) {
    const hw = ctx.state.hardware;
    return `
      <div class="between" style="margin-bottom:14px">
        <h1>Información del sistema</h1>
        <button class="btn secondary sm" id="sysExportBtn">Exportar diagnóstico JSON</button>
      </div>
      <div class="grid-2">
        <div class="card">
          <h3>Hardware y SO</h3>
          <div class="mono">SO: ${esc(hw.platform)} ${esc(hw.osRelease)} (${esc(hw.arch)})<br>CPU: ${esc(hw.cpuModel)} (${hw.cpuCores} hilos)<br>RAM total: ${hw.totalRamMb} MB · Libre: ${hw.freeRamMb} MB<br>Disco libre: ${hw.freeDiskGb ?? 'N/D'} GB<br>Virtualización: ${esc(hw.virtualization.label)}</div>
        </div>
        <div class="card">
          <h3>Herramientas NEXUS</h3>
          <div class="mono">Motor único: Oracle VirtualBox<br>Versión VirtualBox: ${hw.vboxVersion ? esc(hw.vboxVersion) : 'No detectada'}<br>VBoxManage: ${hw.effectiveVboxPath ? esc(hw.effectiveVboxPath) : 'No detectado'}<br>ADB: ${hw.effectiveAdbPath ? esc(hw.effectiveAdbPath) : 'No detectado'}<br>Extension Packs: ${hw.vboxExtPacks?.length || 0}</div>
        </div>
      </div>`;
  }

  function renderLogs(ctx) {
    const { state, logFilter } = ctx;
    const filtered = state.logs.slice().reverse().filter((l) => logFilter === 'all' || l.level === logFilter);
    return `
      <div class="between" style="margin-bottom:14px">
        <h1>Registro de eventos</h1>
        <div class="row">
          <button class="btn ${logFilter === 'all' ? '' : 'secondary'} sm" data-logf="all">Todos</button>
          <button class="btn ${logFilter === 'info' ? '' : 'secondary'} sm" data-logf="info">Info</button>
          <button class="btn ${logFilter === 'warn' ? '' : 'secondary'} sm" data-logf="warn">Warn</button>
          <button class="btn ${logFilter === 'error' ? '' : 'secondary'} sm" data-logf="error">Error</button>
          <button class="btn danger sm" id="clearLogsBtn">Limpiar</button>
        </div>
      </div>
      <div class="card">
        ${filtered.length === 0 ? '<div class="mono">Sin registros para este filtro.</div>' : filtered.map((l) => `
          <div class="log-row">
            <span class="badge ${l.level === 'error' ? 'err' : l.level === 'warn' ? 'warn' : 'info'}">${esc(l.level)}</span>
            <span class="mono">${esc(l.timestamp)}</span>
            <span>${esc(l.message)}</span>
          </div>`).join('')}
      </div>`;
  }

  function renderUpdates(ctx) {
    const { state, updateStatusText } = ctx;
    return `
      <h1>Actualizaciones</h1>
      <div class="card">
        <div class="between" style="margin-bottom:12px">
          <div>
            <h3>Versión instalada: v${esc(state.version)}</h3>
            <div class="mono">Última release de referencia: ${esc(state.latestReleaseTag)}</div>
          </div>
          <button class="btn secondary sm" id="updOpenLatestBtn">Abrir ${esc(state.latestReleaseTag)} ↗</button>
        </div>
        <label>Canal de actualizaciones</label>
        <select id="updChannel">
          <option value="development" ${state.settings.updateChannel === 'development' ? 'selected' : ''}>Development (pre-releases)</option>
          <option value="beta" ${state.settings.updateChannel === 'beta' ? 'selected' : ''}>Beta</option>
          <option value="stable" ${state.settings.updateChannel === 'stable' ? 'selected' : ''}>Stable</option>
        </select>
        <div class="row" style="margin-top:14px">
          <button class="btn" id="btnCheckUpd">Comprobar en GitHub Releases</button>
        </div>
        <p id="updOut" class="mono" style="margin-top:10px">${esc(updateStatusText || '')}</p>
      </div>`;
  }

  function renderSettings(ctx) {
    const s = ctx.state.settings;
    return `
      <h1>Configuración</h1>
      <div class="card">
        <div class="form-grid">
          <div><label>Tema</label><select id="cfgTheme"><option value="dark" ${s.theme === 'dark' ? 'selected' : ''}>Oscuro</option><option value="light" ${s.theme === 'light' ? 'selected' : ''}>Claro</option></select></div>
          <div><label>Idioma</label><select id="cfgLang"><option value="es" ${s.language === 'es' ? 'selected' : ''}>Español</option><option value="en" ${s.language === 'en' ? 'selected' : ''}>English</option></select></div>
          <div><label>Motor de virtualización</label><input value="Oracle VirtualBox (exclusivo)" disabled /></div>
          <div><label>Acción sobre launcher por defecto</label><select id="cfgStockAction"><option value="disable" ${s.stockLauncherAction === 'disable' ? 'selected' : ''}>Desactivar (reversible)</option><option value="uninstall_user0" ${s.stockLauncherAction === 'uninstall_user0' ? 'selected' : ''}>Desinstalar (usuario 0, root)</option><option value="keep" ${s.stockLauncherAction === 'keep' ? 'selected' : ''}>Conservar ambos</option></select></div>
          <div><label>Ruta personalizada de VBoxManage.exe</label><input id="cfgVboxPath" value="${esc(s.vboxManagePath || '')}" placeholder="Detección automática" /></div>
          <div><label>Ruta personalizada de adb.exe</label><input id="cfgAdbPath" value="${esc(s.adbPath || '')}" placeholder="Detección automática" /></div>
          <div><label>URL de NEXUS Search Backend</label><input id="cfgSearch" value="${esc(s.searchBackendUrl || '')}" /></div>
        </div>
        <div class="row" style="margin-top:18px">
          <button class="btn" id="saveCfg">Guardar cambios</button>
          <button class="btn secondary" id="reopenWizardBtn">Abrir Asistente NEXUS</button>
        </div>
      </div>`;
  }

  function renderCredits(ctx) {
    const { state } = ctx;
    const credits = state.credits || [];
    return `
      <div class="hero-banner">
        <div>
          <div class="hero-tag">● Reconocimientos y Licencias</div>
          <h1>Créditos de NEXUS Desktop</h1>
          <p>Gracias a los proyectos de código abierto y tecnologías oficiales que hacen posible ejecutar Android con NEXUS Launcher sobre Oracle VirtualBox en Windows.</p>
        </div>
        <div class="row">
          <button class="btn" id="credOpenRelease">Release ${esc(state.latestReleaseTag)} ↗</button>
          <button class="btn secondary" id="credOpenVbox">Oracle VirtualBox ↗</button>
        </div>
      </div>
      <div class="grid-2">
        ${credits.map((c) => `
          <div class="card credit-card">
            <div>
              <div class="between" style="margin-bottom:6px">
                <h3>${esc(c.name)}</h3>
                <span class="badge info">${esc(c.license)}</span>
              </div>
              <div class="mono" style="margin-bottom:6px">Por: ${esc(c.author)}</div>
              <p>${esc(c.role)}</p>
            </div>
            <div>
              <button class="btn ghost sm" data-ext="${esc(c.url)}">Visitar sitio oficial ↗</button>
            </div>
          </div>`).join('')}
      </div>
      <div class="card">
        <h3>Aviso sobre marcas registradas</h3>
        <div class="mono">Oracle y VirtualBox son marcas registradas de Oracle Corporation. Android es una marca registrada de Google LLC. NEXUS Desktop se distribuye como administrador independiente para facilitar la creación de máquinas virtuales Android y la instalación de NEXUS Launcher.</div>
      </div>`;
  }

  return {
    fmtBytes,
    esc,
    renderStepList,
    renderDashboard,
    renderInstallerWizard,
    renderVirtualBoxHub,
    renderVms,
    renderProvision,
    renderDownloads,
    renderStorage,
    renderSystem,
    renderLogs,
    renderUpdates,
    renderSettings,
    renderCredits
  };
})();
