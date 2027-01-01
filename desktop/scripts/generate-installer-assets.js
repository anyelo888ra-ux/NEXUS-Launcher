#!/usr/bin/env node
/**
 * Zero-dependency branded installer asset generator for NEXUS Desktop.
 * Generates:
 *   - desktop/installer/icon.png (512x512 RGBA PNG)
 *   - desktop/installer/icon.ico (16, 32, 48, 64, 128 BMP-in-ICO + 256 PNG-in-ICO)
 *   - desktop/installer/installerSidebar.bmp (164x314 24-bit uncompressed BMP)
 *   - desktop/installer/installerHeader.bmp (150x57 24-bit uncompressed BMP)
 * Works identically on Windows, Linux, and macOS with zero npm dependencies.
 */
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const OUT_DIR = path.resolve(__dirname, '..', 'installer');

function clamp(v, lo = 0, hi = 255) {
  return v < lo ? lo : v > hi ? hi : v;
}

function lerp(a, b, t) {
  return a + (b - a) * t;
}

function smoothstep(edge0, edge1, x) {
  const t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
  return t * t * (3 - 2 * t);
}

// Signed distance to rounded box centered at (0, 0)
function sdRoundedBox(px, py, hx, hy, r) {
  const qx = Math.abs(px) - hx + r;
  const qy = Math.abs(py) - hy + r;
  return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
}

// Signed distance from point (px, py) to segment (ax, ay)-(bx, by)
function sdSegment(px, py, ax, ay, bx, by) {
  const pax = px - ax;
  const pay = py - ay;
  const bax = bx - ax;
  const bay = by - ay;
  const h = Math.max(0, Math.min(1, (pax * bax + pay * bay) / (bax * bax + bay * bay)));
  return Math.hypot(pax - bax * h, pay - bay * h);
}

// Signed distance to crisp geometric "N" monogram inside normalized [-0.5..0.5] square
function sdNexusN(nx, ny) {
  const xL = -0.22;
  const xR = 0.22;
  const yT = -0.24;
  const yB = 0.24;
  const dLeft = sdSegment(nx, ny, xL, yB, xL, yT);
  const dDiag = sdSegment(nx, ny, xL, yT, xR, yB);
  const dRight = sdSegment(nx, ny, xR, yB, xR, yT);
  return Math.min(dLeft, dDiag, dRight) - 0.058;
}

// Render RGBA icon canvas of size SxS
function renderIconRgba(size) {
  const buf = Buffer.alloc(size * size * 4);
  const inv = 1 / size;
  const aa = Math.max(0.004, 1.35 * inv);

  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const u = (x + 0.5) * inv;
      const v = (y + 0.5) * inv;
      const px = u - 0.5;
      const py = v - 0.5;

      // Squircle mask
      const dOuter = sdRoundedBox(px, py, 0.46, 0.46, 0.145);
      const outerAlpha = 1 - smoothstep(-aa, aa, dOuter);
      if (outerAlpha <= 0.001) continue;

      // Gradient cyan (#38BDF8) -> indigo (#6366F1)
      const gradT = Math.max(0, Math.min(1, u * 0.65 + v * 0.55 - 0.08));
      let r = lerp(56, 99, gradT);
      let g = lerp(189, 102, gradT);
      let b = lerp(248, 241, gradT);

      // Inner dark glass plate for high contrast
      const dInner = sdRoundedBox(px, py, 0.395, 0.395, 0.115);
      const innerMix = 1 - smoothstep(-aa, aa, dInner);
      if (innerMix > 0) {
        const ir = lerp(13, 21, v);
        const ig = lerp(20, 32, v);
        const ib = lerp(38, 62, v);
        // Subtle top-left glow inside plate
        const glow = Math.max(0, 1 - Math.hypot(px + 0.18, py + 0.22) * 1.9);
        r = lerp(r, ir + glow * 26, innerMix * 0.92);
        g = lerp(g, ig + glow * 54, innerMix * 0.92);
        b = lerp(b, ib + glow * 88, innerMix * 0.92);
      }

      // Soft neon halo behind the N
      const dN = sdNexusN(px, py);
      if (dN > 0 && dN < 0.09) {
        const halo = (1 - dN / 0.09) * 0.32 * innerMix;
        r = lerp(r, 56, halo);
        g = lerp(g, 189, halo);
        b = lerp(b, 248, halo);
      }

      // Crisp white N glyph
      const nAlpha = 1 - smoothstep(-aa, aa, dN);
      if (nAlpha > 0) {
        r = lerp(r, 248, nAlpha);
        g = lerp(g, 250, nAlpha);
        b = lerp(b, 252, nAlpha);
      }

      // Subtle top specular rim
      const rim = Math.exp(-Math.pow((dOuter + 0.012) / 0.014, 2)) * Math.max(0, 0.45 - v * 0.7);
      r = clamp(r + rim * 255);
      g = clamp(g + rim * 255);
      b = clamp(b + rim * 255);

      const idx = (y * size + x) * 4;
      buf[idx] = Math.round(r);
      buf[idx + 1] = Math.round(g);
      buf[idx + 2] = Math.round(b);
      buf[idx + 3] = Math.round(clamp(outerAlpha * 255));
    }
  }
  return buf;
}

