'use strict';

const fs = require('node:fs');
const path = require('node:path');
const https = require('node:https');
const { spawn, execFile } = require('node:child_process');
const { downloadFileWithProgress, verifyChecksum } = require('./downloader');

const VBOX_DOWNLOADS_PAGE = 'https://www.virtualbox.org/wiki/Downloads';
const VBOX_MIRROR_BASE = 'https://download.virtualbox.org/virtualbox';
const VBOX_LATEST_STABLE_URL = `${VBOX_MIRROR_BASE}/LATEST-STABLE.TXT`;
const VBOX_FALLBACK_VERSION = '7.2.24';
const VBOX_FALLBACK_BUILD = '175303';
const VBOX_VERSION_RE = /^\d+\.\d+\.\d+(?:[a-zA-Z0-9_-]{0,16})?$/;

function isValidVboxVersion(version) {
  return VBOX_VERSION_RE.test(String(version || '').trim());
}

function parseSha256Sums(rawText) {
  const result = { windowsExe: null, extPack: null, entries: [] };
  const lines = String(rawText || '').split(/\r?\n/);
  for (const line of lines) {
    const match = line.trim().match(/^([a-fA-F0-9]{64})\s+\*?([A-Za-z0-9._-]+)$/);
    if (!match) continue;
    const sha256 = match[1].toLowerCase();
    const fileName = match[2];
    result.entries.push({ fileName, sha256 });
    if (/^VirtualBox-[0-9.]+-[0-9]+-Win\.exe$/i.test(fileName)) {
      result.windowsExe = { fileName, sha256 };
    } else if (/^Oracle_(?:VM_)?VirtualBox_Extension_Pack-[0-9.]+(?:-[0-9]+)?\.vbox-extpack$/i.test(fileName)) {
      result.extPack = { fileName, sha256 };
    }
  }
  return result;
}

function fetchTextHttps(url, timeoutMs = 12000, maxBytes = 512 * 1024) {
  return new Promise((resolve, reject) => {
    let parsed;
    try {
      parsed = new URL(url);
    } catch {
      reject(new Error('URL de VirtualBox inválida.'));
      return;
    }
    if (parsed.protocol !== 'https:' || parsed.hostname.toLowerCase() !== 'download.virtualbox.org') {
      reject(new Error('Solo se permiten consultas HTTPS oficiales a download.virtualbox.org.'));
      return;
    }
    const req = https.get(url, {
      timeout: timeoutMs,
      headers: { 'User-Agent': 'NEXUS-Desktop/2.0' }
    }, (res) => {
      if (res.statusCode !== 200) {
        res.resume();
        reject(new Error(`Oracle VirtualBox respondió HTTP ${res.statusCode} en ${parsed.pathname}.`));
        return;
      }
      let data = '';
      res.on('data', (chunk) => {
        data += chunk;
        if (data.length > maxBytes) {
          res.destroy(new Error('Respuesta de VirtualBox demasiado grande.'));
        }
      });
      res.on('end', () => resolve(data));
      res.on('error', reject);
    });
    req.on('timeout', () => req.destroy(new Error('Tiempo de espera agotado al consultar Oracle VirtualBox.')));
    req.on('error', reject);
  });
}

async function fetchLatestVirtualBoxRelease({ fetcher = fetchTextHttps } = {}) {
  let version = VBOX_FALLBACK_VERSION;
  let live = true;
  try {
    const rawVersion = (await fetcher(VBOX_LATEST_STABLE_URL)).trim().split(/\s+/)[0];
    if (isValidVboxVersion(rawVersion)) {
      version = rawVersion;
    } else {
      live = false;
    }
  } catch {
    live = false;
  }

  const baseDirUrl = `${VBOX_MIRROR_BASE}/${version}`;
  const fallbackExe = `VirtualBox-${VBOX_FALLBACK_VERSION}-${VBOX_FALLBACK_BUILD}-Win.exe`;
  const fallbackExt = `Oracle_VirtualBox_Extension_Pack-${VBOX_FALLBACK_VERSION}.vbox-extpack`;

  if (live) {
    try {
      const sumsText = await fetcher(`${baseDirUrl}/SHA256SUMS`);
      const parsed = parseSha256Sums(sumsText);
      return {
        version,
        live: true,
        downloadsPage: VBOX_DOWNLOADS_PAGE,
        checksumsUrl: `${baseDirUrl}/SHA256SUMS`,
        windowsExe: parsed.windowsExe
          ? {
              fileName: parsed.windowsExe.fileName,
              url: `${baseDirUrl}/${parsed.windowsExe.fileName}`,
              sha256: parsed.windowsExe.sha256
            }
          : null,
        extPack: parsed.extPack
          ? {
              fileName: parsed.extPack.fileName,
              url: `${baseDirUrl}/${parsed.extPack.fileName}`,
              sha256: parsed.extPack.sha256
            }
          : null
      };
    } catch {
      live = false;
    }
  }

  return {
    version: VBOX_FALLBACK_VERSION,
    live: false,
    downloadsPage: VBOX_DOWNLOADS_PAGE,
    checksumsUrl: `${VBOX_MIRROR_BASE}/${VBOX_FALLBACK_VERSION}/SHA256SUMS`,
    windowsExe: {
      fileName: fallbackExe,
      url: `${VBOX_MIRROR_BASE}/${VBOX_FALLBACK_VERSION}/${fallbackExe}`,
      sha256: null
    },
    extPack: {
      fileName: fallbackExt,
      url: `${VBOX_MIRROR_BASE}/${VBOX_FALLBACK_VERSION}/${fallbackExt}`,
      sha256: null
    }
  };
}

