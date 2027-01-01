'use strict';

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const https = require('node:https');

const TRUSTED_DOWNLOAD_HOSTS = new Set([
  'github.com',
  'objects.githubusercontent.com',
  'github-releases.githubusercontent.com',
  'release-assets.githubusercontent.com',
  'sourceforge.net',
  'downloads.sourceforge.net',
  'www.android-x86.org',
  'blissos.org',
  'download.virtualbox.org',
  'www.virtualbox.org'
]);

const MAX_ISO_BYTES = 6 * 1024 * 1024 * 1024; // 6 GB

function isTrustedHttpsUrl(rawUrl) {
  try {
    const parsed = new URL(String(rawUrl).trim());
    if (parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    return TRUSTED_DOWNLOAD_HOSTS.has(host) || host.endsWith('.dl.sourceforge.net');
  } catch {
    return false;
  }
}

function computeFileChecksum(filePath, algorithm = 'sha256') {
  const normalized = String(algorithm || 'sha256').toLowerCase();
  if (!['sha1', 'sha256'].includes(normalized)) {
    return Promise.reject(new Error(`Algoritmo de checksum no soportado: ${algorithm}`));
  }
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash(normalized);
    const stream = fs.createReadStream(filePath);
    stream.on('data', (chunk) => hash.update(chunk));
    stream.on('error', reject);
    stream.on('end', () => resolve(hash.digest('hex')));
  });
}

async function verifyChecksum(filePath, expectedHex, algorithm = 'sha256') {
  if (!expectedHex) {
    return { verified: false, algorithm: null, actual: null, reason: 'Sin checksum estático publicado' };
  }
  const actual = await computeFileChecksum(filePath, algorithm);
  const ok = actual.toLowerCase() === String(expectedHex).trim().toLowerCase();
  return {
    verified: ok,
    algorithm: algorithm.toLowerCase(),
    actual,
    expected: String(expectedHex).trim().toLowerCase(),
    reason: ok ? 'Checksum verificado' : 'El checksum no coincide'
  };
}

function downloadFileWithProgress({ url, destinationPath, onProgress, signal, maxBytes = MAX_ISO_BYTES, redirectDepth = 0 }) {
  return new Promise((resolve, reject) => {
    if (redirectDepth > 5) {
      reject(new Error('Demasiadas redirecciones al descargar.'));
      return;
    }
    if (!isTrustedHttpsUrl(url)) {
      reject(new Error('URL no autorizada o sin HTTPS. Solo se permiten fuentes oficiales.'));
      return;
    }
    if (signal?.aborted) {
      reject(new Error('Descarga cancelada por el usuario.'));
      return;
    }

    fs.mkdirSync(path.dirname(destinationPath), { recursive: true });

    const req = https.get(url, { headers: { 'User-Agent': 'NEXUS-Desktop/2.0' } }, (res) => {
      if ([301, 302, 303, 307, 308].includes(res.statusCode) && res.headers.location) {
        const nextUrl = new URL(res.headers.location, url).toString();
        res.resume();
        resolve(downloadFileWithProgress({
          url: nextUrl,
          destinationPath,
          onProgress,
          signal,
          maxBytes,
          redirectDepth: redirectDepth + 1
        }));
        return;
      }

      if (res.statusCode !== 200) {
        res.resume();
        reject(new Error(`Servidor respondió HTTP ${res.statusCode}`));
        return;
      }

      const totalBytes = Number(res.headers['content-length'] || 0);
      let downloadedBytes = 0;
      const out = fs.createWriteStream(destinationPath);

      const abortHandler = () => {
        req.destroy(new Error('Descarga cancelada por el usuario.'));
        out.destroy();
        fs.rmSync(destinationPath, { force: true });
      };
      signal?.addEventListener('abort', abortHandler, { once: true });

      res.on('data', (chunk) => {
        downloadedBytes += chunk.length;
        if (downloadedBytes > maxBytes) {
          req.destroy(new Error('El archivo excede el tamaño máximo permitido.'));
          out.destroy();
          fs.rmSync(destinationPath, { force: true });
          return;
        }
        if (onProgress) {
          const percent = totalBytes > 0 ? Math.min(100, Math.round((downloadedBytes / totalBytes) * 100)) : null;
          onProgress({ downloadedBytes, totalBytes, percent });
        }
      });

      res.on('error', (err) => {
        signal?.removeEventListener('abort', abortHandler);
        out.destroy();
        fs.rmSync(destinationPath, { force: true });
        reject(err);
      });

      out.on('finish', () => {
        signal?.removeEventListener('abort', abortHandler);
        out.close(() => resolve({ destinationPath, downloadedBytes, totalBytes }));
      });

      out.on('error', (err) => {
        signal?.removeEventListener('abort', abortHandler);
        fs.rmSync(destinationPath, { force: true });
        reject(err);
      });

      res.pipe(out);
    });

    req.on('error', (err) => {
      fs.rmSync(destinationPath, { force: true });
      reject(err);
    });
  });
}

module.exports = {
  isTrustedHttpsUrl,
  computeFileChecksum,
  verifyChecksum,
  downloadFileWithProgress
};