// CRC32 table for PNG chunks
const CRC_TABLE = new Uint32Array(256);
for (let n = 0; n < 256; n++) {
  let c = n;
  for (let k = 0; k < 8; k++) {
    c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
  }
  CRC_TABLE[n] = c >>> 0;
}

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const typeBuf = Buffer.from(type, 'ascii');
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const crcInput = Buffer.concat([typeBuf, data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(crcInput), 0);
  return Buffer.concat([len, typeBuf, data, crc]);
}

function encodePng(width, height, rgba) {
  const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;

  const stride = width * 4;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0; // filter None
    rgba.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const idat = zlib.deflateSync(raw, { level: 9 });
  return Buffer.concat([
    sig,
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', idat),
    pngChunk('IEND', Buffer.alloc(0))
  ]);
}

// 32-bit BGRA BMP-in-ICO entry (compatibility with legacy NSIS & Windows shell)
function encodeIcoBmpEntry(size, rgba) {
  const headerSize = 40;
  const xorSize = size * size * 4;
  const andRowBytes = Math.ceil(size / 32) * 4;
  const andSize = andRowBytes * size;
  const buf = Buffer.alloc(headerSize + xorSize + andSize);

  buf.writeUInt32LE(headerSize, 0);
  buf.writeInt32LE(size, 4);
  buf.writeInt32LE(size * 2, 8); // XOR + AND height
  buf.writeUInt16LE(1, 12); // planes
  buf.writeUInt16LE(32, 14); // bpp
  buf.writeUInt32LE(0, 16); // BI_RGB
  buf.writeUInt32LE(xorSize + andSize, 20);

  for (let y = 0; y < size; y++) {
    const srcY = size - 1 - y; // bottom-up
    for (let x = 0; x < size; x++) {
      const s = (srcY * size + x) * 4;
      const d = headerSize + (y * size + x) * 4;
      const a = rgba[s + 3];
      buf[d] = rgba[s + 2];     // B
      buf[d + 1] = rgba[s + 1]; // G
      buf[d + 2] = rgba[s];     // R
      buf[d + 3] = a;           // A

      if (a < 128) {
        const byteIdx = headerSize + xorSize + y * andRowBytes + (x >> 3);
        buf[byteIdx] |= (0x80 >> (x & 7));
      }
    }
  }
  return buf;
}

function encodeIco(entries) {
  const header = Buffer.alloc(6);
  header.writeUInt16LE(0, 0);
  header.writeUInt16LE(1, 2); // ICO
  header.writeUInt16LE(entries.length, 4);

  const dir = Buffer.alloc(entries.length * 16);
  let offset = 6 + dir.length;
  const payloads = [];

  entries.forEach((entry, i) => {
    const base = i * 16;
    dir[base] = entry.size >= 256 ? 0 : entry.size;
    dir[base + 1] = entry.size >= 256 ? 0 : entry.size;
    dir[base + 2] = 0;
    dir[base + 3] = 0;
    dir.writeUInt16LE(1, base + 4);
    dir.writeUInt16LE(32, base + 6);
    dir.writeUInt32LE(entry.data.length, base + 8);
    dir.writeUInt32LE(offset, base + 12);
    offset += entry.data.length;
    payloads.push(entry.data);
  });

  return Buffer.concat([header, dir, ...payloads]);
}

