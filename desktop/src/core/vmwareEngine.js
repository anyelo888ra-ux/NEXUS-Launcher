'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { execFile, spawn } = require('node:child_process');

const SNAPSHOT_NAME_RE = /^[A-Za-z0-9._ -]{1,48}$/;

function isValidSnapshotName(name) {
  return SNAPSHOT_NAME_RE.test(String(name || '').trim());
}

function escapeVmxValue(val) {
  return String(val ?? '').replace(/\\/g, '\\\\').replace(/"/g, '').replace(/\r?\n/g, ' ');
}

/**
 * Genera un archivo .vmx válido para VMware Workstation / Player
 * optimizado para Android-x86 / Bliss OS con ejecución en segundo plano (nogui).
 */
function generateVmxConfig(vm, { vmdkPath, isoPath, bootFromIso = false } = {}) {
  const is32 = vm.architecture === 'x86';
  const memMb = Math.max(1024, Math.min(32768, Math.round(Number(vm.ramMb || 3072))));
  const cpus = Math.max(1, Math.min(16, Math.round(Number(vm.cpuCores || 2))));
  const vramMb = Math.max(32, Math.min(256, Math.round(Number(vm.vramMb || 96))));
  const vmdkFile = path.basename(vmdkPath || vm.diskPath || 'disk.vmdk');
  const hasIso = Boolean(isoPath);
  const safeName = escapeVmxValue(vm.name || 'NEXUS Android VM');
  const adbPort = Number.isInteger(vm.adbPort) ? vm.adbPort : 5555;
  const isoLine = hasIso
    ? [
        'sata0:1.present = "TRUE"',
        'sata0:1.deviceType = "cdrom-image"',
        `sata0:1.fileName = "${escapeVmxValue(isoPath)}"`,
        `sata0:1.startConnected = "${bootFromIso ? 'TRUE' : 'FALSE'}"`
      ]
    : ['sata0:1.present = "FALSE"'];

  const netLines = vm.networkMode === 'offline'
    ? ['ethernet0.present = "FALSE"']
    : [
        'ethernet0.present = "TRUE"',
        'ethernet0.connectionType = "nat"',
        'ethernet0.virtualDev = "e1000"',
        'ethernet0.addressType = "generated"',
        'ethernet0.startConnected = "TRUE"'
      ];

  return [
    '.encoding = "UTF-8"',
    'config.version = "8"',
    'virtualHW.version = "19"',
    'virtualHW.productCompatibility = "hosted"',
    `displayName = "${safeName}"`,
    `guestOS = "${is32 ? 'otherlinux' : 'otherlinux-64'}"`,
    `annotation = "NEXUS Desktop Android VM (Android ${escapeVmxValue(vm.androidVersion || '9')}) · ADB port ${adbPort}"`,
    `memsize = "${memMb}"`,
    `numvcpus = "${cpus}"`,
    `cpuid.coresPerSocket = "${cpus}"`,
    'firmware = "bios"',
    `bios.bootOrder = "${bootFromIso && hasIso ? 'cdrom,hdd' : 'hdd,cdrom'}"`,
    'bios.bootDelay = "1000"',
    'pciBridge0.present = "TRUE"',
    'pciBridge4.present = "TRUE"',
    'pciBridge4.virtualDev = "pcieRootPort"',
    'pciBridge5.present = "TRUE"',
    'pciBridge5.virtualDev = "pcieRootPort"',
    'sata0.present = "TRUE"',
    'sata0:0.present = "TRUE"',
    `sata0:0.fileName = "${escapeVmxValue(vmdkFile)}"`,
    ...isoLine,
    ...netLines,
    'svga.present = "TRUE"',
    `svga.graphicsMemoryKB = "${vramMb * 1024}"`,
    'mks.enable3d = "TRUE"',
    'sound.present = "TRUE"',
    'sound.autoDetect = "TRUE"',
    'usb.present = "TRUE"',
    'ehci.present = "TRUE"',
    'isolation.tools.copy.disable = "FALSE"',
    'isolation.tools.paste.disable = "FALSE"',
    'gui.exitOnCLIHLT = "TRUE"',
    'powerType.powerOff = "soft"',
    'powerType.powerOn = "soft"',
    'powerType.suspend = "soft"',
    'powerType.reset = "soft"',
    'nvram = "nvram.bin"',
    'msg.autoAnswer = "TRUE"',
    ''
  ].join('\r\n');
}

function updateVmxBootOrder(vmxPath, { bootFromIso = false, isoPath = null } = {}) {
  if (!vmxPath || !fs.existsSync(vmxPath)) return;
  let content = fs.readFileSync(vmxPath, 'utf8');
  const setKey = (key, val) => {
    const re = new RegExp(`^${key.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\s*=.*$`, 'm');
    const line = `${key} = "${escapeVmxValue(val)}"`;
    if (re.test(content)) content = content.replace(re, line);
    else content = `${content.trimEnd()}\r\n${line}\r\n`;
  };
  const hasIso = Boolean(isoPath);
  setKey('bios.bootOrder', bootFromIso && hasIso ? 'cdrom,hdd' : 'hdd,cdrom');
  if (hasIso) {
    setKey('sata0:1.present', 'TRUE');
    setKey('sata0:1.deviceType', 'cdrom-image');
    setKey('sata0:1.fileName', isoPath);
    setKey('sata0:1.startConnected', bootFromIso ? 'TRUE' : 'FALSE');
  } else {
    setKey('sata0:1.startConnected', 'FALSE');
  }
  fs.writeFileSync(vmxPath, content, 'utf8');
}

function runBin(bin, args, timeout = 30000) {
  return new Promise((resolve, reject) => {
    execFile(bin, args, { encoding: 'utf8', timeout, windowsHide: true }, (err, stdout, stderr) => {
      if (err) {
        reject(new Error(`VMware error (${args[0]}): ${(stderr || stdout || err.message).trim()}`));
      } else {
        resolve({ stdout: stdout || '', stderr: stderr || '' });
      }
    });
  });
}

function parseVmrunList(output) {
  const lines = String(output || '').split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  return lines.filter((l) => !/^Total running VMs:/i.test(l));
}

function parseVmrunSnapshots(output) {
  const lines = String(output || '').split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  return lines
    .filter((l) => !/^Total snapshots:/i.test(l))
    .map((name) => ({ name, uuid: null, description: 'VMware snapshot' }));
}

function buildVmrunHostFlag(vm) {
  return vm?.vmwareProduct === 'player' ? 'player' : 'ws';
}

function buildVdiskCreateArgs(vmdkPath, diskGb = 16) {
  const sizeGb = Math.max(8, Math.min(256, Math.round(Number(diskGb || 16))));
  // -t 0 = single growable virtual disk (thin provisioned, fast creation)
  return ['-c', '-s', `${sizeGb}GB`, '-a', 'lsilogic', '-t', '0', vmdkPath];
}

function buildVmrunStartArgs(vmxPath, { hostType = 'ws', headless = true } = {}) {
  return ['-T', hostType, 'start', vmxPath, headless ? 'nogui' : 'gui'];
}

function buildVmrunStopArgs(vmxPath, { hostType = 'ws', force = false } = {}) {
  return ['-T', hostType, 'stop', vmxPath, force ? 'hard' : 'soft'];
}

class VmwareVmManager {
  constructor({ vmrunBin = null, vdiskBin = null, guiBin = null, hostType = 'ws' } = {}) {
    this.vmrunBin = vmrunBin || (process.platform === 'win32' ? 'vmrun.exe' : 'vmrun');
    this.vdiskBin = vdiskBin || null;
    this.guiBin = guiBin || null;
    this.hostType = hostType || 'ws';
  }

  setBinaries({ vmrunBin, vdiskBin, guiBin, hostType } = {}) {
    if (vmrunBin) this.vmrunBin = vmrunBin;
    if (vdiskBin !== undefined) this.vdiskBin = vdiskBin;
    if (guiBin !== undefined) this.guiBin = guiBin;
    if (hostType) this.hostType = hostType;
  }

  async _execVmrun(argsBuilder, vm, timeout = 30000) {
    const primary = vm?.vmwareProduct === 'player' ? 'player' : this.hostType;
    const fallback = primary === 'ws' ? 'player' : 'ws';
    try {
      return await runBin(this.vmrunBin, argsBuilder(primary), timeout);
    } catch (err) {
      if (/Cannot find|Invalid|unsupported|product|license/i.test(err.message)) {
        return await runBin(this.vmrunBin, argsBuilder(fallback), timeout);
      }
      throw err;
    }
  }

  async create(vm) {
    const vmDir = vm.vmDir;
    fs.mkdirSync(vmDir, { recursive: true });
    const vmdkPath = vm.diskPath;
    const vmxPath = vm.vmxPath || path.join(vmDir, `${path.basename(vmDir)}.vmx`);

    if (!this.vdiskBin) {
      throw new Error(
        'No se encontró vmware-vdiskmanager.exe en tu instalación de VMware. Asegúrate de tener VMware Workstation instalado o indica su ruta en Configuración.'
      );
    }

    await runBin(this.vdiskBin, buildVdiskCreateArgs(vmdkPath, vm.diskGb), 60000);
    const vmxContent = generateVmxConfig(vm, {
      vmdkPath,
      isoPath: vm.isoPath || null,
      bootFromIso: Boolean(vm.isoPath)
    });
    fs.writeFileSync(vmxPath, vmxContent, 'utf8');
    return { vmxPath, vmdkPath, hostType: this.hostType };
  }

  async start(vm, { bootFromIso = false, headless = true } = {}) {
    const vmxPath = vm.vmxPath;
    if (!vmxPath || !fs.existsSync(vmxPath)) {
      throw new Error('No se encontró el archivo .vmx de esta máquina virtual VMware.');
    }
    updateVmxBootOrder(vmxPath, { bootFromIso, isoPath: vm.isoPath || null });
    await this._execVmrun(
      (hostType) => buildVmrunStartArgs(vmxPath, { hostType, headless }),
      vm,
      45000
    );
    return { ok: true, vmxPath, headless: Boolean(headless) };
  }

  async stop(vm, { force = false } = {}) {
    const vmxPath = vm.vmxPath;
    if (!vmxPath) return { ok: true };
    await this._execVmrun(
      (hostType) => buildVmrunStopArgs(vmxPath, { hostType, force }),
      vm,
      25000
    );
    return { ok: true };
  }

  async pause(vm) {
    await this._execVmrun((hostType) => ['-T', hostType, 'suspend', vm.vmxPath, 'soft'], vm, 25000);
    return { ok: true };
  }

  async resume(vm, { headless = true } = {}) {
    await this._execVmrun(
      (hostType) => buildVmrunStartArgs(vm.vmxPath, { hostType, headless }),
      vm,
      30000
    );
    return { ok: true };
  }

  async reset(vm) {
    await this._execVmrun((hostType) => ['-T', hostType, 'reset', vm.vmxPath, 'soft'], vm, 25000);
    return { ok: true };
  }

  async getGuestIp(vm) {
    try {
      const { stdout } = await this._execVmrun(
        (hostType) => ['-T', hostType, 'getGuestIPAddress', vm.vmxPath],
        vm,
        5000
      );
      const ip = String(stdout || '').trim();
      return /^\d{1,3}(\.\d{1,3}){3}$/.test(ip) ? ip : null;
    } catch {
      return null;
    }
  }

  async listRunningVmxPaths() {
    try {
      const { stdout } = await runBin(this.vmrunBin, ['list'], 6000);
      return parseVmrunList(stdout);
    } catch {
      return [];
    }
  }

  async listSnapshots(vm) {
    try {
      const { stdout } = await this._execVmrun(
        (hostType) => ['-T', hostType, 'listSnapshots', vm.vmxPath],
        vm,
        10000
      );
      return parseVmrunSnapshots(stdout);
    } catch {
      return [];
    }
  }

  async takeSnapshot(vm, snapshotName) {
    const cleanName = String(snapshotName || '').trim();
    if (!isValidSnapshotName(cleanName)) {
      throw new Error('Nombre de snapshot inválido (usa letras, números, espacios, ".", "_" o "-").');
    }
    await this._execVmrun(
      (hostType) => ['-T', hostType, 'snapshot', vm.vmxPath, cleanName],
      vm,
      60000
    );
    return { ok: true, name: cleanName };
  }

  async restoreSnapshot(vm, snapshotName) {
    const cleanName = String(snapshotName || '').trim();
    if (!isValidSnapshotName(cleanName)) throw new Error('Nombre de snapshot inválido.');
    await this._execVmrun(
      (hostType) => ['-T', hostType, 'revertToSnapshot', vm.vmxPath, cleanName],
      vm,
      60000
    );
    return { ok: true, name: cleanName };
  }

  async deleteSnapshot(vm, snapshotName) {
    const cleanName = String(snapshotName || '').trim();
    if (!isValidSnapshotName(cleanName)) throw new Error('Nombre de snapshot inválido.');
    await this._execVmrun(
      (hostType) => ['-T', hostType, 'deleteSnapshot', vm.vmxPath, cleanName],
      vm,
      60000
    );
    return { ok: true, name: cleanName };
  }

  async remove(vm) {
    if (vm?.vmxPath && fs.existsSync(vm.vmxPath)) {
      await this.stop(vm, { force: true }).catch(() => {});
    }
    return { ok: true };
  }

  openGui(vm = null) {
    if (!this.guiBin || !fs.existsSync(this.guiBin)) {
      throw new Error('No se encontró el ejecutable de VMware Workstation / Player.');
    }
    const args = vm?.vmxPath && fs.existsSync(vm.vmxPath) ? [vm.vmxPath] : [];
    const child = spawn(this.guiBin, args, { detached: true, stdio: 'ignore' });
    child.unref();
    return { ok: true };
  }
}

module.exports = {
  isValidSnapshotName,
  generateVmxConfig,
  updateVmxBootOrder,
  parseVmrunList,
  parseVmrunSnapshots,
  buildVmrunHostFlag,
  buildVdiskCreateArgs,
  buildVmrunStartArgs,
  buildVmrunStopArgs,
  VmwareVmManager
};
