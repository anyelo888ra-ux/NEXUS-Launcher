'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { detectHardware, buildRecommendations } = require('../src/core/hardware');
const { loadImageCatalog, getCompatibleImages, getSupportedMatrix } = require('../src/core/imageCatalog');
const { isTrustedHttpsUrl, verifyChecksum } = require('../src/core/downloader');
const { createVmRecord, buildQemuArgs, buildQemuBinary } = require('../src/core/vmEngine');
const {
  buildVboxCreateCommands,
  buildVboxStartArgs,
  buildVboxStopArgs,
  buildVboxUnregisterArgs,
  getVboxOsType
} = require('../src/core/vboxEngine');
const {
  NEXUS_PACKAGE,
  isValidPackageName,
  isValidSerial,
  parseDefaultLauncherOutput,
  buildStockLauncherActionArgs,
  buildRestoreStockLauncherArgs,
  provisionNexusLauncherInVm,
  restoreStockLauncher
} = require('../src/core/launcherProvisioner');
const { DesktopStore } = require('../src/core/store');
const { selectReleaseForChannel, compareSemver } = require('../src/core/updater');

test('detectHardware returns real host specs and recommendations', () => {
  const hw = detectHardware();
  assert.ok(hw.cpuCores >= 1);
  assert.ok(hw.totalRamMb > 0);
  assert.ok(hw.recommendations.recommendedRamMb >= 2048);

  const modest = buildRecommendations({
    totalRamMb: 3500, cpuCores: 2, freeDiskGb: 15, arch: 'x86', virtualization: { supported: false }
  });
  assert.equal(modest.recommendedProfile, 'low_power');
  assert.equal(modest.recommendedAndroidVersion, '9');
  assert.ok(modest.notes.length >= 2);
  assert.equal(typeof hw.virtualboxInstalled, 'boolean');
  assert.equal(typeof hw.adbInstalled, 'boolean');
  assert.ok(Array.isArray(hw.availableHypervisors));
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

test('downloader allows only trusted HTTPS hosts and verifies SHA-1/SHA-256', async () => {
  assert.equal(isTrustedHttpsUrl('https://sourceforge.net/projects/android-x86/files/'), true);
  assert.equal(isTrustedHttpsUrl('http://sourceforge.net/projects/android-x86/files/'), false);
  assert.equal(isTrustedHttpsUrl('https://untrusted.example.org/app.iso'), false);

  const tmp = path.join(os.tmpdir(), `nexus_iso_test_${Date.now()}.bin`);
  fs.writeFileSync(tmp, 'hello');
  try {
    const ok = await verifyChecksum(tmp, '2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824', 'sha256');
    assert.equal(ok.verified, true);
    const bad = await verifyChecksum(tmp, '0000', 'sha256');
    assert.equal(bad.verified, false);
    const none = await verifyChecksum(tmp, null, 'sha1');
    assert.equal(none.verified, false);
  } finally {
    fs.rmSync(tmp, { force: true });
  }
});

test('VM engine builds valid QEMU args and store requires confirmation before deleting', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-desktop-'));
  try {
    const store = new DesktopStore(tmpDir);
    const vm = createVmRecord({
      name: 'Android 9 Lab', androidVersion: '9', architecture: 'x86_64', profile: 'balanced', ramMb: 3072, cpuCores: 2, diskGb: 16
    }, tmpDir);
    const args = buildQemuArgs(vm, { accelerator: 'whpx', bootFromIso: false });
    assert.ok(args.includes('q35,accel=whpx'));
    assert.ok(buildQemuBinary(vm, 'win32').endsWith('qemu-system-x86_64.exe'));

    store.state.vms.push(vm);
    store.save();
    assert.throws(() => store.deleteVm(vm.id, { confirmed: false }), /confirmación/);
    assert.equal(store.deleteVm(vm.id, { confirmed: true, removeFiles: true }), true);
    assert.equal(store.state.vms.length, 0);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('updater selects release by channel (stable, beta, development)', () => {
  const releases = [
    { tag_name: 'v2.0.0-alpha.1', prerelease: true, draft: false },
    { tag_name: 'v1.5.0-beta.2', prerelease: true, draft: false },
    { tag_name: 'v1.4.0', prerelease: false, draft: false }
  ];
  assert.equal(selectReleaseForChannel(releases, 'stable').tag_name, 'v1.4.0');
  assert.equal(selectReleaseForChannel(releases, 'beta').tag_name, 'v1.5.0-beta.2');
  assert.equal(selectReleaseForChannel(releases, 'development').tag_name, 'v2.0.0-alpha.1');
  assert.ok(compareSemver('1.2.0', '1.10.0') > 0);
});

test('QEMU args include NAT ADB port forwarding and VirtualBox builds valid VBoxManage commands', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nexus-vbox-'));
  try {
    const qemuVm = createVmRecord({
      name: 'QEMU ADB', androidVersion: '9', architecture: 'x86_64', hypervisor: 'qemu', adbPort: 5565
    }, tmpDir);
    const qemuArgs = buildQemuArgs(qemuVm, { accelerator: 'tcg' });
    assert.ok(qemuArgs.includes('user,id=net0,hostfwd=tcp:127.0.0.1:5565-:5555'));

    const vboxVm = createVmRecord({
      name: 'VBox Android 11', androidVersion: '11', architecture: 'x86_64', hypervisor: 'virtualbox', adbPort: 5575, isoPath: '/tmp/android.iso'
    }, tmpDir);
    assert.equal(vboxVm.hypervisor, 'virtualbox');
    assert.ok(vboxVm.diskPath.endsWith('disk.vdi'));
    assert.equal(getVboxOsType(vboxVm), 'Linux_64');

    const createCmds = buildVboxCreateCommands(vboxVm);
    assert.ok(createCmds.some((c) => c.includes('createmedium') && c.includes('VDI')));
    assert.ok(createCmds.some((c) => c.includes('--natpf1') && c.some((a) => a.includes('127.0.0.1,5575,,5555'))));
    assert.ok(createCmds.some((c) => c.includes('dvddrive')));

    const startPlan = buildVboxStartArgs(vboxVm, { bootFromIso: true });
    assert.equal(startPlan.start[0], 'startvm');
    assert.deepEqual(buildVboxStopArgs(vboxVm, { force: true }).slice(0, 1), ['controlvm']);
    assert.ok(buildVboxUnregisterArgs(vboxVm, { deleteFiles: true }).includes('--delete'));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('launcher provisioner validates names, enforces confirmation, swaps launcher with root, and restores stock', async () => {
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
    assert.ok(executed.some((c) => c.includes('install -r -g')));
    assert.ok(executed.some((c) => c.includes('set-home-activity ai.nexus.launcher/com.example.MainActivity')));
    assert.ok(executed.some((c) => c.includes('pm uninstall --user 0 com.android.launcher3')));
    assert.ok(executed.some((c) => c.includes('am start -a android.intent.action.MAIN -c android.intent.category.HOME')));

    const restored = await restoreStockLauncher({
      adbBin: '/usr/bin/adb',
      serial: '127.0.0.1:5555',
      stockPackage: 'com.android.launcher3',
      mode: 'uninstall_user0',
      execAdb: mockExecAdb
    });
    assert.equal(restored.ok, true);
    assert.ok(executed.some((c) => c.includes('cmd package install-existing com.android.launcher3')));
  } finally {
    fs.rmSync(tmpApk, { force: true });
  }
});