// 24-bit uncompressed bottom-up BMP (format required by NSIS MUI2)
function encodeBmp24(width, height, rgbBuffer) {
  const rowSize = Math.ceil((width * 3) / 4) * 4;
  const pixelBytes = rowSize * height;
  const fileSize = 54 + pixelBytes;
  const buf = Buffer.alloc(fileSize);

  buf.write('BM', 0, 'ascii');
  buf.writeUInt32LE(fileSize, 2);
  buf.writeUInt32LE(54, 10);

  buf.writeUInt32LE(40, 14);
  buf.writeInt32LE(width, 18);
  buf.writeInt32LE(height, 22);
  buf.writeUInt16LE(1, 26);
  buf.writeUInt16LE(24, 28);
  buf.writeUInt32LE(0, 30);
  buf.writeUInt32LE(pixelBytes, 34);
  buf.writeInt32LE(2835, 38); // ~72 DPI
  buf.writeInt32LE(2835, 42);

  for (let y = 0; y < height; y++) {
    const srcY = height - 1 - y;
    const rowOff = 54 + y * rowSize;
    for (let x = 0; x < width; x++) {
      const s = (srcY * width + x) * 3;
      const d = rowOff + x * 3;
      buf[d] = rgbBuffer[s + 2];     // B
      buf[d + 1] = rgbBuffer[s + 1]; // G
      buf[d + 2] = rgbBuffer[s];     // R
    }
  }
  return buf;
}

function compositeRgbaOverRgb(dst, dw, dh, src, sw, sh, ox, oy) {
  for (let y = 0; y < sh; y++) {
    const dy = oy + y;
    if (dy < 0 || dy >= dh) continue;
    for (let x = 0; x < sw; x++) {
      const dx = ox + x;
      if (dx < 0 || dx >= dw) continue;
      const si = (y * sw + x) * 4;
      const a = src[si + 3] / 255;
      if (a <= 0.001) continue;
      const di = (dy * dw + dx) * 3;
      dst[di] = Math.round(lerp(dst[di], src[si], a));
      dst[di + 1] = Math.round(lerp(dst[di + 1], src[si + 1], a));
      dst[di + 2] = Math.round(lerp(dst[di + 2], src[si + 2], a));
    }
  }
}

function renderSidebarBmp() {
  const W = 164;
  const H = 314;
  const rgb = Buffer.alloc(W * H * 3);

  for (let y = 0; y < H; y++) {
    const v = y / (H - 1);
    for (let x = 0; x < W; x++) {
      const u = x / (W - 1);
      // Deep NEXUS slate gradient
      let r = lerp(11, 16, v);
      let g = lerp(17, 26, v);
      let b = lerp(32, 54, v);

      // Ambient cyan glow near top
      const gTop = Math.exp(-((u - 0.5) * (u - 0.5) * 4.5 + (v - 0.24) * (v - 0.24) * 10));
      r += gTop * 24;
      g += gTop * 94;
      b += gTop * 138;

      // Ambient indigo glow near bottom
      const gBot = Math.exp(-((u - 0.2) * (u - 0.2) * 3.8 + (v - 0.88) * (v - 0.88) * 7.5));
      r += gBot * 46;
      g += gBot * 42;
      b += gBot * 124;

      // Subtle architectural grid lines
      if (x % 20 === 0 || y % 20 === 0) {
        r += 5;
        g += 8;
        b += 14;
      }

      // Accent gradient divider bar below emblem
      if (y >= 134 && y <= 136 && x >= 28 && x <= W - 28) {
        const bt = (x - 28) / (W - 56);
        r = lerp(56, 99, bt);
        g = lerp(189, 102, bt);
        b = lerp(248, 241, bt);
      }

      // Subtle right border highlight separating sidebar from wizard page
      if (x === W - 1) {
        r = 56;
        g = 189;
        b = 248;
      }

      const i = (y * W + x) * 3;
      rgb[i] = clamp(Math.round(r));
      rgb[i + 1] = clamp(Math.round(g));
      rgb[i + 2] = clamp(Math.round(b));
    }
  }

  // Place crisp 84x84 NEXUS icon centered near top
  const emblem = renderIconRgba(84);
  compositeRgbaOverRgb(rgb, W, H, emblem, 84, 84, Math.floor((W - 84) / 2), 34);

  // Clean horizontal pill bars representing feature highlights below divider
  const pillYs = [166, 198, 230];
  pillYs.forEach((py, idx) => {
    for (let y = py; y < py + 12; y++) {
      for (let x = 24; x < W - 24; x++) {
        const i = (y * W + x) * 3;
        rgb[i] = clamp(Math.round(lerp(rgb[i], 30, 0.72)));
        rgb[i + 1] = clamp(Math.round(lerp(rgb[i + 1], 44, 0.72)));
        rgb[i + 2] = clamp(Math.round(lerp(rgb[i + 2], 74, 0.72)));
        if (x >= 28 && x <= 33 && y >= py + 3 && y <= py + 8) {
          rgb[i] = idx === 1 ? 52 : 56;
          rgb[i + 1] = idx === 1 ? 211 : 189;
          rgb[i + 2] = idx === 1 ? 153 : 248;
        }
      }
    }
  });

  // Footer accent line
  for (let x = 0; x < W; x++) {
    const bt = x / (W - 1);
    const i = ((H - 3) * W + x) * 3;
    rgb[i] = Math.round(lerp(56, 99, bt));
    rgb[i + 1] = Math.round(lerp(189, 102, bt));
    rgb[i + 2] = Math.round(lerp(248, 241, bt));
    const i2 = ((H - 2) * W + x) * 3;
    rgb[i2] = rgb[i];
    rgb[i2 + 1] = rgb[i + 1];
    rgb[i2 + 2] = rgb[i + 2];
  }

  return encodeBmp24(W, H, rgb);
}

