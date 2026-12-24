'use strict';

const os = require('node:os');
const fs = require('node:fs');
const { execFileSync } = require('node:child_process');

/**
 * Detecta hardware real del host sin modificar ninguna configuración del sistema.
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
  const recommendations = buildRecommendations({ totalRamMb, cpuCores, freeDiskGb, arch, virtualization });

  const qemuBin = platform === 'win32' ? 'qemu-system-x86_64.exe' : 'qemu-system-x86_64';
  const qemuImgBin = platform === 'win32' ? 'qemu-img.exe' : 'qemu-img';
  const qemuPath = resolveBinary(qemuBin);
  const qemuImgPath = resolveBinary(qemuImgBin);
  const vboxManagePath = resolveBinary(
    platform === 'win32' ? 'VBoxManage.exe' : 'VBoxManage',
    platform === 'win32' ? ['C:\\Program Files\\Oracle\\VirtualBox\\VBoxManage.exe'] : []
  );
  const adbPath = resolveBinary(
    platform === 'win32' ? 'adb.exe' : 'adb',
    platform === 'win32'
      ? [
          process.env.LOCALAPPDATA ? `${process.env.LOCALAPPDATA}\\Android\\Sdk\\platform-tools\\adb.exe` : null,
          'C:\\Android\\platform-tools\\adb.exe'
        ].filter(Boolean)
      : []
  );

  const availableHypervisors = [];
  if (qemuPath) availableHypervisors.push('qemu');
  if (vboxManagePath) availableHypervisors.push('virtualbox');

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
    qemuInstalled: Boolean(qemuPath),
    qemuPath,
    qemuImgInstalled: Boolean(qemuImgPath),
    virtualboxInstalled: Boolean(vboxManagePath),
    vboxManagePath,
    adbInstalled: Boolean(adbPath),
    adbPath,
    availableHypervisors,
    recommendations
  };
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
      accelerator: kvmExists ? 'kvm' : 'tcg',
      label: kvmExists ? 'KVM disponible' : (cpuFlag ? 'VT-x/AMD-V detectado (sin /dev/kvm)' : 'Solo emulación por software (TCG)')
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
      const whpx = fs.existsSync('C:\\Windows\\System32\\WinHvPlatform.dll');
      return {
        supported: fwEnabled,
        accelerator: (fwEnabled && whpx) ? 'whpx' : 'tcg',
        label: fwEnabled && whpx
          ? 'Windows Hypervisor Platform (WHPX) listo'
          : fwEnabled
            ? 'Virtualización BIOS activa (habilitar WHPX opcionalmente)'
            : 'Virtualización desactivada en BIOS/UEFI'
      };
    } catch {
      return {
        supported: false,
        accelerator: 'tcg',
        label: 'No se pudo consultar el estado de virtualización (usa TCG como respaldo)'
      };
    }
  }
  return { supported: false, accelerator: 'tcg', label: 'Aceleración no verificada en esta plataforma' };
}

function buildRecommendations({ totalRamMb, cpuCores, freeDiskGb, arch, virtualization }) {
  const recRamMb = totalRamMb >= 16000 ? 4096 : totalRamMb >= 8000 ? 3072 : 2048;
  const recCores = Math.max(1, Math.min(4, Math.floor(cpuCores / 2) || 1));
  const preferredProfile = totalRamMb >= 12000 && cpuCores >= 6
    ? 'performance'
    : totalRamMb >= 6000 && cpuCores >= 4
      ? 'balanced'
      : 'low_power';

  const notes = [];
  if (arch !== 'x64') notes.push('Equipo de 32 bits o no x86_64: priorizar imágenes x86 (Android 9).');
  if (!virtualization.supported) notes.push('Activa VT-x / AMD-V en BIOS/UEFI y Windows Hypervisor Platform para mejor rendimiento.');
  if (freeDiskGb !== null && freeDiskGb < 20) notes.push('Espacio libre reducido (<20 GB). Usa discos dinámicos qcow2 de 12–16 GB.');

  return {
    recommendedRamMb: recRamMb,
    recommendedCpuCores: recCores,
    recommendedProfile: preferredProfile,
    recommendedAndroidVersion: totalRamMb >= 6000 ? '11' : totalRamMb >= 4000 ? '10' : '9',
    notes
  };
}

module.exports = { detectHardware, buildRecommendations };
