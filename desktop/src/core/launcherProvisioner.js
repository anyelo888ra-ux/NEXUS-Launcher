'use strict';

const fs = require('node:fs');
const path = require('node:path');
const https = require('node:https');
const { execFile } = require('node:child_process');
const { downloadFileWithProgress, verifyChecksum, isTrustedHttpsUrl } = require('./downloader');
const { selectReleaseForChannel } = require('./updater');

const NEXUS_PACKAGE = 'ai.nexus.launcher';
const REPO_RELEASES_API = 'https://api.github.com/repos/anyelo888ra-ux/NEXUS-Launcher/releases';
const PACKAGE_RE = /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$/;
const SERIAL_RE = /^[a-zA-Z0-9._:-]{3,64}$/;

function isValidPackageName(pkg) {
  return PACKAGE_RE.test(String(pkg || '').trim());
}

function isValidSerial(serial) {
  return SERIAL_RE.test(String(serial || '').trim());
}

function extractSha256FromNotes(body) {
  const match = String(body || '').match(/\b([a-fA-F0-9]{64})\b/);
  return match ? match[1].toLowerCase() : null;
}

function defaultExecAdb(adbBin, args, timeout = 45000) {
  return new Promise((resolve, reject) => {
    execFile(adbBin, args, { encoding: 'utf8', timeout }, (err, stdout, stderr) => {
      if (err) {
        reject(new Error(`ADB error (${args.join(' ')}): ${(stderr || stdout || err.message).trim()}`));
      } else {
        resolve({ stdout: stdout || '', stderr: stderr || '' });
      }
    });
  });
}

function fetchJsonHttps(url) {
  return new Promise((resolve, reject) => {
    https.get(url, {
      headers: {
        'User-Agent': 'NEXUS-Desktop/2.0',
        Accept: 'application/vnd.github+json'
      }
    }, (res) => {
      if (res.statusCode !== 200) {
        res.resume();
        reject(new Error(`GitHub Releases respondió HTTP ${res.statusCode}.`));
        return;
      }
      let data = '';
      res.on('data', (chunk) => {
        data += chunk;
        if (data.length > 2 * 1024 * 1024) res.destroy(new Error('Respuesta de releases demasiado grande.'));
      });
      res.on('end', () => {
        try {
          resolve(JSON.parse(data));
        } catch {
          reject(new Error('No se pudo analizar la respuesta de GitHub Releases.'));
        }
      });
    }).on('error', reject);
  });
}

async function fetchLatestNexusApkInfo(channel = 'stable') {
  const releases = await fetchJsonHttps(REPO_RELEASES_API);
  if (!Array.isArray(releases)) {
    throw new Error('Formato inesperado de GitHub Releases.');
  }
  const chosen = selectReleaseForChannel(releases, channel);
  if (!chosen) {
    throw new Error(`No hay releases publicadas en el canal "${channel}".`);
  }
  const apkAsset = (chosen.assets || []).find((a) => String(a.name || '').toLowerCase().endsWith('.apk'));
  if (!apkAsset || !isTrustedHttpsUrl(apkAsset.browser_download_url)) {
    throw new Error(`La versión ${chosen.tag_name} no incluye un APK descargable por HTTPS desde GitHub Releases.`);
  }
  return {
    tagName: chosen.tag_name,
    releaseTitle: chosen.name || chosen.tag_name,
    publishedAt: chosen.published_at || null,
    apkName: String(apkAsset.name).replace(/[^a-zA-Z0-9._-]/g, '_'),
    apkSizeBytes: Number(apkAsset.size || 0),
    downloadUrl: apkAsset.browser_download_url,
    expectedSha256: extractSha256FromNotes(chosen.body)
  };
}

