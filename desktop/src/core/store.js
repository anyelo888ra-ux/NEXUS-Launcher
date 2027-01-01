'use strict';

const fs = require('node:fs');
const path = require('node:path');

const DEFAULT_STATE = {
  settings: {
    theme: 'dark',
    language: 'es',
    updateChannel: 'development',
    defaultHypervisor: 'auto', // 'auto' | 'vmware' | 'virtualbox'
    setupCompleted: false,
    adbPath: '',
    vboxManagePath: '',
    vmwareVmrunPath: '',
    vmwareVdiskPath: '',
    autoProvisionNexusOnInstall: true,
    stockLauncherAction: 'disable',
    searchBackendUrl: 'http://127.0.0.1:8787',
    browserPath: '',
    autoCheckUpdates: true,
    keepVmsInBackground: true
  },
  vms: [],
  downloads: [],
  logs: []
};

function normalizeHypervisorPref(raw) {
  if (raw === 'vmware' || raw === 'virtualbox' || raw === 'auto') return raw;
  return 'auto';
}

class DesktopStore {
  constructor(storageDir) {
    this.storageDir = storageDir;
    this.filePath = path.join(storageDir, 'nexus-desktop-state.json');
    fs.mkdirSync(storageDir, { recursive: true });
    this.state = this._load();
  }

  _load() {
    if (!fs.existsSync(this.filePath)) {
      return structuredClone(DEFAULT_STATE);
    }
    try {
      const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
      const settings = { ...DEFAULT_STATE.settings, ...(parsed.settings || {}) };
      // Migrar configuraciones heredadas (p. ej. motores eliminados) hacia 'auto'
      settings.defaultHypervisor = normalizeHypervisorPref(settings.defaultHypervisor);
      const vms = Array.isArray(parsed.vms)
        ? parsed.vms.map((vm) => ({
            ...vm,
            hypervisor: vm.hypervisor === 'vmware' ? 'vmware' : 'virtualbox'
          }))
        : [];
      return {
        settings,
        vms,
        downloads: Array.isArray(parsed.downloads) ? parsed.downloads : [],
        logs: Array.isArray(parsed.logs) ? parsed.logs.slice(-250) : []
      };
    } catch {
      return structuredClone(DEFAULT_STATE);
    }
  }

  save() {
    const tmp = `${this.filePath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  log(level, message, details = null) {
    this.state.logs.push({
      timestamp: new Date().toISOString(),
      level,
      message,
      details
    });
    if (this.state.logs.length > 250) {
      this.state.logs = this.state.logs.slice(-250);
    }
    this.save();
  }

  clearLogs() {
    this.state.logs = [];
    this.save();
    return true;
  }

  deleteVm(vmId, { confirmed = false, removeFiles = false } = {}) {
    if (!confirmed) {
      throw new Error('Se requiere confirmación explícita antes de eliminar una máquina virtual.');
    }
    const vm = this.state.vms.find((v) => v.id === vmId);
    if (!vm) return false;
    this.state.vms = this.state.vms.filter((v) => v.id !== vmId);
    const resolvedBase = path.resolve(this.storageDir);
    const resolvedVmDir = vm.vmDir ? path.resolve(vm.vmDir) : '';
    if (removeFiles && resolvedVmDir.startsWith(resolvedBase + path.sep) && fs.existsSync(resolvedVmDir)) {
      fs.rmSync(resolvedVmDir, { recursive: true, force: true });
    }
    this.log('info', `VM eliminada: ${vm.name}`);
    return true;
  }

  getStorageSummary() {
    const folderSize = (dirPath) => {
      if (!fs.existsSync(dirPath)) return 0;
      let total = 0;
      for (const entry of fs.readdirSync(dirPath, { withFileTypes: true })) {
        const full = path.join(dirPath, entry.name);
        if (entry.isDirectory()) total += folderSize(full);
        else total += fs.statSync(full).size;
      }
      return total;
    };
    return {
      storageDir: this.storageDir,
      vmsBytes: folderSize(path.join(this.storageDir, 'vms')),
      isosBytes: folderSize(path.join(this.storageDir, 'isos')),
      apksBytes: folderSize(path.join(this.storageDir, 'apks')),
      vboxBytes: folderSize(path.join(this.storageDir, 'virtualbox')),
      vmCount: this.state.vms.length
    };
  }
}

module.exports = { DesktopStore, DEFAULT_STATE, normalizeHypervisorPref };
