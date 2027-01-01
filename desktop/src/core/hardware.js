'use strict';

const os = require('node:os');
const fs = require('node:fs');
const { execFileSync } = require('node:child_process');

/**
 * Detecta hardware real del host y el estado de Oracle VirtualBox + ADB sin modificar el sistema.
 */
function detectHardware(options = {}) {
  const platform = options.platform || process.platform;
  const arch = options.arch || process.arch;
  const cpus = os.cpus() || [];
  const totalRamMb = Math.round(os.totalmem() / (1024 * 1024));
  const freeRamMb = Math.round(os.freemem() / (1024 * 1024));
  const cpuModel = cpus[0]?.model?.trim() || 'CPU desconocida';
  const cpuCores = cpus.length || 1;

  let freeDiskGb = null;
  try {
    const stat = fs.statfsSync(options.targetDir || os.homedir());
    freeDiskGb = Math.round(((stat.bavail * stat.bsize) / (1024 * 1024 * 1024)) * 10) / 10;
  } catch {
    freeDiskGb = null;
  }

  const virtualization = detectVirtualization(platform);
  const vboxManagePath = resolveBinary(
    platform === 'win32' ? 'VBoxManage.exe' : 'VBoxManage',
    platform === 'win32'
      ? [
          'C:\\Program Files\\Oracle\\VirtualBox\\VBoxManage.exe',
          process.env.VBOX_MSI_INSTALL_PATH ? `${process.env.VBOX_MSI_INSTALL_PATH}VBoxManage.exe` : null,
          process.env.VBOX_INSTALL_PATH ? `${process.env.VBOX_INSTALL_PATH}VBoxManage.exe` : null
        ].filter(Boolean)
      : ['/usr/bin/VBoxManage', '/usr/local/bin/VBoxManage']
  );

  const vboxInfo = vboxManagePath ? inspectVirtualBox(vboxManagePath) : { version: null, extPacks: [] };
  const adbPath = resolveBinary(
    platform === 'win32' ? 'adb.exe' : 'adb',
    platform === 'win32'
      ? [
          process.env.LOCALAPPDATA ? `${process.env.LOCALAPPDATA}\\Android\\Sdk\\platform-tools\\adb.exe` : null,
          'C:\\Android\\platform-tools\\adb.exe',
          'C:\\platform-tools\\adb.exe'
        ].filter(Boolean)
      : ['/usr/bin/adb', '/usr/local/bin/adb']
  );

  const recommendations = buildRecommendations({
    totalRamMb,
    cpuCores,
    freeDiskGb,
    arch,
    virtualization,
    virtualboxInstalled: Boolean(vboxManagePath)
  });

  return {
    platform,
    osRelease: os.release(),
    arch,
    is64Bit: arch === 'x64' || arch === 'arm64',
    cpuModel,
    cpuCores,
    totalRamMb,
    freeRamMb,
    freeDiskGb,
    virtualization,
    virtualboxInstalled: Boolean(vboxManagePath),
    vboxManagePath,
    vboxVersion: vboxInfo.version,
    vboxExtPacks: vboxInfo.extPacks,
    adbInstalled: Boolean(adbPath),
    adbPath,
    availableHypervisors: vboxManagePath ? ['virtualbox'] : [],
    recommendations
  };
}

function inspectVirtualBox(vboxManagePath) {
  let version = null;
  let extPacks = [];
  try {
    version = execFileSync(vboxManagePath, ['--version'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
      timeout: 3000
    }).trim() || null;
  } catch {
    version = null;
  }
  try {
    const out = execFileSync(vboxManagePath, ['list', 'extpacks'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
      timeout: 4000
    });
    extPacks = parseExtPacks(out);
  } catch {
    extPacks = [];
  }
  return { version, extPacks };
}

function parseExtPacks(output) {
  const packs = [];
  let current = null;
  for (const line of String(output || '').split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed) {
      if (current?.name) packs.push(current);
      current = null;
      continue;
    }
    const packMatch = trimmed.match(/^Pack no\.\s*\d+:\s*(.+)$/i);
    if (packMatch) {
      if (current?.name) packs.push(current);
      current = { name: packMatch[1].trim(), version: null, usable: false };
      continue;
    }
    if (!current) continue;
    if (/^Version:/i.test(trimmed)) current.version = trimmed.replace(/^Version:\s*/i, '').trim();
    if (/^Usable:/i.test(trimmed)) current.usable = /true/i.test(trimmed);
  }
  if (current?.name) packs.push(current);
  return packs;
}

