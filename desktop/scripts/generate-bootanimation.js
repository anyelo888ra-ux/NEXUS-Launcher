#!/usr/bin/env node
/**
 * Generates Android-ready uncompressed bootanimation.zip files (ZIP_STORED / method 0)
 * for Android 9, Android 10, and Android 11 featuring the official NEXUS emblem,
 * "NEXUS LAUNCHER", glowing sweep bar, and version-specific accent & footer badge.
 *
 * Outputs (1280x720 @ 24 fps):
 *   - desktop/assets/bootanimation-android9.zip  (Cyan/Indigo  · POWERED BY ANDROID 9)
 *   - desktop/assets/bootanimation-android10.zip (Emerald/Cyan · POWERED BY ANDROID 10)
 *   - desktop/assets/bootanimation-android11.zip (Violet/Cyan  · POWERED BY ANDROID 11)
 *   - desktop/assets/bootanimation.zip           (copy of Android 9 default)
 */
'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const ICON_PATH = path.join(ROOT, 'installer', 'icon.png');
const OUT_DIR = path.join(ROOT, 'assets');

const WIDTH = 1280;
const HEIGHT = 720;
const FPS = 24;
const PART0_FRAMES = 16; // intro fade-in (plays once)
const PART1_FRAMES = 24; // looping shimmer/progress (plays while booting)

const VERSION_THEMES = {
  '9': {
    version: '9',
    label: 'POWERED BY ANDROID 9',
    subtitle: 'ECOSYSTEM  ·  PIE EDITION',
    glowRgb: '56,189,248',       // Cyan NEXUS
    ringSecondaryRgb: '99,102,241', // Indigo
    barRgb: '56,189,248',
    barCoreRgb: '224,242,254',
    dotRgb: '61,220,132',
    pillWidth: 348
  },
  '10': {
    version: '10',
    label: 'POWERED BY ANDROID 10',
    subtitle: 'ECOSYSTEM  ·  Q EDITION',
    glowRgb: '52,211,153',       // Emerald
    ringSecondaryRgb: '56,189,248', // Cyan
    barRgb: '45,212,191',        // Teal/Mint
    barCoreRgb: '204,251,241',
    dotRgb: '52,211,153',
    pillWidth: 364
  },
  '11': {
    version: '11',
    label: 'POWERED BY ANDROID 11',
    subtitle: 'ECOSYSTEM  ·  R EDITION',
    glowRgb: '167,139,250',      // Violet
    ringSecondaryRgb: '56,189,248', // Cyan
    barRgb: '129,140,248',       // Indigo/Violet
    barCoreRgb: '237,233,254',
    dotRgb: '56,189,248',
    pillWidth: 364
  }
};

// Standard CRC-32 table for ZIP_STORED headers
const CRC_TABLE = new Uint32Array(256);
for (let i = 0; i < 256; i++) {
  let c = i;
  for (let j = 0; j < 8; j++) {
    c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
  }
  CRC_TABLE[i] = c >>> 0;
}

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

/**
 * Minimal pure-Node ZIP_STORED writer (compression method 0 — required by Android BootAnimation).
 */
