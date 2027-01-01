'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { detectHardware, buildRecommendations, parseExtPacks } = require('../src/core/hardware');
const { loadImageCatalog, getCompatibleImages, getSupportedMatrix } = require('../src/core/imageCatalog');
const { isTrustedHttpsUrl, verifyChecksum } = require('../src/core/downloader');
const { createVmRecord } = require('../src/core/vmEngine');
const {
  isValidSnapshotName,
  buildVboxCreateCommands,
  buildVboxStartArgs,
  buildVboxStopArgs,
  buildVboxUnregisterArgs,
  parseSnapshotsOutput,
  getVboxOsType
} = require('../src/core/vboxEngine');
const {
  VBOX_DOWNLOADS_PAGE,
  isValidVboxVersion,
  parseSha256Sums,
  fetchLatestVirtualBoxRelease,
  installVirtualBoxExtPack
} = require('../src/core/virtualboxInstaller');
const {
  NEXUS_PACKAGE,
  isValidPackageName,
  isValidSerial,
  parseDefaultLauncherOutput,
  buildStockLauncherActionArgs,
  buildRestoreStockLauncherArgs,
  provisionNexusLauncherInVm,
  restoreStockLauncher,
  runSafeAdbQuickAction
} = require('../src/core/launcherProvisioner');
const { DesktopStore } = require('../src/core/store');
const { LATEST_RELEASE_TAG, LATEST_RELEASE_URL, selectReleaseForChannel, compareSemver } = require('../src/core/updater');

test('detectHardware returns real host specs and VirtualBox-only hypervisor metadata', () => {
  const hw = detectHardware();
  assert.ok(hw.cpuCores >= 1);
  assert.ok(hw.totalRamMb > 0);
  assert.ok(hw.recommendations.recommendedRamMb >= 2048);
  assert.equal(typeof hw.virtualboxInstalled, 'boolean');
  assert.equal(typeof hw.adbInstalled, 'boolean');
  assert.ok(hw.availableHypervisors.every((h) => h === 'virtualbox'));

  const modest = buildRecommendations({
    totalRamMb: 3500,
    cpuCores: 2,
    freeDiskGb: 15,
    arch: 'x86',
    virtualization: { supported: false },
    virtualboxInstalled: false
  });
  assert.equal(modest.recommendedProfile, 'low_power');
  assert.equal(modest.recommendedAndroidVersion, '9');
  assert.ok(modest.notes.some((n) => n.includes('virtualbox.org')));

  const packs = parseExtPacks(
    'Extension Packs: 1\nPack no. 0:   Oracle VirtualBox Extension Pack\nVersion:      7.2.24\nUsable:       true\n'
  );
  assert.equal(packs.length, 1);
  assert.equal(packs[0].version, '7.2.24');
  assert.equal(packs[0].usable, true);
});

test('image catalog lists only verified combinations and filters by host arch', () => {
  const catalog = loadImageCatalog();
  const matrix = getSupportedMatrix(catalog);
  assert.deepEqual(matrix['9'].sort(), ['x86', 'x86_64']);
  assert.deepEqual(matrix['10'], ['x86_64']);
  assert.deepEqual(matrix['11'], ['x86_64']);

  const imgs32 = getCompatibleImages(catalog, { is64Bit: false, totalRamMb: 4096, freeDiskGb: 30 });
  assert.ok(imgs32.every((i) => i.architecture === 'x86'));
});

