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

  function getResolvedEngine(hw, pref = 'auto') {
    const vmwareOk = Boolean(hw.effectiveVmrunPath);
    const vboxOk = Boolean(hw.effectiveVboxPath);
    if (pref === 'vmware') return vmwareOk ? 'vmware' : null;
    if (pref === 'virtualbox') return vboxOk ? 'virtualbox' : null;
    if (vmwareOk) return 'vmware';
    if (vboxOk) return 'virtualbox';
    return null;
  }

  function engineLabel(hv) {
    if (hv === 'vmware') return 'VMware';
    if (hv === 'virtualbox') return 'VirtualBox';
    return 'Ninguno';
  }

  function renderStepList(provisionSteps) {
    if (!provisionSteps.length) {
      return '<div class="mono">Aún no se ha ejecutado ningún aprovisionamiento en esta sesión.</div>';
    }
    return `<div class="step-list">${provisionSteps.map((s) => {
      const cls = s.status === 'done' ? 'ok' : s.status === 'warn' ? 'warn' : s.status === 'error' ? 'err' : 'info';
      return `<div class="step-item"><span><strong>${esc(s.step)}</strong> — ${esc(s.detail)}</span><span class="badge ${cls}">${esc(s.status)}</span></div>`;
    }).join('')}</div>`;
  }

  function renderProgressInner(prog) {
    if (!prog) return '';
    return `
      <div class="progress-bar"><div style="width:${Number(prog.percent || 0)}%"></div></div>
      <div class="mono" style="margin-top:4px">${fmtBytes(prog.downloadedBytes)} / ${fmtBytes(prog.totalBytes)} (${prog.percent ?? 0}%)</div>`;
  }

  function renderProgressBar(id, prog) {
    return `<div data-progress-for="${esc(id)}">${renderProgressInner(prog)}</div>`;
  }

  function renderDashboard(ctx) {
    const { state } = ctx;
    const hw = state.hardware;
    const vmwareOk = Boolean(hw.effectiveVmrunPath);
    const vboxOk = Boolean(hw.effectiveVboxPath);
    const anyOk = vmwareOk || vboxOk;
    const active = hw.activeHypervisor || (vmwareOk ? 'vmware' : vboxOk ? 'virtualbox' : null);
    const runningCount = state.vms.filter((v) => v.status === 'running').length;
    const pausedCount = state.vms.filter((v) => v.status === 'paused').length;

    const kpiTitle = active === 'vmware'
      ? `VMware ${hw.vmwareVersion || 'listo'}`
      : active === 'virtualbox'
        ? `VirtualBox ${hw.vboxVersion || 'listo'}`
        : 'Sin motor';
    const kpiSub = vmwareOk && vboxOk
      ? 'VMware + VirtualBox disponibles'
      : vmwareOk
        ? '2º plano (nogui) · sin VirtualBox'
        : vboxOk
          ? `${hw.vboxExtPacks?.length || 0} Extension Pack(s)`
          : 'Instala VMware o VirtualBox';

    return `
      <div class="hero-banner">
        <div>
          <div class="hero-tag">● NEXUS Ecosystem · ${esc(state.latestReleaseTag || 'v2.0.0-dev.2')}</div>
          <h1>Bienvenido a NEXUS Desktop</h1>
          <p>Crea y controla máquinas virtuales Android reales en segundo plano con <strong>${vmwareOk ? 'VMware Workstation/Player' : vboxOk ? 'Oracle VirtualBox' : 'VMware o Oracle VirtualBox'}</strong>, aprovisiona <strong>NEXUS Launcher</strong> con permisos root dentro de la VM y gestiona snapshots sin tener que instalar dos hipervisores.</p>
        </div>
        <div class="row">
          <button class="btn" id="heroWizardBtn">Abrir Asistente NEXUS</button>
          <button class="btn secondary" id="heroVboxBtn">${anyOk ? 'Gestionar motores VM' : 'Instalar motor VM'}</button>
        </div>
      </div>

      ${!anyOk ? `
        <div class="callout">
          <strong>Acción recomendada:</strong> No se detectó VMware ni Oracle VirtualBox en este equipo. Si ya tienes VMware, indica la ruta de <code>vmrun.exe</code> en <strong>Configuración</strong>. Si no, puedes instalar VirtualBox desde <strong>Motores VM</strong> con verificación SHA-256.
        </div>` : vmwareOk && !vboxOk ? `
        <div class="callout ok">
          <strong>VMware detectado:</strong> NEXUS Desktop usará tu instalación de VMware (${esc(hw.vmwareProduct === 'player' ? 'Player' : 'Workstation')}${hw.vmwareVersion ? ` v${esc(hw.vmwareVersion)}` : ''}) para ejecutar Android en segundo plano (<code>nogui</code>). No necesitas instalar VirtualBox.
        </div>` : ''}

      <div class="grid">
        <div class="card compact">
          <small>Motor de virtualización</small>
          <div class="kpi">${esc(kpiTitle)}</div>
          <div class="kpi-sub">${esc(kpiSub)}</div>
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
          <div class="kpi-sub">${runningCount} activas${pausedCount ? ` · ${pausedCount} susp.` : ''} · ADB ${hw.effectiveAdbPath ? '✓' : 'no detectado'}</div>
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
            : '<div class="mono">Tu hardware cumple todos los requisitos recomendados para ejecutar Android en VM.</div>'}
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
    const vmwareOk = Boolean(hw.effectiveVmrunPath);
    const vboxOk = Boolean(hw.effectiveVboxPath);
    const chosenPref = wizard.hypervisor || 'auto';
    const resolvedEngine = getResolvedEngine(hw, chosenPref);
    const engineReady = Boolean(resolvedEngine);
    const diskExt = resolvedEngine === 'vmware' ? 'VMDK' : 'VDI';
    const missingVdisk = resolvedEngine === 'vmware' && !hw.effectiveVdiskPath;

    const steps = [
      { n: 1, label: 'Motor VM' },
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
      const showVboxDownloader = (!vmwareOk && !vboxOk) || (chosenPref === 'virtualbox' && !vboxOk);
      body = `
        <div class="card">
          <h2>Paso 1 · Elegir motor de virtualización</h2>
          <p class="subtitle">Usa el hipervisor que ya tienes instalado. Si ya tienes <strong>VMware</strong>, NEXUS Desktop creará la VM <code>.vmx/.vmdk</code> y la ejecutará en segundo plano (<code>nogui</code>) sin obligarte a instalar VirtualBox.</p>
          <div class="form-grid" style="margin-bottom:14px">
            <div>
              <label>Hipervisor para esta máquina virtual</label>
              <select id="wizHypervisor">
                <option value="auto" ${chosenPref === 'auto' ? 'selected' : ''}>Automático (${vmwareOk ? 'usará VMware' : vboxOk ? 'usará VirtualBox' : 'sin detectar'})</option>
                <option value="vmware" ${chosenPref === 'vmware' ? 'selected' : ''}>VMware Workstation / Player ${vmwareOk ? '(Listo ✓)' : '(No detectado)'}</option>
                <option value="virtualbox" ${chosenPref === 'virtualbox' ? 'selected' : ''}>Oracle VirtualBox ${vboxOk ? '(Listo ✓)' : '(No detectado)'}</option>
              </select>
            </div>
          </div>
          <div class="row" style="margin-bottom:12px">
            <span class="badge ${vmwareOk ? 'ok' : ''}">VMware: ${vmwareOk ? esc(hw.vmwareVersion || 'Detectado') : 'No detectado'}</span>
            <span class="badge ${vboxOk ? 'ok' : ''}">VirtualBox: ${vboxOk ? esc(hw.vboxVersion || 'Detectado') : 'No detectado'}</span>
            <span class="badge ${hw.effectiveAdbPath ? 'ok' : 'warn'}">ADB: ${hw.effectiveAdbPath ? 'Listo' : 'Opcional (para root)'}</span>
            <span class="badge ${hw.virtualization.supported ? 'ok' : 'warn'}">${esc(hw.virtualization.label)}</span>
          </div>
          ${resolvedEngine === 'vmware' ? `
            <div class="callout ok">
              VMware está listo (<code>${esc(hw.effectiveVmrunPath)}</code>). Las VMs se iniciarán en segundo plano (<code>nogui</code>) y podrás controlarlas desde NEXUS Desktop.
            </div>
            ${missingVdisk ? '<div class="callout">Aviso: no se detectó <code>vmware-vdiskmanager.exe</code>. Si usas VMware Player, indica su ruta en <strong>Configuración</strong> o usa VirtualBox para crear discos automáticamente.</div>' : ''}
          ` : resolvedEngine === 'virtualbox' ? `
            <div class="callout ok">Oracle VirtualBox está listo en <strong>${esc(hw.effectiveVboxPath)}</strong>. Puedes continuar al siguiente paso.</div>
          ` : chosenPref === 'vmware' ? `
            <div class="callout">No se detectó <code>vmrun.exe</code>. Asegúrate de tener VMware Workstation instalado o define la ruta manualmente en <strong>Configuración</strong>.</div>
          ` : ''}
          ${showVboxDownloader ? `
            <div class="callout">
              Descarga e instala Oracle VirtualBox desde el servidor oficial (<strong>download.virtualbox.org</strong>) con verificación automática de SHA-256.
            </div>
            <div class="row">
              <button class="btn" id="wizDlVbox">Descargar VirtualBox oficial</button>
              <button class="btn secondary" id="wizOpenVboxWeb">Abrir virtualbox.org/wiki/Downloads</button>
              <button class="btn secondary" id="wizRefresh">Ya lo instalé, refrescar</button>
            </div>
            ${renderProgressBar('virtualbox-windowsExe', progressMap['virtualbox-windowsExe'])}
          ` : `
            <div class="row" style="margin-top:8px">
              <button class="btn secondary sm" id="wizRefresh">Refrescar detección</button>
            </div>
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
            <div><label>Disco virtual ${diskExt} (GB)</label><input id="wizDisk" type="number" min="8" value="${esc(wizard.diskGb)}" /></div>
            <div><label>${resolvedEngine === 'vmware' ? 'Puerto ADB de referencia' : 'Puerto ADB local (NAT)'}</label><input id="wizAdbPort" type="number" min="1024" max="65535" value="${esc(wizard.adbPort)}" /></div>
            <div><label>Resolución de pantalla</label>
              <select id="wizRes">
                ${['1024x600', '1280x720', '1600x900', '1920x1080'].map((r) => `<option ${wizard.resolution === r ? 'selected' : ''}>${r}</option>`).join('')}
              </select>
            </div>
          </div>
          <label class="check-row" style="margin-top:12px">
            <input id="wizRunBg" type="checkbox" ${wizard.runInBackground !== false ? 'checked' : ''} />
            Ejecutar en segundo plano (${resolvedEngine === 'vmware' ? 'vmrun nogui' : 'VBoxHeadless'}) y controlar desde NEXUS Desktop
          </label>
          <div class="row" style="margin-top:12px">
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
          <p class="subtitle">Al iniciar Android en ${esc(engineLabel(resolvedEngine))}, NEXUS Desktop descargará o usará tu APK, activará root dentro de la VM y reemplazará el launcher por defecto de forma reversible.</p>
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
          ${renderProgressBar('nexus-launcher-apk', progressMap['nexus-launcher-apk'])}
          <label class="check-row"><input id="wizAutoProv" type="checkbox" ${wizard.autoProvisionOnInstall ? 'checked' : ''} /> Abrir automáticamente el aprovisionador de NEXUS Launcher al crear la VM</label>
          <div class="between" style="margin-top:18px">
            <button class="btn secondary" id="wizPrev3">← Atrás</button>
            <button class="btn" id="wizNext3">Revisar y crear →</button>
          </div>
        </div>`;
    } else {
      const targetEngineName = resolvedEngine === 'vmware'
        ? `VMware Workstation/Player (.vmx / .vmdk)${hw.vmwareVersion ? ` v${hw.vmwareVersion}` : ''}`
        : resolvedEngine === 'virtualbox'
          ? `Oracle VirtualBox (.vdi)${hw.vboxVersion ? ` v${hw.vboxVersion}` : ''}`
          : 'Sin hipervisor disponible';

      body = `
        <div class="card">
          <h2>Paso 4 · Resumen de instalación</h2>
          <p class="subtitle">Todo listo para crear tu máquina virtual en <strong>${esc(engineLabel(resolvedEngine))}</strong> y completar el asistente integrado de NEXUS Desktop.</p>
          <div class="step-list">
            <div class="step-item"><span><strong>Hipervisor</strong></span><span class="badge ${engineReady ? 'ok' : 'warn'}">${esc(targetEngineName)}</span></div>
            <div class="step-item"><span><strong>Nombre de VM</strong></span><span class="mono">${esc(wizard.vmName)}</span></div>
            <div class="step-item"><span><strong>Recursos</strong></span><span class="mono">${wizard.ramMb} MB RAM · ${wizard.cpuCores} CPU · ${wizard.diskGb} GB ${diskExt} · ${esc(wizard.resolution)}</span></div>
            <div class="step-item"><span><strong>Modo de ejecución</strong></span><span class="badge info">${wizard.runInBackground !== false ? 'Segundo plano (nogui / headless)' : 'Con ventana gráfica'}</span></div>
            <div class="step-item"><span><strong>Red / ADB</strong></span><span class="mono">${resolvedEngine === 'vmware' ? `NAT (IP detectada con vmrun · puerto ${esc(wizard.adbPort)})` : `NAT 127.0.0.1:${esc(wizard.adbPort)} → 5555`}</span></div>
            <div class="step-item"><span><strong>ISO Android</strong></span><span class="mono">${wizard.isoPath ? esc(wizard.isoPath) : 'Ninguna adjunta aún'}</span></div>
            <div class="step-item"><span><strong>Cambio de launcher</strong></span><span class="badge ok">${esc(wizard.replaceStockMode)}</span></div>
          </div>
          ${!engineReady ? '<div class="callout">Selecciona o instala un hipervisor válido (VMware o Oracle VirtualBox) en el Paso 1 para poder crear la VM.</div>' : ''}
          ${missingVdisk ? '<div class="callout">Falta <code>vmware-vdiskmanager.exe</code> para crear el disco .vmdk. Define su ruta en Configuración o cambia a VirtualBox en el Paso 1.</div>' : ''}
          <div class="between" style="margin-top:18px">
            <button class="btn secondary" id="wizPrev4">← Atrás</button>
            <button class="btn" id="wizFinishBtn" ${(!engineReady || missingVdisk) ? 'disabled' : ''}>Crear VM en ${esc(engineLabel(resolvedEngine))} y finalizar</button>
          </div>
        </div>`;
    }

    return `
      <h1>Asistente de instalación NEXUS</h1>
      <p class="subtitle">Instalador interactivo integrado de NEXUS Desktop para VMware y Oracle VirtualBox.</p>
      ${stepperHtml}
      ${body}`;
  }

  function renderVirtualBoxHub(ctx) {
    const { state, vboxRelease, lastVboxExePath, lastExtPackPath, progressMap } = ctx;
    const hw = state.hardware;
    const vmwareOk = Boolean(hw.effectiveVmrunPath);
    const vboxOk = Boolean(hw.effectiveVboxPath);

    return `
      <h1>Motores de virtualización</h1>
      <p class="subtitle">NEXUS Desktop soporta <strong>VMware Workstation / Player</strong> y <strong>Oracle VirtualBox</strong>. Usa solo el que prefieras: si ya tienes VMware, no necesitas instalar VirtualBox.</p>

      <div class="card">
        <div class="between" style="margin-bottom:8px">
          <div>
            <h3>VMware Workstation / Player <span class="badge ${vmwareOk ? 'ok' : ''}" style="margin-left:6px">${vmwareOk ? 'Detectado' : 'No detectado'}</span> ${hw.vmwareVersion ? `<span class="badge info">v${esc(hw.vmwareVersion)}</span>` : ''}</h3>
            <p class="subtitle" style="margin:4px 0 0">Crea VMs <code>.vmx/.vmdk</code> y las arranca en segundo plano con <code>vmrun start &lt;vmx&gt; nogui</code> para controlarlas desde esta app.</p>
          </div>
          <div class="row">
            <button class="btn secondary sm" id="vmwareRefreshBtn">Refrescar</button>
            ${hw.effectiveVmwareGuiPath ? '<button class="btn sm" id="vmwareOpenGuiBtn">Abrir VMware</button>' : ''}
          </div>
        </div>
        <div class="mono">vmrun: ${hw.effectiveVmrunPath ? esc(hw.effectiveVmrunPath) : 'No encontrado'}</div>
        <div class="mono" style="margin-top:4px">vmware-vdiskmanager: ${hw.effectiveVdiskPath ? esc(hw.effectiveVdiskPath) : 'No encontrado (requerido para crear discos .vmdk nuevos)'}</div>
        <div class="mono" style="margin-top:4px">GUI / producto: ${hw.effectiveVmwareGuiPath ? `${esc(hw.effectiveVmwareGuiPath)} (${esc(hw.vmwareProduct || 'ws')})` : 'No detectado'}</div>
        <div class="row" style="margin-top:12px">
          <button class="btn ghost sm" id="vmwareSettingsBtn">Configurar rutas VMware</button>
          <button class="btn ghost sm" data-ext="https://www.vmware.com/products/desktop-hypervisor/workstation-and-fusion">Sitio oficial VMware ↗</button>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>Oracle VirtualBox (alternativa)</h3>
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
          <h3>Última versión oficial (Oracle VirtualBox)</h3>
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
        <h3>Descargar e instalar Oracle VirtualBox (opcional)</h3>
        <div class="row">
          <button class="btn" id="vboxDlExeBtn">Descargar VirtualBox Windows (.exe)</button>
          ${lastVboxExePath ? '<button class="btn secondary" id="vboxRunExeBtn">Ejecutar instalador descargado</button>' : ''}
          <button class="btn secondary" id="vboxDlExtBtn">Descargar Extension Pack (.vbox-extpack)</button>
        </div>
        ${renderProgressBar('virtualbox-windowsExe', progressMap['virtualbox-windowsExe'])}
        ${renderProgressBar('virtualbox-extPack', progressMap['virtualbox-extPack'])}
        ${lastVboxExePath ? `<div class="mono" style="margin-top:8px">Instalador listo: ${esc(lastVboxExePath)}</div>` : ''}
        ${lastExtPackPath ? `
          <div class="snap-panel">
            <div class="mono">Extension Pack listo: ${esc(lastExtPackPath)}</div>
            <label class="check-row"><input id="extPackAccept" type="checkbox" /> Acepto la licencia de uso personal/evaluación de Oracle VirtualBox (PUEL) para instalar el Extension Pack.</label>
            <button class="btn secondary sm" id="vboxInstallExtBtn">Instalar Extension Pack con VBoxManage</button>
          </div>` : ''}
      </div>

      <div class="callout info">
        <strong>Créditos:</strong> VMware Workstation/Player es marca registrada de Broadcom/VMware. Oracle VM VirtualBox es desarrollado por Oracle Corporation y se verifica por SHA-256 antes de ejecutarse.
      </div>`;
  }

  function renderVms(ctx) {
    const { state, activeSnapVmId, snapshots } = ctx;
    return `
      <div class="between" style="margin-bottom:14px">
        <div>
          <h1>Máquinas virtuales</h1>
          <p class="subtitle" style="margin-bottom:0">Inicia tus VMs Android en segundo plano (nogui / headless) o con ventana, gestiona energía, snapshots y aprovisionamiento de NEXUS Launcher.</p>
        </div>
        <button class="btn" id="vmsNewBtn">+ Nueva VM Android</button>
      </div>
      ${state.vms.length === 0 ? `
        <div class="card">
          <h3>Sin máquinas virtuales todavía</h3>
          <p class="subtitle">Usa el Asistente NEXUS para crear tu primera máquina virtual Android en VMware o Oracle VirtualBox.</p>
          <button class="btn sm" id="vmsEmptyWizard">Ir al Asistente NEXUS</button>
        </div>` : state.vms.map((vm) => {
        const isVmware = vm.hypervisor === 'vmware';
        const diskExt = isVmware ? 'VMDK' : 'VDI';
        const statusLabel = vm.status === 'running' ? 'En ejecución' : vm.status === 'paused' ? 'Suspendida' : 'Detenida';
        const statusCls = vm.status === 'running' ? 'ok' : vm.status === 'paused' ? 'warn' : '';
        const controls = vm.status === 'running'
          ? `<button class="btn secondary sm" data-pause="${esc(vm.id)}">${isVmware ? 'Suspender' : 'Pausar'}</button>
             <button class="btn secondary sm" data-reset="${esc(vm.id)}">Reiniciar</button>
             <button class="btn secondary sm" data-vm-gui="${esc(vm.id)}">Abrir ventana</button>
             ${isVmware ? `<button class="btn secondary sm" data-guest-ip="${esc(vm.id)}">IP ADB</button>` : ''}
             <button class="btn secondary sm" data-stop="${esc(vm.id)}">Apagar</button>
             <button class="btn danger sm" data-force="${esc(vm.id)}">Forzar</button>`
          : vm.status === 'paused'
            ? `<button class="btn sm" data-resume-bg="${esc(vm.id)}">Reanudar (2º plano)</button>
               <button class="btn secondary sm" data-resume-gui="${esc(vm.id)}">Con ventana</button>
               <button class="btn secondary sm" data-stop="${esc(vm.id)}">Apagar</button>
               <button class="btn danger sm" data-force="${esc(vm.id)}">Forzar</button>`
            : `<button class="btn sm" data-start-bg="${esc(vm.id)}">Iniciar (2º plano)</button>
               <button class="btn secondary sm" data-start-gui="${esc(vm.id)}">Con ventana</button>
               <button class="btn secondary sm" data-iso="${esc(vm.id)}">Arrancar ISO</button>`;

        return `
        <div class="card">
          <div class="between" style="flex-wrap:wrap; gap:10px">
            <div>
              <div class="row">
                <strong>${esc(vm.name)}</strong>
                <span class="badge ${statusCls}">${statusLabel}</span>
                <span class="badge info">${isVmware ? 'VMware' : 'VirtualBox'}</span>
                ${vm.runInBackground !== false ? '<span class="badge">2º plano</span>' : ''}
                ${vm.nexusProvisioned ? '<span class="badge ok">NEXUS instalado</span>' : ''}
              </div>
              <div class="mono" style="margin-top:6px">Android ${esc(vm.androidVersion)} · ${esc(vm.architecture)} · ${vm.ramMb} MB RAM · ${vm.cpuCores} CPU · ${vm.diskGb} GB ${diskExt} · ${esc(vm.resolution || '1280x720')} · ${isVmware ? (vm.guestIp ? `IP ${esc(vm.guestIp)}:5555` : `ADB :${esc(vm.adbPort || 5555)}`) : `ADB :${esc(vm.adbPort || 5555)}`}</div>
              ${vm.stockLauncherPackage ? `<div class="mono" style="margin-top:3px">Launcher anterior guardado: ${esc(vm.stockLauncherPackage)} (${esc(vm.replaceStockMode)})</div>` : ''}
            </div>
            <div class="row">
              ${controls}
              <button class="btn secondary sm" data-snaps="${esc(vm.id)}">Snapshots</button>
              <button class="btn secondary sm" data-prov="${esc(vm.id)}">Launcher (Root)</button>
              <button class="btn ghost sm" data-folder="${esc(vm.id)}">Carpeta</button>
              <button class="btn danger sm" data-del="${esc(vm.id)}" data-name="${esc(vm.name)}" data-hv="${esc(vm.hypervisor)}">Eliminar</button>
            </div>
          </div>
          ${activeSnapVmId === vm.id ? `
            <div class="snap-panel">
              <div class="between" style="margin-bottom:8px">
                <h3>Snapshots (${isVmware ? 'VMware' : 'VirtualBox'}) de ${esc(vm.name)}</h3>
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
        </div>`;
      }).join('')}`;
  }

  function renderProvision(ctx) {
    const { state, selectedProvisionVmId, selectedApkPath, provisionSteps, progressMap, adbOutput } = ctx;
    const activeVm = state.vms.find((v) => v.id === selectedProvisionVmId) || null;
    const isVmware = activeVm?.hypervisor === 'vmware';
    const defaultSerial = activeVm
      ? (isVmware && activeVm.guestIp ? `${activeVm.guestIp}:5555` : `127.0.0.1:${activeVm.adbPort || 5555}`)
      : '127.0.0.1:5555';

    return `
      <h1>Aprovisionar NEXUS Launcher (Root en VM)</h1>
      <p class="subtitle">Descarga el APK oficial desde GitHub Releases (última: <strong>${esc(state.latestReleaseTag)}</strong>), activa root dentro de tu VM (VMware / VirtualBox) e instala NEXUS Launcher como pantalla principal.</p>
      <div class="callout">
        <strong>Seguridad:</strong> los permisos de root se aplican únicamente dentro de la máquina virtual Android seleccionada (nunca en tu Windows). NEXUS guarda el launcher anterior para poder restaurarlo.
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>1. VM / Conexión ADB</h3>
          <label>Máquina virtual registrada</label>
          <select id="provVm">
            <option value="">Conexión manual ADB</option>
            ${state.vms.map((vm) => `<option value="${esc(vm.id)}" ${vm.id === selectedProvisionVmId ? 'selected' : ''}>${esc(vm.name)} [${vm.hypervisor === 'vmware' ? 'VMware' : 'VBox'}] (Android ${esc(vm.androidVersion)} · ${vm.hypervisor === 'vmware' && vm.guestIp ? esc(vm.guestIp) : `:${esc(vm.adbPort || 5555)}`})</option>`).join('')}
          </select>
          <label>Dirección / serial ADB</label>
          <div class="row">
            <input id="provSerial" value="${esc(defaultSerial)}" style="max-width:220px" />
            <button class="btn secondary sm" id="btnListAdb" type="button">Detectar ADB</button>
            ${isVmware ? '<button class="btn secondary sm" id="btnDetectVmwareIp" type="button">IP VMware</button>' : ''}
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
          ${renderProgressBar('nexus-launcher-apk', progressMap['nexus-launcher-apk'])}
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
        <label class="check-row"><input id="provConfirm" type="checkbox" /> Confirmo que deseo instalar NEXUS Launcher y reemplazar el launcher por defecto dentro de esta VM.</label>
        <div class="row" style="margin-top:14px">
          <button class="btn" id="btnRunProvision" type="button">Instalar y cambiar launcher ahora</button>
          ${activeVm?.stockLauncherPackage ? `<button class="btn secondary" id="btnRestoreStock" type="button">Restaurar ${esc(activeVm.stockLauncherPackage)}</button>` : ''}
        </div>
      </div>

      <div class="card">
        <h3>4. Animación de arranque (Bootanimation Android 9 / 10 / 11)</h3>
        <p class="subtitle" style="margin-bottom:10px">Instala la animación oficial sin compresión (<code>ZIP_STORED</code>) en <code>/system/media/bootanimation.zip</code> de tu VM con root. Se crea respaldo automático si existe una previa.</p>
        <div class="form-grid">
          <div>
            <label>Edición de bootanimation</label>
            <select id="bootAnimVersion">
              <option value="9" ${String(activeVm?.androidVersion || '9') === '9' ? 'selected' : ''}>Android 9 · Pie Edition (Cian / Índigo)</option>
              <option value="10" ${String(activeVm?.androidVersion) === '10' ? 'selected' : ''}>Android 10 · Q Edition (Esmeralda / Teal)</option>
              <option value="11" ${String(activeVm?.androidVersion) === '11' ? 'selected' : ''}>Android 11 · R Edition (Violeta / Índigo)</option>
            </select>
          </div>
        </div>
        <label class="check-row" style="margin-top:8px"><input id="bootAnimConfirm" type="checkbox" /> Confirmo modificar <code>/system/media/bootanimation.zip</code> en esta VM (requiere /system en lectura/escritura y root).</label>
        <div class="row" style="margin-top:12px">
          <button class="btn secondary" id="btnInstallBootAnim" type="button">Instalar bootanimation</button>
          <button class="btn ghost" id="btnRestoreBootAnim" type="button">Restaurar original</button>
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
          <div class="seg-vbox" style="width:${pct(s.vboxBytes)}" title="Instaladores"></div>
        </div>
        <div class="grid">
          <div class="card compact"><small>Discos VMDK/VDI (VMs)</small><div class="kpi">${fmtBytes(s.vmsBytes)}</div></div>
          <div class="card compact"><small>Imágenes ISO</small><div class="kpi">${fmtBytes(s.isosBytes)}</div></div>
          <div class="card compact"><small>APKs descargados</small><div class="kpi">${fmtBytes(s.apksBytes)}</div></div>
          <div class="card compact"><small>Instaladores VirtualBox</small><div class="kpi">${fmtBytes(s.vboxBytes)}</div></div>
        </div>
      </div>`;
  }

  function renderSystem(ctx) {
    const hw = ctx.state.hardware;
    const active = engineLabel(hw.activeHypervisor);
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
          <h3>Motores y herramientas</h3>
          <div class="mono">Motor activo: ${esc(active)}<br>VMware vmrun: ${hw.effectiveVmrunPath ? esc(hw.effectiveVmrunPath) : 'No detectado'}${hw.vmwareVersion ? ` (v${esc(hw.vmwareVersion)})` : ''}<br>VMware vdiskmanager: ${hw.effectiveVdiskPath ? esc(hw.effectiveVdiskPath) : 'No detectado'}<br>VirtualBox: ${hw.effectiveVboxPath ? esc(hw.effectiveVboxPath) : 'No detectado'}${hw.vboxVersion ? ` (v${esc(hw.vboxVersion)})` : ''}<br>ADB: ${hw.effectiveAdbPath ? esc(hw.effectiveAdbPath) : 'No detectado'}<br>Extension Packs VBox: ${hw.vboxExtPacks?.length || 0}</div>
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
          <div><label>Motor de virtualización preferido</label>
            <select id="cfgHypervisor">
              <option value="auto" ${(s.defaultHypervisor || 'auto') === 'auto' ? 'selected' : ''}>Automático (prioriza VMware si existe)</option>
              <option value="vmware" ${s.defaultHypervisor === 'vmware' ? 'selected' : ''}>VMware Workstation / Player</option>
              <option value="virtualbox" ${s.defaultHypervisor === 'virtualbox' ? 'selected' : ''}>Oracle VirtualBox</option>
            </select>
          </div>
          <div><label>Acción sobre launcher por defecto</label><select id="cfgStockAction"><option value="disable" ${s.stockLauncherAction === 'disable' ? 'selected' : ''}>Desactivar (reversible)</option><option value="uninstall_user0" ${s.stockLauncherAction === 'uninstall_user0' ? 'selected' : ''}>Desinstalar (usuario 0, root)</option><option value="keep" ${s.stockLauncherAction === 'keep' ? 'selected' : ''}>Conservar ambos</option></select></div>
          <div><label>Ruta personalizada de vmrun.exe (VMware)</label><input id="cfgVmrunPath" value="${esc(s.vmwareVmrunPath || '')}" placeholder="Detección automática" /></div>
          <div><label>Ruta personalizada de vmware-vdiskmanager.exe</label><input id="cfgVdiskPath" value="${esc(s.vmwareVdiskPath || '')}" placeholder="Detección automática" /></div>
          <div><label>Ruta personalizada de VBoxManage.exe</label><input id="cfgVboxPath" value="${esc(s.vboxManagePath || '')}" placeholder="Detección automática" /></div>
          <div><label>Ruta personalizada de adb.exe</label><input id="cfgAdbPath" value="${esc(s.adbPath || '')}" placeholder="Detección automática" /></div>
          <div><label>URL de NEXUS Search Backend</label><input id="cfgSearch" value="${esc(s.searchBackendUrl || '')}" /></div>
        </div>
        <label class="check-row" style="margin-top:12px">
          <input id="cfgKeepBg" type="checkbox" ${s.keepVmsInBackground !== false ? 'checked' : ''} />
          Ejecutar VMs en segundo plano por defecto (nogui / headless)
        </label>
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
          <p>Gracias a los proyectos de código abierto y tecnologías oficiales que hacen posible ejecutar Android con NEXUS Launcher sobre VMware Workstation/Player u Oracle VirtualBox en Windows.</p>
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
        <div class="mono">VMware y VMware Workstation son marcas registradas de Broadcom / VMware. Oracle y VirtualBox son marcas registradas de Oracle Corporation. Android es una marca registrada de Google LLC. NEXUS Desktop se distribuye como administrador independiente para facilitar la creación de máquinas virtuales Android y la instalación de NEXUS Launcher.</div>
      </div>`;
  }

  return {
    fmtBytes,
    esc,
    getResolvedEngine,
    engineLabel,
    renderStepList,
    renderProgressInner,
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
