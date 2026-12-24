'use strict';

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawn, execFile } = require('node:child_process');

const VM_PROFILES = {
  low_power: {
    id: 'low_power',
    label: 'Bajo consumo',
    ramMb: 2048,
    cpuCores: 2,
    diskGb: 12,
    resolution: '1024x600',
    graphicsMode: 'std'
  },
  balanced: {
    id: 'balanced',
    label: 'Equilibrado',
    ramMb: 3072,
    cpuCores: 2,
    diskGb: 16,
    resolution: '1280x720',
    graphicsMode: 'auto'
  },
  performance: {
    id: 'performance',
    label: 'Rendimiento',
    ramMb: 4096,
    cpuCores: 4,
    diskGb: 24,
    resolution: '1600x900',
    graphicsMode: 'virtio'
  }
};

function sanitizeVmName(name) {
  return String(name || 'NEXUS Android VM').trim().slice(0, 60) || 'NEXUS Android VM';
}

function createVmRecord(input, baseDir) {
  const id = crypto.randomUUID();
  const profile = VM_PROFILES[input.profile] || VM_PROFILES.balanced;
  const diskGb = Math.max(8, Math.min(256, Number(input.diskGb || profile.diskGb)));
  const hypervisor = input.hypervisor === 'virtualbox' ? 'virtualbox' : 'qemu';
  const vmDir = path.join(baseDir, 'vms', id);
  const diskPath = path.join(vmDir, hypervisor === 'virtualbox' ? 'disk.vdi' : 'disk.qcow2');
  const rawAdbPort = Number(input.adbPort || 5555);
  const adbPort = Number.isInteger(rawAdbPort) && rawAdbPort >= 1024 && rawAdbPort <= 65535 ? rawAdbPort : 5555;
  const replaceStockMode = ['disable', 'uninstall_user0', 'keep'].includes(input.replaceStockMode)
    ? input.replaceStockMode
    : 'disable';

  return {
    id,
    name: sanitizeVmName(input.name),
    androidVersion: String(input.androidVersion || '9'),
    architecture: input.architecture === 'x86' ? 'x86' : 'x86_64',
    hypervisor,
    vboxVmName: hypervisor === 'virtualbox' ? `NEXUS-${id.slice(0, 8)}` : null,
    adbPort,
    imageId: input.imageId || null,
    isoPath: input.isoPath || null,
    diskPath,
    vmDir,
    ramMb: Math.max(1024, Math.min(32768, Number(input.ramMb || profile.ramMb))),
    cpuCores: Math.max(1, Math.min(16, Number(input.cpuCores || profile.cpuCores))),
    diskGb,
    resolution: input.resolution || profile.resolution,
    orientation: input.orientation === 'portrait' ? 'portrait' : 'landscape',
    networkMode: input.networkMode === 'offline' ? 'offline' : 'user_nat',
    graphicsMode: ['auto', 'std', 'virtio', 'swangle'].includes(input.graphicsMode) ? input.graphicsMode : profile.graphicsMode,
    sharedFolderPath: input.sharedFolderPath || null,
    profile: profile.id,
    autoProvisionOnInstall: input.autoProvisionOnInstall !== false,
    useRootForLauncherSwap: input.useRootForLauncherSwap !== false,
    replaceStockMode,
    stockLauncherPackage: input.stockLauncherPackage || null,
    nexusProvisioned: Boolean(input.nexusProvisioned),
    nexusVersionInstalled: input.nexusVersionInstalled || null,
    status: 'stopped',
    installed: false,
    createdAt: new Date().toISOString()
  };
}

function buildQemuBinary(vm, platform = process.platform) {
  const base = vm.architecture === 'x86' ? 'qemu-system-i386' : 'qemu-system-x86_64';
  return platform === 'win32' ? `${base}.exe` : base;
}

function buildQemuArgs(vm, { accelerator = 'tcg', bootFromIso = false } = {}) {
  const args = [
    '-name', vm.name,
    '-m', String(vm.ramMb),
    '-smp', String(vm.cpuCores),
    '-machine', accelerator === 'whpx' ? 'q35,accel=whpx' : accelerator === 'kvm' ? 'q35,accel=kvm' : 'q35,accel=tcg',
    '-drive', `file=${vm.diskPath},if=virtio,format=qcow2`,
    '-boot', bootFromIso ? 'order=d,menu=on' : 'order=c',
    '-device', 'usb-ehci',
    '-device', 'usb-tablet'
  ];

  const [w, h] = String(vm.resolution || '1280x720').split('x').map((n) => Number(n) || 0);
  const vga = vm.graphicsMode === 'virtio' ? 'virtio-vga' : 'std';
  if (w > 0 && h > 0) {
    args.push('-vga', vga, '-device', `VGA,xres=${vm.orientation === 'portrait' ? h : w},yres=${vm.orientation === 'portrait' ? w : h}`);
  } else {
    args.push('-vga', vga);
  }

  if (vm.networkMode === 'user_nat') {
    const adbPort = Number.isInteger(vm.adbPort) && vm.adbPort >= 1024 && vm.adbPort <= 65535 ? vm.adbPort : 5555;
    args.push('-netdev', `user,id=net0,hostfwd=tcp:127.0.0.1:${adbPort}-:5555`, '-device', 'e1000,netdev=net0');
  } else {
    args.push('-nic', 'none');
  }

  if (bootFromIso && vm.isoPath) {
    args.push('-cdrom', vm.isoPath);
  }

  if (vm.sharedFolderPath && fs.existsSync(vm.sharedFolderPath)) {
    args.push('-drive', `file=fat:rw:${vm.sharedFolderPath},format=raw,media=disk`);
  }

  return args;
}

function createVirtualDisk(diskPath, diskGb, platform = process.platform) {
  fs.mkdirSync(path.dirname(diskPath), { recursive: true });
  const bin = platform === 'win32' ? 'qemu-img.exe' : 'qemu-img';
  return new Promise((resolve, reject) => {
    execFile(bin, ['create', '-f', 'qcow2', diskPath, `${diskGb}G`], (err, stdout, stderr) => {
      if (err) reject(new Error(`Error creando disco virtual qcow2 (¿está instalado QEMU?): ${stderr || err.message}`));
      else resolve({ diskPath, stdout });
    });
  });
}

class QemuVmManager {
  constructor() {
    this.running = new Map();
  }

  isRunning(vmId) {
    return this.running.has(vmId);
  }

  start(vm, options = {}) {
    if (this.running.has(vm.id)) {
      throw new Error('La máquina virtual ya está en ejecución.');
    }
    if (!fs.existsSync(vm.diskPath)) {
      throw new Error('No se encontró el disco virtual qcow2 de esta VM.');
    }
    const bin = buildQemuBinary(vm);
    const args = buildQemuArgs(vm, options);
    const child = spawn(bin, args, { stdio: 'ignore' });
    this.running.set(vm.id, child);
    child.on('exit', () => {
      this.running.delete(vm.id);
    });
    return { pid: child.pid, command: [bin, ...args] };
  }

  stop(vmId) {
    const child = this.running.get(vmId);
    if (!child) return false;
    child.kill('SIGTERM');
    this.running.delete(vmId);
    return true;
  }

  stopAll() {
    for (const vmId of [...this.running.keys()]) {
      this.stop(vmId);
    }
  }
}

module.exports = {
  VM_PROFILES,
  createVmRecord,
  buildQemuBinary,
  buildQemuArgs,
  createVirtualDisk,
  QemuVmManager
};