async function downloadNexusLauncherApk({ destDir, channel = 'stable', onProgress, signal }) {
  const info = await fetchLatestNexusApkInfo(channel);
  const resolvedDestDir = path.resolve(destDir);
  const destinationPath = path.resolve(resolvedDestDir, info.apkName);
  if (!destinationPath.startsWith(resolvedDestDir + path.sep)) {
    throw new Error('Nombre de archivo APK no válido.');
  }
  await downloadFileWithProgress({
    url: info.downloadUrl,
    destinationPath,
    onProgress,
    signal,
    maxBytes: 250 * 1024 * 1024
  });
  const checksum = await verifyChecksum(destinationPath, info.expectedSha256, 'sha256');
  if (info.expectedSha256 && !checksum.verified) {
    fs.rmSync(destinationPath, { force: true });
    throw new Error('La verificación SHA-256 del APK descargado falló. Archivo eliminado por seguridad.');
  }
  return { ...info, apkPath: destinationPath, checksum };
}

function parseDefaultLauncherOutput(output) {
  const lines = String(output || '')
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
  for (let i = lines.length - 1; i >= 0; i -= 1) {
    const line = lines[i];
    if (line.includes('/')) {
      const pkg = line.split('/')[0].trim();
      if (isValidPackageName(pkg)) return { component: line, packageName: pkg };
    }
  }
  return null;
}

function parseHomeActivityForNexus(output) {
  const lines = String(output || '')
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
  for (const line of lines) {
    if (line.startsWith(`${NEXUS_PACKAGE}/`)) return line;
  }
  return `${NEXUS_PACKAGE}/com.example.MainActivity`;
}

function buildStockLauncherActionArgs(stockPackage, mode = 'disable') {
  if (!isValidPackageName(stockPackage)) {
    throw new Error(`Nombre de paquete del launcher inválido: "${stockPackage}".`);
  }
  if (stockPackage === NEXUS_PACKAGE) {
    throw new Error('Protección activa: no se permite desactivar o desinstalar NEXUS Launcher.');
  }
  if (mode === 'uninstall_user0') {
    return ['shell', 'pm', 'uninstall', '--user', '0', stockPackage];
  }
  if (mode === 'disable') {
    return ['shell', 'pm', 'disable-user', '--user', '0', stockPackage];
  }
  return null;
}

function buildRestoreStockLauncherArgs(stockPackage, mode = 'disable') {
  if (!isValidPackageName(stockPackage)) {
    throw new Error(`Nombre de paquete inválido para restaurar: "${stockPackage}".`);
  }
  if (mode === 'uninstall_user0') {
    return ['shell', 'cmd', 'package', 'install-existing', stockPackage];
  }
  return ['shell', 'pm', 'enable', stockPackage];
}

async function listAdbDevices(adbBin, execAdb = defaultExecAdb) {
  const { stdout } = await execAdb(adbBin, ['devices'], 10000);
  return stdout
    .split(/\r?\n/)
    .slice(1)
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
      const [serial, state] = line.split(/\s+/);
      return { serial, state };
    })
    .filter((d) => isValidSerial(d.serial));
}