function buildStoredZip(entries) {
  const localParts = [];
  const centralParts = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBuf = Buffer.from(entry.name.replace(/\\/g, '/'), 'utf8');
    const data = entry.data;
    const crc = crc32(data);
    const size = data.length;

    const lfh = Buffer.alloc(30);
    lfh.writeUInt32LE(0x04034b50, 0);
    lfh.writeUInt16LE(20, 4);
    lfh.writeUInt16LE(0, 6);
    lfh.writeUInt16LE(0, 8);          // method: 0 = STORE (uncompressed!)
    lfh.writeUInt16LE(0, 10);
    lfh.writeUInt16LE(0x5421, 12);
    lfh.writeUInt32LE(crc, 14);
    lfh.writeUInt32LE(size, 18);
    lfh.writeUInt32LE(size, 22);
    lfh.writeUInt16LE(nameBuf.length, 26);
    lfh.writeUInt16LE(0, 28);

    localParts.push(lfh, nameBuf, data);

    const cdh = Buffer.alloc(46);
    cdh.writeUInt32LE(0x02014b50, 0);
    cdh.writeUInt16LE(20, 4);
    cdh.writeUInt16LE(20, 6);
    cdh.writeUInt16LE(0, 8);
    cdh.writeUInt16LE(0, 10);         // method: 0 = STORE
    cdh.writeUInt16LE(0, 12);
    cdh.writeUInt16LE(0x5421, 14);
    cdh.writeUInt32LE(crc, 16);
    cdh.writeUInt32LE(size, 20);
    cdh.writeUInt32LE(size, 24);
    cdh.writeUInt16LE(nameBuf.length, 28);
    cdh.writeUInt16LE(0, 30);
    cdh.writeUInt16LE(0, 32);
    cdh.writeUInt16LE(0, 34);
    cdh.writeUInt16LE(0, 36);
    cdh.writeUInt32LE(0, 38);
    cdh.writeUInt32LE(offset, 42);

    centralParts.push(cdh, nameBuf);
    offset += lfh.length + nameBuf.length + data.length;
  }

  const centralDirSize = centralParts.reduce((s, b) => s + b.length, 0);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralDirSize, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);

  return Buffer.concat([...localParts, ...centralParts, eocd]);
}

function easeOutCubic(t) {
  return 1 - Math.pow(1 - Math.max(0, Math.min(1, t)), 3);
}

