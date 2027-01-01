'use strict';

const path = require('node:path');
const crypto = require('node:crypto');

const VM_PROFILES = {
  low_power: {
    id: 'low_power',
    label: 'Bajo consumo',
    ramMb: 2048,
    cpuCores: 2,
    diskGb: 12,
    resolution: '1024x600',
    graphicsMode: 'vmsvga'
  },
  balanced: {
    id: 'balanced',
    label: 'Equilibrado',
    ramMb: 3072,
    cpuCores: 2,
    diskGb: 16,
    resolution: '1280x720',
    graphicsMode: 'vmsvga'
  },
  performance: {
    id: 'performance',
    label: 'Rendimiento',
    ramMb: 4096,
    cpuCores: 4,
    diskGb: 24,
    resolution: '1600x900',
    graphicsMode: 'vmsvga'
  }
};

function sanitizeVmName(name) {
  return String(name || 'NEXUS Android VM').trim().slice(0, 60) || 'NEXUS Android VM';
}

function normalizeHypervisor(raw) {
  return raw === 'vmware' ? 'vmware' : 'virtualbox';
}

function createVmRecord(input, baseDir) {
  const id = crypto.randomUUID();
  const profile = VM_PROFILES[input.profile] || VM_PROFILES.balanced;
  const hypervisor = normalizeHypervisor(input.hypervisor);
  const diskGb = Math.max(8, Math.min(256, Number(input.diskGb || profile.diskGb)));
  const vmDir = path.join(baseDir, 'vms', id);
  const diskExt = hypervisor === 'vmware' ? 'vmdk' : 'vdi';
  const diskPath = path.join(vmDir, `disk.${diskExt}`);
  const vmxPath = hypervisor === 'vmware' ? path.join(vmDir, `nexus-${id.slice(0, 8)}.vmx`) : null;
  const rawAdbPort = Number(input.adbPort || 5555);
  const adbPort = Number.isInteger(rawAdbPort) && rawAdbPort >= 1024 && rawAdbPort <= 65535 ? rawAdbPort : 5555;
  const replaceStockMode = ['disable', 'uninstall_user0', 'keep'].includes(input.replaceStockMode)
    ? input.replaceStockMode
    : 'disable';
  const vramMb = profile.id === 'performance' ? 128 : profile.id === 'balanced' ? 96 : 64;

  return {
    id,
    name: sanitizeVmName(input.name),
    androidVersion: String(input.androidVersion || '9'),
    architecture: input.architecture === 'x86' ? 'x86' : 'x86_64',
    hypervisor,
    vmwareProduct: input.vmwareProduct || 'ws',
    vmxPath,
    vboxVmName: `NEXUS-${id.slice(0, 8)}`,
    adbPort,
    guestIp: null,
    imageId: input.imageId || null,
    isoPath: input.isoPath || null,
    diskPath,
    vmDir,
    ramMb: Math.max(1024, Math.min(32768, Number(input.ramMb || profile.ramMb))),
    cpuCores: Math.max(1, Math.min(16, Number(input.cpuCores || profile.cpuCores))),
    vramMb,
    diskGb,
    resolution: input.resolution || profile.resolution,
    orientation: input.orientation === 'portrait' ? 'portrait' : 'landscape',
    networkMode: input.networkMode === 'offline' ? 'offline' : 'user_nat',
    graphicsMode: hypervisor === 'vmware' ? 'svga' : 'vmsvga',
    sharedFolderPath: input.sharedFolderPath || null,
    profile: profile.id,
    runInBackground: input.runInBackground !== false,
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

module.exports = {
  VM_PROFILES,
  sanitizeVmName,
  normalizeHypervisor,
  createVmRecord
};
