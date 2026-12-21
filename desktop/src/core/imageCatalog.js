'use strict';

const fs = require('node:fs');
const path = require('node:path');

function loadImageCatalog(customPath) {
  const candidates = [
    customPath,
    process.resourcesPath ? path.join(process.resourcesPath, 'android-images.json') : null,
    path.resolve(__dirname, '../../../shared-api/android-images.json')
  ].filter(Boolean);

  for (const filePath of candidates) {
    if (fs.existsSync(filePath)) {
      const parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
      return parsed;
    }
  }
  throw new Error('No se encontró shared-api/android-images.json.');
}

function getCompatibleImages(catalog, hardware, filters = {}) {
  const hostIs64 = Boolean(hardware?.is64Bit);
  const ramMb = Number(hardware?.totalRamMb || 0);
  const freeDiskGb = hardware?.freeDiskGb;

  return (catalog.images || [])
    .filter((img) => {
      if (filters.androidVersion && img.androidVersion !== String(filters.androidVersion)) return false;
      if (filters.architecture && img.architecture !== filters.architecture) return false;
      // Solo mostrar combinaciones verificadas y compatibles con el host
      if (img.architecture === 'x86_64' && !hostIs64) return false;
      return true;
    })
    .map((img) => {
      const hasEnoughRam = ramMb === 0 || ramMb >= img.minRamMb + 1024;
      const hasEnoughDisk = freeDiskGb === null || freeDiskGb === undefined || freeDiskGb >= img.recommendedDiskGb;
      return {
        ...img,
        compatible: hasEnoughRam && hasEnoughDisk,
        compatibilityReasons: [
          !hasEnoughRam ? `Se recomiendan al menos ${img.minRamMb + 1024} MB de RAM en el equipo.` : null,
          !hasEnoughDisk ? `Se necesitan al menos ${img.recommendedDiskGb} GB libres en disco.` : null
        ].filter(Boolean)
      };
    });
}

function getSupportedMatrix(catalog) {
  const matrix = {};
  for (const img of catalog.images || []) {
    if (!matrix[img.androidVersion]) matrix[img.androidVersion] = [];
    if (!matrix[img.androidVersion].includes(img.architecture)) {
      matrix[img.androidVersion].push(img.architecture);
    }
  }
  return matrix;
}

module.exports = { loadImageCatalog, getCompatibleImages, getSupportedMatrix };