function renderHeaderBmp() {
  const W = 150;
  const H = 57;
  const rgb = Buffer.alloc(W * H * 3);

  for (let y = 0; y < H; y++) {
    for (let x = 0; x < W; x++) {
      const u = x / (W - 1);
      // Light clean header keeping NSIS dark text crisp and readable
      let r = lerp(248, 232, u * 0.8);
      let g = lerp(250, 238, u * 0.8);
      let b = lerp(252, 248, u * 0.8);

      // Bottom 2px NEXUS cyan->indigo accent bar
      if (y >= H - 2) {
        r = lerp(56, 99, u);
        g = lerp(189, 102, u);
        b = lerp(248, 241, u);
      }

      const i = (y * W + x) * 3;
      rgb[i] = clamp(Math.round(r));
      rgb[i + 1] = clamp(Math.round(g));
      rgb[i + 2] = clamp(Math.round(b));
    }
  }

  // Mini 38x38 NEXUS icon on the right side
  const mini = renderIconRgba(38);
  compositeRgbaOverRgb(rgb, W, H, mini, 38, 38, W - 48, 9);

  return encodeBmp24(W, H, rgb);
}

function ensureAssets({ force = false } = {}) {
  fs.mkdirSync(OUT_DIR, { recursive: true });

  const icon512Path = path.join(OUT_DIR, 'icon.png');
  const icoPath = path.join(OUT_DIR, 'icon.ico');
  const sidebarPath = path.join(OUT_DIR, 'installerSidebar.bmp');
  const headerPath = path.join(OUT_DIR, 'installerHeader.bmp');

  const needsIcon = force || !fs.existsSync(icon512Path) || fs.statSync(icon512Path).size === 0;
  const needsIco = force || !fs.existsSync(icoPath) || fs.statSync(icoPath).size === 0;
  const needsSidebar = force || !fs.existsSync(sidebarPath) || fs.statSync(sidebarPath).size === 0;
  const needsHeader = force || !fs.existsSync(headerPath) || fs.statSync(headerPath).size === 0;

  if (needsIcon) {
    const png512 = encodePng(512, 512, renderIconRgba(512));
    fs.writeFileSync(icon512Path, png512);
    console.log(`Generated ${icon512Path} (${png512.length} bytes)`);
  }

  if (needsIco) {
    const sizes = [16, 32, 48, 64, 128];
    const entries = sizes.map((sz) => ({
      size: sz,
      data: encodeIcoBmpEntry(sz, renderIconRgba(sz))
    }));
    entries.push({
      size: 256,
      data: encodePng(256, 256, renderIconRgba(256))
    });
    const ico = encodeIco(entries);
    fs.writeFileSync(icoPath, ico);
    console.log(`Generated ${icoPath} (${ico.length} bytes)`);
  }

  if (needsSidebar) {
    const sidebar = renderSidebarBmp();
    fs.writeFileSync(sidebarPath, sidebar);
    console.log(`Generated ${sidebarPath} (${sidebar.length} bytes)`);
  }

  if (needsHeader) {
    const header = renderHeaderBmp();
    fs.writeFileSync(headerPath, header);
    console.log(`Generated ${headerPath} (${header.length} bytes)`);
  }

  for (const required of ['installer.nsh', 'license-credits.txt']) {
    const full = path.join(OUT_DIR, required);
    if (!fs.existsSync(full) || fs.statSync(full).size === 0) {
      throw new Error(`Missing required text resource: ${full}`);
    }
  }
}

if (require.main === module) {
  const force = process.argv.includes('--force');
  ensureAssets({ force });
  console.log('NEXUS Desktop installer assets ready in desktop/installer/.');
}

module.exports = { ensureAssets, OUT_DIR };