test('downloader allows official Oracle VirtualBox & GitHub HTTPS hosts and verifies SHA-256', async () => {
  assert.equal(isTrustedHttpsUrl('https://download.virtualbox.org/virtualbox/7.2.24/VirtualBox-7.2.24-175303-Win.exe'), true);
  assert.equal(isTrustedHttpsUrl('https://www.virtualbox.org/wiki/Downloads'), true);
  assert.equal(isTrustedHttpsUrl('https://sourceforge.net/projects/android-x86/files/'), true);
  assert.equal(isTrustedHttpsUrl('http://download.virtualbox.org/virtualbox/7.2.24/VirtualBox-7.2.24-175303-Win.exe'), false);
  assert.equal(isTrustedHttpsUrl('https://untrusted.example.org/app.iso'), false);

  const tmp = path.join(os.tmpdir(), `nexus_iso_test_${Date.now()}.bin`);
  fs.writeFileSync(tmp, 'hello');
  try {
    const ok = await verifyChecksum(tmp, '2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824', 'sha256');
    assert.equal(ok.verified, true);
    const bad = await verifyChecksum(tmp, '0000', 'sha256');
    assert.equal(bad.verified, false);
  } finally {
    fs.rmSync(tmp, { force: true });
  }
});

test('VirtualBox installer resolver parses live SHA256SUMS and enforces PUEL confirmation', async () => {
  assert.equal(VBOX_DOWNLOADS_PAGE, 'https://www.virtualbox.org/wiki/Downloads');
  assert.equal(isValidVboxVersion('7.2.24'), true);
  assert.equal(isValidVboxVersion('7.2.24;rm -rf /'), false);

  const exeHash = 'a'.repeat(64);
  const extHash = 'b'.repeat(64);
  const parsed = parseSha256Sums([
    `${exeHash} *VirtualBox-7.2.24-175303-Win.exe`,
    `${extHash}  Oracle_VirtualBox_Extension_Pack-7.2.24.vbox-extpack`
  ].join('\n'));
  assert.equal(parsed.windowsExe.fileName, 'VirtualBox-7.2.24-175303-Win.exe');
  assert.equal(parsed.windowsExe.sha256, exeHash);
  assert.equal(parsed.extPack.fileName, 'Oracle_VirtualBox_Extension_Pack-7.2.24.vbox-extpack');
  assert.equal(parsed.extPack.sha256, extHash);

  const mockRel = await fetchLatestVirtualBoxRelease({
    fetcher: async (url) => {
      if (url.endsWith('LATEST-STABLE.TXT')) return '7.2.24\n';
      return `${exeHash} *VirtualBox-7.2.24-175303-Win.exe\n${extHash} *Oracle_VirtualBox_Extension_Pack-7.2.24.vbox-extpack\n`;
    }
  });
  assert.equal(mockRel.live, true);
  assert.equal(mockRel.version, '7.2.24');
  assert.equal(mockRel.windowsExe.sha256, exeHash);

  await assert.rejects(
    () => installVirtualBoxExtPack('VBoxManage', '/tmp/fake.vbox-extpack', { confirmed: false }),
    /PUEL/
  );
});