async function provisionNexusLauncherInVm({
  adbBin,
  serial,
  apkPath,
  useRoot = true,
  replaceStockMode = 'disable',
  confirmed = false,
  onStep = () => {},
  execAdb = defaultExecAdb
}) {
  if (!adbBin) {
    throw new Error('ADB no está disponible. Instala Android Platform Tools o indica la ruta en Configuración.');
  }
  if (!isValidSerial(serial)) {
    throw new Error('Dirección/serial ADB no válido.');
  }
  if (!apkPath || !fs.existsSync(apkPath) || !String(apkPath).toLowerCase().endsWith('.apk')) {
    throw new Error('Selecciona o descarga un archivo APK válido de NEXUS Launcher.');
  }
  if (replaceStockMode !== 'keep' && !confirmed) {
    throw new Error('Debes confirmar explícitamente antes de desactivar o desinstalar el launcher por defecto dentro de la VM.');
  }

  const report = {
    serial,
    apkPath,
    rootGranted: false,
    previousLauncher: null,
    nexusComponent: null,
    stockAction: 'skipped',
    steps: []
  };

  const emit = (step, status, detail) => {
    const entry = { step, status, detail, at: new Date().toISOString() };
    report.steps.push(entry);
    onStep(entry);
  };

  // 1. Conectar al dispositivo virtual si es TCP host:port
  if (serial.includes(':')) {
    emit('connect_vm', 'running', `Conectando con la VM en ${serial}...`);
    await execAdb(adbBin, ['connect', serial], 15000);
    emit('connect_vm', 'done', `Conectado a ${serial}.`);
  }

  // 2. Activar y verificar root en la VM si el usuario lo solicitó
  if (useRoot) {
    emit('enable_root', 'running', 'Solicitando permisos de root en la VM Android...');
    try {
      await execAdb(adbBin, ['-s', serial, 'root'], 15000);
    } catch (err) {
      emit('enable_root', 'warn', `adb root no aceptado directamente (${err.message}). Probando verificación por shell/su...`);
    }
    try {
      const who = await execAdb(adbBin, ['-s', serial, 'shell', 'id'], 10000);
      if (/uid=0\(root\)/i.test(who.stdout)) {
        report.rootGranted = true;
        emit('enable_root', 'done', 'Permisos de root confirmados en la VM (uid=0).');
      } else {
        const suCheck = await execAdb(adbBin, ['-s', serial, 'shell', 'su', '-c', 'id'], 10000).catch(() => ({ stdout: '' }));
        if (/uid=0\(root\)/i.test(suCheck.stdout)) {
          report.rootGranted = true;
          emit('enable_root', 'done', 'Permisos de root confirmados mediante su en la VM.');
        } else {
          emit('enable_root', 'warn', 'La VM no concedió root; se continuará con permisos ADB de usuario.');
        }
      }
    } catch {
      emit('enable_root', 'warn', 'No se pudo verificar root en la VM; se continuará con ADB estándar.');
    }
  }

  // 3. Detectar launcher predeterminado actual para poder restaurarlo si hace falta
  emit('detect_stock', 'running', 'Detectando el launcher actual de la VM...');
  const resolvedStock = await execAdb(
    adbBin,
    ['-s', serial, 'shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'],
    12000
  ).catch(() => ({ stdout: '' }));
  const stock = parseDefaultLauncherOutput(resolvedStock.stdout);
  if (stock && stock.packageName !== NEXUS_PACKAGE) {
    report.previousLauncher = stock.packageName;
    emit('detect_stock', 'done', `Launcher actual detectado: ${stock.packageName}`);
  } else {
    emit('detect_stock', 'done', stock ? 'NEXUS Launcher ya era el inicio activo.' : 'No se detectó un único launcher previo.');
  }

  // 4. Instalar NEXUS Launcher APK
  emit('install_nexus', 'running', `Instalando ${path.basename(apkPath)} en la VM...`);
  await execAdb(adbBin, ['-s', serial, 'install', '-r', '-g', apkPath], 120000);
  emit('install_nexus', 'done', 'NEXUS Launcher instalado correctamente.');

  // 5. Detectar componente HOME real y establecer como predeterminado
  emit('set_home', 'running', 'Configurando NEXUS Launcher como aplicación de inicio...');
  const queryHome = await execAdb(
    adbBin,
    ['-s', serial, 'shell', 'cmd', 'package', 'query-activities', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'],
    12000
  ).catch(() => ({ stdout: '' }));
  const nexusComponent = parseHomeActivityForNexus(queryHome.stdout);
  report.nexusComponent = nexusComponent;
  await execAdb(adbBin, ['-s', serial, 'shell', 'cmd', 'package', 'set-home-activity', nexusComponent], 15000);
  emit('set_home', 'done', `Inicio establecido en ${nexusComponent}.`);

  // 6. Desactivar o desinstalar (usuario 0) el launcher anterior solo tras instalar NEXUS y con confirmación
  if (replaceStockMode !== 'keep' && report.previousLauncher && report.previousLauncher !== NEXUS_PACKAGE) {
    const stockArgs = buildStockLauncherActionArgs(report.previousLauncher, replaceStockMode);
    if (stockArgs) {
      const label = replaceStockMode === 'uninstall_user0' ? 'Desinstalando (usuario 0)' : 'Desactivando';
      emit('replace_stock', 'running', `${label} launcher anterior: ${report.previousLauncher}...`);
      try {
        await execAdb(adbBin, ['-s', serial, ...stockArgs], 20000);
      } catch (err) {
        if (!report.rootGranted) throw err;
        const cmdVerb = replaceStockMode === 'uninstall_user0' ? 'pm uninstall --user 0' : 'pm disable-user --user 0';
        await execAdb(adbBin, ['-s', serial, 'shell', 'su', '-c', `${cmdVerb} ${report.previousLauncher}`], 20000);
      }
      report.stockAction = replaceStockMode;
      emit('replace_stock', 'done', `${report.previousLauncher} procesado (${replaceStockMode}).`);
    }
  } else {
    emit('replace_stock', 'done', 'Se conservó el launcher anterior sin cambios.');
  }

  // 7. Iniciar NEXUS Launcher como pantalla principal
  emit('launch_nexus', 'running', 'Iniciando NEXUS Launcher...');
  await execAdb(adbBin, ['-s', serial, 'shell', 'am', 'start', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'], 15000);
  emit('launch_nexus', 'done', 'NEXUS Launcher activo como pantalla de inicio en la VM.');

  return report;
}

async function restoreStockLauncher({
  adbBin,
  serial,
  stockPackage,
  mode = 'disable',
  execAdb = defaultExecAdb
}) {
  if (!adbBin) throw new Error('ADB no está disponible.');
  if (!isValidSerial(serial)) throw new Error('Serial ADB inválido.');
  const actionArgs = buildRestoreStockLauncherArgs(stockPackage, mode);
  await execAdb(adbBin, ['-s', serial, ...actionArgs], 20000);
  return { ok: true, restoredPackage: stockPackage, mode };
}

async function installAnyApk({ adbBin, serial, apkPath, execAdb = defaultExecAdb }) {
  if (!adbBin) throw new Error('ADB no está disponible.');
  if (!isValidSerial(serial)) throw new Error('Serial ADB inválido.');
  if (!apkPath || !fs.existsSync(apkPath) || !String(apkPath).toLowerCase().endsWith('.apk')) {
    throw new Error('Selecciona un archivo APK válido.');
  }
  if (serial.includes(':')) {
    await execAdb(adbBin, ['connect', serial], 15000).catch(() => {});
  }
  const res = await execAdb(adbBin, ['-s', serial, 'install', '-r', '-g', apkPath], 120000);
  return { ok: true, apkName: path.basename(apkPath), output: (res.stdout || '').trim() };
}

const SAFE_ADB_ACTIONS = {
  home: ['shell', 'am', 'start', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'],
  settings: ['shell', 'am', 'start', '-a', 'android.settings.SETTINGS'],
  shell_id: ['shell', 'id'],
  packages_home: ['shell', 'cmd', 'package', 'query-activities', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME'],
  android_version: ['shell', 'getprop', 'ro.build.version.release'],
  reboot: ['reboot']
};

async function runSafeAdbQuickAction({ adbBin, serial, action, execAdb = defaultExecAdb }) {
  if (!adbBin) throw new Error('ADB no está disponible.');
  if (!isValidSerial(serial)) throw new Error('Serial ADB inválido.');
  const args = SAFE_ADB_ACTIONS[action];
  if (!args) throw new Error(`Acción ADB no permitida: "${action}".`);
  if (serial.includes(':')) {
    await execAdb(adbBin, ['connect', serial], 15000).catch(() => {});
  }
  const { stdout, stderr } = await execAdb(adbBin, ['-s', serial, ...args], 20000);
  return { ok: true, action, output: (stdout || stderr || 'Comando ejecutado').trim() };
}

const BOOTANIMATION_VERSIONS = ['9', '10', '11'];
const ASSETS_DIR = path.resolve(__dirname, '..', '..', 'assets');

function resolveBootAnimationZipPath(version) {
  const ver = String(version || '').trim();
  if (!BOOTANIMATION_VERSIONS.includes(ver)) {
    throw new Error(`Versión de bootanimation no soportada: "${ver}". Usa 9, 10 o 11.`);
  }
  const fileName = `bootanimation-android${ver}.zip`;
  const candidateDirs = [ASSETS_DIR];
  if (typeof process.resourcesPath === 'string' && process.resourcesPath) {
    candidateDirs.push(path.resolve(process.resourcesPath, 'assets'));
  }
  for (const dir of candidateDirs) {
    const resolved = path.resolve(dir, fileName);
    if (!resolved.startsWith(dir + path.sep)) {
      throw new Error('Ruta de bootanimation inválida.');
    }
    if (fs.existsSync(resolved)) {
      return resolved;
    }
  }
  throw new Error(`No se encontró ${fileName} en desktop/assets/.`);
}

async function installBootAnimation({
  adbBin,
  serial,
  version = '9',
  confirmed = false,
  execAdb = defaultExecAdb
}) {
  if (!adbBin) throw new Error('ADB no está disponible.');
  if (!isValidSerial(serial)) throw new Error('Dirección/serial ADB no válido.');
  if (!confirmed) {
    throw new Error('Debes confirmar antes de escribir /system/media/bootanimation.zip en la VM.');
  }
  const zipPath = resolveBootAnimationZipPath(version);
  if (serial.includes(':')) {
    await execAdb(adbBin, ['connect', serial], 15000).catch(() => {});
  }
  await execAdb(adbBin, ['-s', serial, 'root'], 15000).catch(() => {});
  await execAdb(
    adbBin,
    ['-s', serial, 'shell', 'mount -o remount,rw /system && if [ -f /system/media/bootanimation.zip ] && [ ! -f /system/media/bootanimation.zip.bak ]; then cp /system/media/bootanimation.zip /system/media/bootanimation.zip.bak; fi && mkdir -p /system/media'],
    20000
  );
  await execAdb(adbBin, ['-s', serial, 'push', zipPath, '/system/media/bootanimation.zip'], 45000);
  await execAdb(adbBin, ['-s', serial, 'shell', 'chmod 644 /system/media/bootanimation.zip && sync'], 15000);
  return {
    ok: true,
    version: String(version).trim(),
    fileName: path.basename(zipPath),
    targetPath: '/system/media/bootanimation.zip'
  };
}

async function restoreStockBootAnimation({
  adbBin,
  serial,
  confirmed = false,
  execAdb = defaultExecAdb
}) {
  if (!adbBin) throw new Error('ADB no está disponible.');
  if (!isValidSerial(serial)) throw new Error('Dirección/serial ADB no válido.');
  if (!confirmed) {
    throw new Error('Debes confirmar antes de restaurar la animación de arranque original.');
  }
  if (serial.includes(':')) {
    await execAdb(adbBin, ['connect', serial], 15000).catch(() => {});
  }
  await execAdb(adbBin, ['-s', serial, 'root'], 15000).catch(() => {});
  const res = await execAdb(
    adbBin,
    ['-s', serial, 'shell', 'mount -o remount,rw /system && if [ -f /system/media/bootanimation.zip.bak ]; then cp /system/media/bootanimation.zip.bak /system/media/bootanimation.zip && chmod 644 /system/media/bootanimation.zip && echo restored_backup; else rm -f /system/media/bootanimation.zip && echo removed_custom; fi && sync'],
    20000
  );
  return { ok: true, output: (res.stdout || '').trim() };
}

module.exports = {
  NEXUS_PACKAGE,
  BOOTANIMATION_VERSIONS,
  SAFE_ADB_ACTIONS,
  isValidPackageName,
  isValidSerial,
  extractSha256FromNotes,
  fetchLatestNexusApkInfo,
  downloadNexusLauncherApk,
  parseDefaultLauncherOutput,
  parseHomeActivityForNexus,
  buildStockLauncherActionArgs,
  buildRestoreStockLauncherArgs,
  resolveBootAnimationZipPath,
  listAdbDevices,
  provisionNexusLauncherInVm,
  restoreStockLauncher,
  installBootAnimation,
  restoreStockBootAnimation,
  installAnyApk,
  runSafeAdbQuickAction
};