function renderBaseFrame(outPath, theme, { iconScaledPath, glowOpacity = 0.28, barCenterX = null, textAlpha = 1, iconOffsetY = 0, barTrackAlpha = 1 }) {
  const args = [
    '-size', `${WIDTH}x${HEIGHT}`,
    'xc:#050811'
  ];

  // Seamless oversized radial ambient glow fading cleanly beyond frame borders
  const glowA = Math.max(0, Math.min(1, glowOpacity)).toFixed(3);
  args.push(
    '(',
    '-size', '1440x1100',
    `radial-gradient:rgba(${theme.glowRgb},${glowA})-rgba(${theme.glowRgb},0)`,
    ')',
    '-gravity', 'center',
    '-geometry', `+0${Math.round(iconOffsetY - 104) >= 0 ? '+' : ''}${Math.round(iconOffsetY - 104)}`,
    '-composite'
  );

  // Subtle concentric rounded halo frame around the 152x152 icon
  const icY = Math.round(256 + iconOffsetY);
  const ringAlpha = Math.max(0, Math.min(1, glowOpacity * 0.9)).toFixed(3);
  args.push(
    '-fill', 'none',
    '-stroke', `rgba(${theme.glowRgb},${ringAlpha})`,
    '-strokewidth', '1.8',
    '-draw', `roundrectangle 554,${icY - 86} 726,${icY + 86} 34,34`,
    '-stroke', `rgba(${theme.ringSecondaryRgb},${(glowOpacity * 0.5).toFixed(3)})`,
    '-strokewidth', '1.2',
    '-draw', `roundrectangle 540,${icY - 100} 740,${icY + 100} 42,42`
  );

  // Composite official NEXUS emblem icon
  if (textAlpha > 0.02) {
    args.push(
      '(',
      iconScaledPath,
      '-alpha', 'set',
      '-channel', 'A',
      '-evaluate', 'multiply', textAlpha.toFixed(3),
      '+channel',
      ')',
      '-gravity', 'center',
      '-geometry', `+0${Math.round(-104 + iconOffsetY) >= 0 ? '+' : ''}${Math.round(-104 + iconOffsetY)}`,
      '-composite'
    );
  }

  // Title: NEXUS LAUNCHER
  const titleA = Math.max(0, Math.min(1, textAlpha)).toFixed(3);
  args.push(
    '-stroke', 'none',
    '-font', 'DejaVu-Sans-Bold',
    '-pointsize', '46',
    '-kerning', '9',
    '-fill', `rgba(248,250,252,${titleA})`,
    '-gravity', 'center',
    '-annotate', `+4+${Math.round(52 + iconOffsetY * 0.4)}`, 'NEXUS LAUNCHER'
  );

  // Subtitle accent
  const subA = Math.max(0, Math.min(1, textAlpha * 0.76)).toFixed(3);
  args.push(
    '-font', 'DejaVu-Sans',
    '-pointsize', '16',
    '-kerning', '4.5',
    '-fill', `rgba(148,163,184,${subA})`,
    '-gravity', 'center',
    '-annotate', `+2+${Math.round(92 + iconOffsetY * 0.4)}`, theme.subtitle
  );

  // Sleek progress bar track
  const trA = Math.max(0, Math.min(1, barTrackAlpha * 0.22)).toFixed(3);
  args.push(
    '-fill', `rgba(148,163,184,${trA})`,
    '-draw', 'roundrectangle 470,496 810,502 3,3'
  );

  // Sweeping glowing indicator segment
  if (barCenterX !== null && barTrackAlpha > 0.05) {
    const segHalf = 58;
    const x1 = Math.max(470, Math.round(barCenterX - segHalf));
    const x2 = Math.min(810, Math.round(barCenterX + segHalf));
    if (x2 > x1 + 4) {
      const barA = Math.max(0, Math.min(1, barTrackAlpha)).toFixed(3);
      args.push(
        '-fill', `rgba(${theme.barRgb},${barA})`,
        '-draw', `roundrectangle ${x1},496 ${x2},502 3,3`
      );
      const midX1 = Math.max(x1, Math.round(barCenterX - segHalf * 0.45));
      const midX2 = Math.min(x2, Math.round(barCenterX + segHalf * 0.45));
      if (midX2 > midX1 + 2) {
        args.push(
          '-fill', `rgba(${theme.barCoreRgb},${Math.min(1, barTrackAlpha * 0.94).toFixed(3)})`,
          '-draw', `roundrectangle ${midX1},497 ${midX2},501 2,2`
        );
      }
    }
  }

  // Footer pill + "POWERED BY ANDROID <version>"
  const pillHalf = Math.round(theme.pillWidth / 2);
  const pillX1 = 640 - pillHalf;
  const pillX2 = 640 + pillHalf;
  const dotX = pillX1 + 30;
  const footBorderA = Math.max(0, Math.min(1, textAlpha * 0.3)).toFixed(3);
  const footBgA = Math.max(0, Math.min(1, textAlpha * 0.09)).toFixed(3);
  const footTextA = Math.max(0, Math.min(1, textAlpha * 0.92)).toFixed(3);
  const dotA = Math.max(0, Math.min(1, textAlpha * 0.96)).toFixed(3);
  args.push(
    '-fill', `rgba(${theme.glowRgb},${footBgA})`,
    '-stroke', `rgba(${theme.glowRgb},${footBorderA})`,
    '-strokewidth', '1.2',
    '-draw', `roundrectangle ${pillX1},622 ${pillX2},664 21,21`,
    '-stroke', 'none',
    '-fill', `rgba(${theme.dotRgb},${dotA})`,
    '-draw', `circle ${dotX},643 ${dotX + 5},643`,
    '-font', 'DejaVu-Sans-Bold',
    '-pointsize', '14',
    '-kerning', '2.5',
    '-fill', `rgba(226,232,240,${footTextA})`,
    '-gravity', 'center',
    '-annotate', '+14+283', theme.label
  );

  args.push('-depth', '8', '-strip', `PNG24:${outPath}`);
  execFileSync('convert', args, { stdio: 'inherit' });
}