test('VirtualBox-only VM engine builds VBoxManage commands, migrates old QEMU settings, and parses snapshots', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-vbox-only-'));
  try {
    const stateFile = path.join(tmpDir, 'nexus-desktop-state.json');
    fs.writeFileSync(stateFile, JSON.stringify({
      settings: { defaultHypervisor: 'qemu' },
      vms: [{ id: 'old1', name: 'Old VM', hypervisor: 'qemu' }]
    }));
    const store = new DesktopStore(tmpDir);
    assert.equal(store.state.settings.defaultHypervisor, 'virtualbox');
    assert.equal(store.state.vms[0].hypervisor, 'virtualbox');

    const vboxVm = createVmRecord({
      name: 'VBox Android 11',
      androidVersion: '11',
      architecture: 'x86_64',
      hypervisor: 'qemu', // debe forzarse a virtualbox
      adbPort: 5575,
      resolution: '1280x720',
      isoPath: '/tmp/android.iso'
    }, tmpDir);
    assert.equal(vboxVm.hypervisor, 'virtualbox');
    assert.ok(vboxVm.diskPath.endsWith('disk.vdi'));
    assert.equal(getVboxOsType(vboxVm), 'Linux_64');

    const createCmds = buildVboxCreateCommands(vboxVm);
    assert.ok(createCmds.some((c) => c.includes('createmedium') && c.includes('VDI')));
    assert.ok(createCmds.some((c) => c.includes('--clipboard-mode') && c.includes('bidirectional')));
    assert.ok(createCmds.some((c) => c.includes('--natpf1') && c.some((a) => a.includes('127.0.0.1,5575,,5555'))));
    assert.ok(createCmds.some((c) => c.includes('CustomVideoMode1')));

    const startPlan = buildVboxStartArgs(vboxVm, { bootFromIso: true });
    assert.equal(startPlan.start[0], 'startvm');
    assert.deepEqual(buildVboxStopArgs(vboxVm, { force: true }).slice(0, 1), ['controlvm']);
    assert.ok(buildVboxUnregisterArgs(vboxVm, { deleteFiles: true }).includes('--delete'));

    assert.equal(isValidSnapshotName('antes-de-nexus 1.0'), true);
    assert.equal(isValidSnapshotName('bad;rm -rf /'), false);
    const snaps = parseSnapshotsOutput('SnapshotName="Base"\nSnapshotUUID="1234"\nSnapshotDescription="Limpia"\n');
    assert.equal(snaps.length, 1);
    assert.equal(snaps[0].name, 'Base');
    assert.equal(snaps[0].description, 'Limpia');

    store.state.vms.push(vboxVm);
    assert.throws(() => store.deleteVm(vboxVm.id, { confirmed: false }), /confirmación/);
    assert.equal(store.deleteVm(vboxVm.id, { confirmed: true, removeFiles: true }), true);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('updater tracks v2.0.0-dev.2 and selects releases by channel', () => {
  assert.equal(LATEST_RELEASE_TAG, 'v2.0.0-dev.2');
  assert.ok(LATEST_RELEASE_URL.includes('/releases/tag/v2.0.0-dev.2'));

  const releases = [
    { tag_name: 'v2.0.0-dev.2', prerelease: true, draft: false },
    { tag_name: 'v1.5.0-beta.2', prerelease: true, draft: false },
    { tag_name: 'v1.4.0', prerelease: false, draft: false }
  ];
  assert.equal(selectReleaseForChannel(releases, 'stable').tag_name, 'v1.4.0');
  assert.equal(selectReleaseForChannel(releases, 'beta').tag_name, 'v1.5.0-beta.2');
  assert.equal(selectReleaseForChannel(releases, 'development').tag_name, 'v2.0.0-dev.2');
  assert.ok(compareSemver('1.2.0', '1.10.0') > 0);
});

test('launcher provisioner validates names, enforces confirmation, swaps launcher with root, restores stock, and whitelists ADB actions', async () => {
  assert.equal(isValidPackageName('com.android.launcher3'), true);
  assert.equal(isValidPackageName('com.bad;rm -rf /'), false);
  assert.equal(isValidSerial('127.0.0.1:5555'), true);
  assert.equal(isValidSerial('127.0.0.1:5555;id'), false);
  assert.equal(
    parseDefaultLauncherOutput('priority=0 preferredOrder=0\ncom.android.launcher3/.Launcher\n').packageName,
    'com.android.launcher3'
  );
  assert.throws(() => buildStockLauncherActionArgs(NEXUS_PACKAGE, 'uninstall_user0'), /Protección activa/);
  assert.deepEqual(
    buildRestoreStockLauncherArgs('com.android.launcher3', 'uninstall_user0'),
    ['shell', 'cmd', 'package', 'install-existing', 'com.android.launcher3']
  );

  const tmpApk = path.join(os.tmpdir(), `nexus_test_${Date.now()}.apk`);
  fs.writeFileSync(tmpApk, 'fake-apk-for-mock-adb-test');
  try {
    await assert.rejects(
      () => provisionNexusLauncherInVm({
        adbBin: '/usr/bin/adb',
        serial: '127.0.0.1:5555',
        apkPath: tmpApk,
        replaceStockMode: 'uninstall_user0',
        confirmed: false
      }),
      /confirmar explícitamente/
    );

    const executed = [];
    const mockExecAdb = async (_bin, args) => {
      executed.push(args.join(' '));
      const cmd = args.join(' ');
      if (cmd.includes('shell id')) return { stdout: 'uid=0(root) gid=0(root)' };
      if (cmd.includes('resolve-activity')) return { stdout: 'com.android.launcher3/.Launcher\n' };
      if (cmd.includes('query-activities')) return { stdout: `${NEXUS_PACKAGE}/com.example.MainActivity\n` };
      return { stdout: 'Success' };
    };

    const report = await provisionNexusLauncherInVm({
      adbBin: '/usr/bin/adb',
      serial: '127.0.0.1:5555',
      apkPath: tmpApk,
      useRoot: true,
      replaceStockMode: 'uninstall_user0',
      confirmed: true,
      execAdb: mockExecAdb
    });

    assert.equal(report.rootGranted, true);
    assert.equal(report.previousLauncher, 'com.android.launcher3');
    assert.equal(report.stockAction, 'uninstall_user0');
    assert.ok(executed.some((c) => c.includes('pm uninstall --user 0 com.android.launcher3')));

    const restored = await restoreStockLauncher({
      adbBin: '/usr/bin/adb',
      serial: '127.0.0.1:5555',
      stockPackage: 'com.android.launcher3',
      mode: 'uninstall_user0',
      execAdb: mockExecAdb
    });
    assert.equal(restored.ok, true);

    await assert.rejects(
      () => runSafeAdbQuickAction({ adbBin: '/usr/bin/adb', serial: '127.0.0.1:5555', action: 'evil_shell', execAdb: mockExecAdb }),
      /no permitida/
    );
    const ver = await runSafeAdbQuickAction({ adbBin: '/usr/bin/adb', serial: '127.0.0.1:5555', action: 'android_version', execAdb: mockExecAdb });
    assert.equal(ver.ok, true);
  } finally {
    fs.rmSync(tmpApk, { force: true });
  }
});

test('custom branded NSIS installer assets and config exist', () => {
  const { ensureAssets, OUT_DIR } = require('../scripts/generate-installer-assets');
  ensureAssets();
  const pkg = JSON.parse(fs.readFileSync(path.resolve(__dirname, '../package.json'), 'utf8'));
  assert.equal(pkg.version, '2.0.0-dev.2');
  assert.equal(pkg.build.directories.buildResources, 'installer');
  assert.equal(pkg.build.nsis.language, '1034');
  for (const rel of ['icon.ico', 'icon.png', 'installerSidebar.bmp', 'installerHeader.bmp', 'installer.nsh', 'license-credits.txt']) {
    const full = path.join(OUT_DIR, rel);
    assert.ok(fs.existsSync(full), `Missing installer asset: ${rel}`);
    assert.ok(fs.statSync(full).size > 0, `Empty installer asset: ${rel}`);
  }
  const pngHdr = fs.readFileSync(path.join(OUT_DIR, 'icon.png')).subarray(0, 8);
  assert.deepEqual([...pngHdr], [137, 80, 78, 71, 13, 10, 26, 10]);
  const icoHdr = fs.readFileSync(path.join(OUT_DIR, 'icon.ico')).subarray(0, 4);
  assert.deepEqual([...icoHdr], [0, 0, 1, 0]);
  const sideHdr = fs.readFileSync(path.join(OUT_DIR, 'installerSidebar.bmp')).subarray(0, 2).toString('ascii');
  assert.equal(sideHdr, 'BM');
  const headHdr = fs.readFileSync(path.join(OUT_DIR, 'installerHeader.bmp')).subarray(0, 2).toString('ascii');
  assert.equal(headHdr, 'BM');
});
