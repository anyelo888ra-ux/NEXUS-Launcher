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
  isValidSnapshotName: isValidVmwareSnapshotName,
  generateVmxConfig,
  updateVmxBootOrder,
  parseVmrunList,
  parseVmrunSnapshots,
  buildVmrunHostFlag,
  buildVdiskCreateArgs,
  buildVmrunStartArgs,
  buildVmrunStopArgs
} = require('../src/core/vmwareEngine');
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
  BOOTANIMATION_VERSIONS,
  resolveBootAnimationZipPath,
  provisionNexusLauncherInVm,
  restoreStockLauncher,
  installBootAnimation,
  restoreStockBootAnimation,
  runSafeAdbQuickAction
} = require('../src/core/launcherProvisioner');
const { DesktopStore } = require('../src/core/store');
const { LATEST_RELEASE_TAG, LATEST_RELEASE_URL, selectReleaseForChannel, compareSemver } = require('../src/core/updater');

test('detectHardware returns real host specs and VMware/VirtualBox hypervisor metadata', () => {
  const hw = detectHardware();
  assert.ok(hw.cpuCores >= 1);
  assert.ok(hw.totalRamMb > 0);
  assert.ok(hw.recommendations.recommendedRamMb >= 2048);
  assert.equal(typeof hw.vmwareInstalled, 'boolean');
  assert.equal(typeof hw.virtualboxInstalled, 'boolean');
  assert.equal(typeof hw.adbInstalled, 'boolean');
  assert.ok(hw.availableHypervisors.every((h) => h === 'vmware' || h === 'virtualbox'));

  const vmwareOnly = buildRecommendations({
    totalRamMb: 8192,
    cpuCores: 8,
    freeDiskGb: 80,
    arch: 'x64',
    virtualization: { supported: true },
    vmwareInstalled: true,
    virtualboxInstalled: false
  });
  assert.equal(vmwareOnly.recommendedHypervisor, 'vmware');
  assert.ok(vmwareOnly.notes.some((n) => n.includes('VMware detectado') && n.includes('no necesitas instalar VirtualBox')));
  assert.ok(!vmwareOnly.notes.some((n) => n.includes('Instala Oracle VirtualBox')));

  const modest = buildRecommendations({
    totalRamMb: 3500,
    cpuCores: 2,
    freeDiskGb: 15,
    arch: 'x86',
    virtualization: { supported: false },
    vmwareInstalled: false,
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

test('Dual VM engine builds VMware and VirtualBox records, migrates legacy QEMU settings, and parses snapshots', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-dual-vm-'));
  try {
    const stateFile = path.join(tmpDir, 'nexus-desktop-state.json');
    fs.writeFileSync(stateFile, JSON.stringify({
      settings: { defaultHypervisor: 'qemu' },
      vms: [
        { id: 'old1', name: 'Old VM', hypervisor: 'qemu' },
        { id: 'vmw1', name: 'VMware VM', hypervisor: 'vmware' }
      ]
    }));
    const store = new DesktopStore(tmpDir);
    assert.equal(store.state.settings.defaultHypervisor, 'auto');
    assert.equal(store.state.vms[0].hypervisor, 'virtualbox');
    assert.equal(store.state.vms[1].hypervisor, 'vmware');

    const vboxVm = createVmRecord({
      name: 'VBox Android 11',
      androidVersion: '11',
      architecture: 'x86_64',
      hypervisor: 'qemu', // debe normalizarse a virtualbox
      adbPort: 5575,
      resolution: '1280x720',
      isoPath: '/tmp/android.iso'
    }, tmpDir);
    assert.equal(vboxVm.hypervisor, 'virtualbox');
    assert.ok(vboxVm.diskPath.endsWith('disk.vdi'));
    assert.equal(vboxVm.vmxPath, null);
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

    // VMware record
    const vmwVm = createVmRecord({
      name: 'VMware Android 11',
      androidVersion: '11',
      architecture: 'x86_64',
      hypervisor: 'vmware',
      vmwareProduct: 'ws',
      ramMb: 4096,
      cpuCores: 4,
      diskGb: 20,
      isoPath: '/tmp/android-x86.iso'
    }, tmpDir);
    assert.equal(vmwVm.hypervisor, 'vmware');
    assert.ok(vmwVm.diskPath.endsWith('disk.vmdk'));
    assert.ok(vmwVm.vmxPath.endsWith('.vmx'));
    assert.equal(vmwVm.runInBackground, true);

    store.state.vms.push(vboxVm);
    assert.throws(() => store.deleteVm(vboxVm.id, { confirmed: false }), /confirmación/);
    assert.equal(store.deleteVm(vboxVm.id, { confirmed: true, removeFiles: true }), true);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('VMware engine generates valid VMX, updates boot order, builds nogui vmrun args, and parses outputs', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-vmware-engine-'));
  try {
    const vm = createVmRecord({
      name: 'Android "Test" VM',
      androidVersion: '10',
      architecture: 'x86_64',
      hypervisor: 'vmware',
      vmwareProduct: 'player',
      ramMb: 3072,
      cpuCores: 2,
      diskGb: 16,
      isoPath: 'C:\\ISOs\\android10.iso'
    }, tmpDir);
    fs.mkdirSync(vm.vmDir, { recursive: true });

    const vmx = generateVmxConfig(vm, { vmdkPath: vm.diskPath, isoPath: vm.isoPath, bootFromIso: true });
    assert.ok(vmx.includes('guestOS = "otherlinux-64"'));
    assert.ok(vmx.includes('bios.bootOrder = "cdrom,hdd"'));
    assert.ok(vmx.includes('sata0:0.fileName = "disk.vmdk"'));
    assert.ok(vmx.includes('sata0:1.startConnected = "TRUE"'));
    assert.ok(vmx.includes('ethernet0.connectionType = "nat"'));
    assert.ok(!vmx.includes('displayName = "Android "Test"'));

    fs.writeFileSync(vm.vmxPath, vmx, 'utf8');
    updateVmxBootOrder(vm.vmxPath, { bootFromIso: false, isoPath: vm.isoPath });
    const updated = fs.readFileSync(vm.vmxPath, 'utf8');
    assert.ok(updated.includes('bios.bootOrder = "hdd,cdrom"'));
    assert.ok(updated.includes('sata0:1.startConnected = "FALSE"'));

    assert.equal(buildVmrunHostFlag(vm), 'player');
    assert.deepEqual(buildVdiskCreateArgs('disk.vmdk', 20), ['-c', '-s', '20GB', '-a', 'lsilogic', '-t', '0', 'disk.vmdk']);
    assert.deepEqual(buildVmrunStartArgs(vm.vmxPath, { hostType: 'ws', headless: true }), ['-T', 'ws', 'start', vm.vmxPath, 'nogui']);
    assert.deepEqual(buildVmrunStartArgs(vm.vmxPath, { hostType: 'ws', headless: false }), ['-T', 'ws', 'start', vm.vmxPath, 'gui']);
    assert.deepEqual(buildVmrunStopArgs(vm.vmxPath, { hostType: 'ws', force: false }), ['-T', 'ws', 'stop', vm.vmxPath, 'soft']);
    assert.deepEqual(buildVmrunStopArgs(vm.vmxPath, { hostType: 'ws', force: true }), ['-T', 'ws', 'stop', vm.vmxPath, 'hard']);

    const running = parseVmrunList('Total running VMs: 1\r\nC:\\VMs\\nexus.vmx\r\n');
    assert.deepEqual(running, ['C:\\VMs\\nexus.vmx']);

    const snaps = parseVmrunSnapshots('Total snapshots: 2\nBase Limpia\nPost NEXUS\n');
    assert.equal(snaps.length, 2);
    assert.equal(snaps[0].name, 'Base Limpia');
    assert.equal(snaps[1].name, 'Post NEXUS');

    assert.equal(isValidVmwareSnapshotName('base-clean_1.0'), true);
    assert.equal(isValidVmwareSnapshotName('bad;whoami'), false);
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

test('bootanimation zips for Android 9, 10, and 11 are uncompressed ZIP_STORED and installer validates input', async () => {
  assert.deepEqual(BOOTANIMATION_VERSIONS, ['9', '10', '11']);
  assert.throws(() => resolveBootAnimationZipPath('12'), /no soportada/);
  assert.throws(() => resolveBootAnimationZipPath('../etc'), /no soportada/);

  for (const ver of BOOTANIMATION_VERSIONS) {
    const zipPath = resolveBootAnimationZipPath(ver);
    const buf = fs.readFileSync(zipPath);
    assert.ok(buf.length > 500_000, `bootanimation-android${ver}.zip unexpectedly small`);
    // Verify all local file headers use compression method 0 (ZIP_STORED) and desc.txt uses Unix LF
    let offset = 0;
    let entryCount = 0;
    let foundDesc = false;
    while (offset + 30 <= buf.length && buf.readUInt32LE(offset) === 0x04034b50) {
      const method = buf.readUInt16LE(offset + 8);
      const compSize = buf.readUInt32LE(offset + 18);
      const uncompSize = buf.readUInt32LE(offset + 22);
      const nameLen = buf.readUInt16LE(offset + 26);
      const extraLen = buf.readUInt16LE(offset + 28);
      const name = buf.subarray(offset + 30, offset + 30 + nameLen).toString('utf8');
      const dataStart = offset + 30 + nameLen + extraLen;
      assert.equal(method, 0, `Entry ${name} in Android ${ver} zip must be uncompressed (method 0)`);
      assert.equal(compSize, uncompSize, `Size mismatch for ${name} in Android ${ver} zip`);
      if (name === 'desc.txt') {
        foundDesc = true;
        const desc = buf.subarray(dataStart, dataStart + uncompSize).toString('utf8');
        assert.ok(!desc.includes('\r'), `desc.txt in Android ${ver} zip must use Unix LF only`);
        assert.ok(desc.startsWith('1280 720 24\n'), `desc.txt header mismatch for Android ${ver}`);
      }
      offset = dataStart + compSize;
      entryCount += 1;
    }
    assert.ok(entryCount >= 10, `Android ${ver} zip should contain frames`);
    assert.equal(foundDesc, true, `Android ${ver} zip must include desc.txt`);
  }

  await assert.rejects(
    () => installBootAnimation({ adbBin: '/usr/bin/adb', serial: '127.0.0.1:5555', version: '10', confirmed: false }),
    /confirmar/
  );
  const calls = [];
  const mockExecAdb = async (_bin, args) => {
    calls.push(args.join(' '));
    return { stdout: 'restored_backup' };
  };
  const installed = await installBootAnimation({
    adbBin: '/usr/bin/adb',
    serial: '192.168.42.135:5555',
    version: '11',
    confirmed: true,
    execAdb: mockExecAdb
  });
  assert.equal(installed.ok, true);
  assert.equal(installed.version, '11');
  assert.ok(calls.some((c) => c.includes('push ') && c.endsWith('/system/media/bootanimation.zip')));
  assert.ok(calls.some((c) => c.includes('chmod 644 /system/media/bootanimation.zip')));

  const restored = await restoreStockBootAnimation({
    adbBin: '/usr/bin/adb',
    serial: '192.168.42.135:5555',
    confirmed: true,
    execAdb: mockExecAdb
  });
  assert.equal(restored.ok, true);
});