function resolveBinary(name, fallbackPaths = []) {
  try {
    const cmd = process.platform === 'win32' ? 'where' : 'which';
    const out = execFileSync(cmd, [name], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout: 3000 })
      .split(/\r?\n/)
      .map((line) => line.trim())
      .find(Boolean);
    if (out) return out;
  } catch {
    // Continuar con rutas conocidas
  }
  for (const candidate of fallbackPaths) {
    if (candidate && fs.existsSync(candidate)) return candidate;
  }
  return null;
}

function detectVirtualization(platform) {
  if (platform === 'linux') {
    const kvmExists = fs.existsSync('/dev/kvm');
    let cpuFlag = false;
    try {
      const cpuinfo = fs.readFileSync('/proc/cpuinfo', 'utf8');
      cpuFlag = /\b(vmx|svm)\b/.test(cpuinfo);
    } catch {
      cpuFlag = false;
    }
    return {
      supported: cpuFlag || kvmExists,
      accelerator: kvmExists ? 'vt-x' : cpuFlag ? 'vt-x' : 'none',
      label: kvmExists ? 'Virtualización por hardware lista para VirtualBox' : (cpuFlag ? 'VT-x/AMD-V detectado en CPU' : 'Virtualización por hardware no detectada')
    };
  }
  if (platform === 'win32') {
    try {
      const out = execFileSync(
        'powershell.exe',
        ['-NoProfile', '-Command', '(Get-CimInstance Win32_Processor).VirtualizationFirmwareEnabled'],
        { encoding: 'utf8', timeout: 4000 }
      ).trim();
      const fwEnabled = /true/i.test(out);
      return {
        supported: fwEnabled,
        accelerator: fwEnabled ? 'vt-x' : 'none',
        label: fwEnabled
          ? 'VT-x / AMD-V habilitado en BIOS/UEFI (listo para VirtualBox)'
          : 'Virtualización desactivada en BIOS/UEFI'
      };
    } catch {
      return {
        supported: false,
        accelerator: 'unknown',
        label: 'No se pudo verificar VT-x / AMD-V en BIOS/UEFI'
      };
    }
  }
  return { supported: false, accelerator: 'unknown', label: 'Aceleración no verificada en esta plataforma' };
}

function buildRecommendations({ totalRamMb, cpuCores, freeDiskGb, arch, virtualization, virtualboxInstalled = true }) {
  const recRamMb = totalRamMb >= 16000 ? 4096 : totalRamMb >= 8000 ? 3072 : 2048;
  const recCores = Math.max(1, Math.min(4, Math.floor(cpuCores / 2) || 1));
  const preferredProfile = totalRamMb >= 12000 && cpuCores >= 6
    ? 'performance'
    : totalRamMb >= 6000 && cpuCores >= 4
      ? 'balanced'
      : 'low_power';

  const notes = [];
  if (!virtualboxInstalled) {
    notes.push('Oracle VirtualBox no está instalado. Usa la pestaña VirtualBox o el Asistente para descargarlo e instalarlo desde virtualbox.org/wiki/Downloads.');
  }
  if (arch !== 'x64') notes.push('Equipo de 32 bits o no x86_64: priorizar imágenes x86 (Android 9).');
  if (!virtualization.supported) notes.push('Activa VT-x / AMD-V en BIOS/UEFI para ejecutar Android fluido en VirtualBox.');
  if (freeDiskGb !== null && freeDiskGb < 20) notes.push('Espacio libre reducido (<20 GB). Usa discos dinámicos VDI de 12–16 GB.');

  return {
    recommendedRamMb: recRamMb,
    recommendedCpuCores: recCores,
    recommendedProfile: preferredProfile,
    recommendedAndroidVersion: totalRamMb >= 6000 ? '11' : totalRamMb >= 4000 ? '10' : '9',
    notes
  };
}

module.exports = { detectHardware, buildRecommendations, parseExtPacks, inspectVirtualBox };