function generateForVersion(version, { preview = false } = {}) {
  const theme = VERSION_THEMES[String(version)];
  if (!theme) throw new Error(`Unsupported Android version for bootanimation: ${version}`);
  if (!fs.existsSync(ICON_PATH)) throw new Error(`Missing icon asset: ${ICON_PATH}`);

  fs.mkdirSync(OUT_DIR, { recursive: true });
  const outZip = path.join(OUT_DIR, `bootanimation-android${theme.version}.zip`);
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), `nexus-bootanim-${theme.version}-`));
  try {
    const iconScaledPath = path.join(tmp, 'icon-152.png');
    execFileSync('convert', [ICON_PATH, '-resize', '152x152', iconScaledPath], { stdio: 'inherit' });

    const part0Dir = path.join(tmp, 'part0');
    const part1Dir = path.join(tmp, 'part1');
    fs.mkdirSync(part0Dir, { recursive: true });
    fs.mkdirSync(part1Dir, { recursive: true });

    const entries = [];
    const desc = `${WIDTH} ${HEIGHT} ${FPS}\np 1 0 part0\np 0 0 part1\n`;
    entries.push({ name: 'desc.txt', data: Buffer.from(desc, 'utf8') });

    for (let i = 0; i < PART0_FRAMES; i++) {
      const t = i / (PART0_FRAMES - 1);
      const ease = easeOutCubic(t);
      const name = `${String(i).padStart(5, '0')}.png`;
      const outPath = path.join(part0Dir, name);
      renderBaseFrame(outPath, theme, {
        iconScaledPath,
        glowOpacity: 0.04 + ease * 0.24,
        textAlpha: ease,
        iconOffsetY: Math.round((1 - ease) * 26),
        barTrackAlpha: ease,
        barCenterX: null
      });
      entries.push({ name: `part0/${name}`, data: fs.readFileSync(outPath) });
    }

    for (let i = 0; i < PART1_FRAMES; i++) {
      const phase = i / PART1_FRAMES;
      const pulse = 0.5 + 0.5 * Math.sin(phase * Math.PI * 2);
      const sweep = 0.5 - 0.5 * Math.cos(phase * Math.PI * 2);
      const barCenterX = 470 + sweep * (810 - 470);
      const name = `${String(i).padStart(5, '0')}.png`;
      const outPath = path.join(part1Dir, name);
      renderBaseFrame(outPath, theme, {
        iconScaledPath,
        glowOpacity: 0.22 + pulse * 0.14,
        textAlpha: 1,
        iconOffsetY: 0,
        barTrackAlpha: 1,
        barCenterX
      });
      entries.push({ name: `part1/${name}`, data: fs.readFileSync(outPath) });
    }

    const zipBuf = buildStoredZip(entries);
    fs.writeFileSync(outZip, zipBuf);

    if (theme.version === '9') {
      fs.writeFileSync(path.join(OUT_DIR, 'bootanimation.zip'), zipBuf);
    }

    if (preview) {
      fs.copyFileSync(path.join(part1Dir, '00006.png'), path.join(OUT_DIR, `bootanim-android${theme.version}-preview.png`));
    }

    console.log(`Generated ${path.basename(outZip)} (${(zipBuf.length / (1024 * 1024)).toFixed(2)} MB, ${entries.length} entries, ZIP_STORED)`);
    return outZip;
  } finally {
    fs.rmSync(tmp, { recursive: true, force: true });
  }
}

function generateAll({ preview = false } = {}) {
  return Object.keys(VERSION_THEMES).map((v) => generateForVersion(v, { preview }));
}

if (require.main === module) {
  const preview = process.argv.includes('--preview');
  const verArg = process.argv.find((a) => a.startsWith('--version='));
  if (verArg) {
    generateForVersion(verArg.split('=')[1], { preview });
  } else {
    generateAll({ preview });
  }
}

module.exports = { VERSION_THEMES, generateForVersion, generateAll, buildStoredZip, OUT_DIR };
