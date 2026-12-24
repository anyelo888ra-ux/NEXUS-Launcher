'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { execFile } = require('node:child_process');

function runVbox(vboxManageBin, args, timeout = 30000) {
  return new Promise((resolve, reject) => {
    execFile(vboxManageBin, args, { encoding: 'utf8', timeout }, (err, stdout, stderr) => {
      if (err) {
        reject(new Error(`VirtualBox error (${args[0]}): ${(stderr || stdout || err.message).trim()}`));
      } else {
        resolve({ stdout: stdout || '', stderr: stderr || '' });
      }
    });
  });
}

function getVboxVmName(vm) {
  const raw = vm.vboxVmName || `NEXUS-${String(vm.id || 'vm').slice(0, 8)}`;
  const clean = raw.replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48);
  return clean || 'NEXUS-Android-VM';
}

function getVboxOsType(vm) {
  return vm.architecture === 'x86' ? 'Linux' : 'Linux_64';
}

function buildVboxCreateCommands(vm) {
  const name = getVboxVmName(vm);
  const adbPort = Number.isInteger(vm.adbPort) && vm.adbPort >= 1024 && vm.adbPort <= 65535 ? vm.adbPort : 5555;
  const vramMb = vm.profile === 'performance' ? 128 : vm.profile === 'balanced' ? 96 : 64;
  const diskSizeMb = Math.max(8192, Math.min(262144, Number(vm.diskGb || 16) * 1024));

  const commands = [
    ['createvm', '--name', name, '--ostype', getVboxOsType(vm), '--register', '--basefolder', path.dirname(vm.vmDir || '.')],
    [
      'modifyvm', name,
      '--memory', String(vm.ramMb || 3072),
      '--cpus', String(vm.cpuCores || 2),
      '--vram', String(vramMb),
      '--graphicscontroller', 'vmsvga',
      '--mouse', 'usbtablet',
      '--audio-enabled', 'on',
      '--ioapic', 'on',
      '--boot1', vm.isoPath ? 'dvd' : 'disk',
      '--boot2', 'disk',
      '--nic1', vm.networkMode === 'offline' ? 'none' : 'nat'
    ],
    ['createmedium', 'disk', '--filename', vm.diskPath, '--size', String(diskSizeMb), '--format', 'VDI'],
    ['storagectl', name, '--name', 'SATA', '--add', 'sata', '--controller', 'IntelAhci', '--portcount', '2'],
    ['storageattach', name, '--storagectl', 'SATA', '--port', '0', '--device', '0', '--type', 'hdd', '--medium', vm.diskPath]
  ];

  if (vm.networkMode !== 'offline') {
    commands.push(['modifyvm', name, '--natpf1', `nexus-adb,tcp,127.0.0.1,${adbPort},,5555`]);
  }

  if (vm.isoPath) {
    commands.push(['storageattach', name, '--storagectl', 'SATA', '--port', '1', '--device', '0', '--type', 'dvddrive', '--medium', vm.isoPath]);
  }

  return commands;
}

function buildVboxStartArgs(vm, { bootFromIso = false } = {}) {
  const name = getVboxVmName(vm);
  const pre = [];
  if (bootFromIso && vm.isoPath) {
    pre.push(['modifyvm', name, '--boot1', 'dvd', '--boot2', 'disk']);
    pre.push(['storageattach', name, '--storagectl', 'SATA', '--port', '1', '--device', '0', '--type', 'dvddrive', '--medium', vm.isoPath]);
  } else {
    pre.push(['modifyvm', name, '--boot1', 'disk', '--boot2', 'none']);
  }
  return { pre, start: ['startvm', name, '--type', 'gui'] };
}

function buildVboxStopArgs(vm, { force = false } = {}) {
  const name = getVboxVmName(vm);
  return ['controlvm', name, force ? 'poweroff' : 'acpipowerbutton'];
}

function buildVboxUnregisterArgs(vm, { deleteFiles = false } = {}) {
  const name = getVboxVmName(vm);
  return deleteFiles ? ['unregistervm', name, '--delete'] : ['unregistervm', name];
}

class VirtualBoxVmManager {
  constructor(vboxManageBin = null) {
    this.vboxManageBin = vboxManageBin || (process.platform === 'win32' ? 'VBoxManage.exe' : 'VBoxManage');
  }

  setBinary(binPath) {
    if (binPath) this.vboxManageBin = binPath;
  }

  async create(vm) {
    fs.mkdirSync(path.dirname(vm.diskPath), { recursive: true });
    const cmds = buildVboxCreateCommands(vm);
    for (const args of cmds) {
      await runVbox(this.vboxManageBin, args, 60000);
    }
    return { name: getVboxVmName(vm), commandsExecuted: cmds.length };
  }

  async start(vm, options = {}) {
    const plan = buildVboxStartArgs(vm, options);
    for (const args of plan.pre) {
      await runVbox(this.vboxManageBin, args, 15000);
    }
    await runVbox(this.vboxManageBin, plan.start, 30000);
    return { ok: true, name: getVboxVmName(vm) };
  }

  async stop(vm, options = {}) {
    await runVbox(this.vboxManageBin, buildVboxStopArgs(vm, options), 15000);
    return { ok: true };
  }

  async remove(vm, { deleteFiles = false } = {}) {
    await runVbox(this.vboxManageBin, buildVboxUnregisterArgs(vm, { deleteFiles }), 30000);
    return { ok: true };
  }

  async listRunningNames() {
    try {
      const { stdout } = await runVbox(this.vboxManageBin, ['list', 'runningvms'], 5000);
      return [...stdout.matchAll(/^"([^"]+)"/gm)].map((m) => m[1]);
    } catch {
      return [];
    }
  }
}

module.exports = {
  getVboxVmName,
  getVboxOsType,
  buildVboxCreateCommands,
  buildVboxStartArgs,
  buildVboxStopArgs,
  buildVboxUnregisterArgs,
  VirtualBoxVmManager
};