async function downloadVirtualBoxComponent({ component = 'windowsExe', destDir, onProgress, signal }) {
  if (!['windowsExe', 'extPack'].includes(component)) {
    throw new Error('Componente de VirtualBox no válido.');
  }
  const release = await fetchLatestVirtualBoxRelease();
  const item = release[component];
  if (!item || !item.url || !item.fileName) {
    throw new Error(`No se encontró el paquete "${component}" en la versión ${release.version} de VirtualBox.`);
  }
  if (!item.sha256) {
    throw new Error(
      'No se pudo obtener el checksum oficial SHA256SUMS desde download.virtualbox.org. ' +
      'Verifica tu conexión o descarga manualmente desde virtualbox.org/wiki/Downloads.'
    );
  }

  const safeName = item.fileName.replace(/[^A-Za-z0-9._-]/g, '_');
  const resolvedDir = path.resolve(destDir);
  const destinationPath = path.resolve(resolvedDir, safeName);
  if (!destinationPath.startsWith(resolvedDir + path.sep)) {
    throw new Error('Ruta de destino no permitida.');
  }

  await downloadFileWithProgress({
    url: item.url,
    destinationPath,
    onProgress,
    signal,
    maxBytes: 400 * 1024 * 1024
  });

  const checksum = await verifyChecksum(destinationPath, item.sha256, 'sha256');
  if (!checksum.verified) {
    fs.rmSync(destinationPath, { force: true });
    throw new Error('La verificación SHA-256 oficial de Oracle VirtualBox falló. Archivo eliminado por seguridad.');
  }

  return {
    component,
    version: release.version,
    fileName: safeName,
    filePath: destinationPath,
    checksum,
    url: item.url
  };
}

function launchVirtualBoxInstaller(installerPath) {
  if (!installerPath || !fs.existsSync(installerPath) || !String(installerPath).toLowerCase().endsWith('.exe')) {
    throw new Error('El instalador oficial de VirtualBox (.exe) no existe.');
  }
  if (process.platform !== 'win32') {
    throw new Error('El instalador ejecutable de VirtualBox es solo para Windows 10/11.');
  }
  const child = spawn(installerPath, [], {
    detached: true,
    stdio: 'ignore'
  });
  child.unref();
  return { launched: true, pid: child.pid, installerPath };
}

async function installVirtualBoxExtPack(vboxManageBin, extPackPath, { confirmed = false } = {}) {
  if (!confirmed) {
    throw new Error('Debes aceptar la licencia Oracle PUEL/Personal Use antes de instalar el Extension Pack.');
  }
  if (!vboxManageBin) {
    throw new Error('VBoxManage no está disponible. Instala VirtualBox primero.');
  }
  if (!extPackPath || !fs.existsSync(extPackPath) || !String(extPackPath).toLowerCase().endsWith('.vbox-extpack')) {
    throw new Error('Archivo Extension Pack (.vbox-extpack) no válido.');
  }
  return new Promise((resolve, reject) => {
    execFile(
      vboxManageBin,
      ['extpack', 'install', '--replace', extPackPath],
      { encoding: 'utf8', timeout: 120000 },
      (err, stdout, stderr) => {
        if (err) {
          reject(new Error(`Error instalando Extension Pack: ${(stderr || stdout || err.message).trim()}`));
        } else {
          resolve({ ok: true, output: (stdout || '').trim() });
        }
      }
    );
  });
}

module.exports = {
  VBOX_DOWNLOADS_PAGE,
  VBOX_MIRROR_BASE,
  VBOX_LATEST_STABLE_URL,
  VBOX_FALLBACK_VERSION,
  isValidVboxVersion,
  parseSha256Sums,
  fetchLatestVirtualBoxRelease,
  downloadVirtualBoxComponent,
  launchVirtualBoxInstaller,
  installVirtualBoxExtPack
};
