'use strict';

const https = require('node:https');

const RELEASES_API = 'https://api.github.com/repos/anyelo888ra-ux/NEXUS-Launcher/releases';

function matchesChannel(release, channel) {
  if (release.draft) return false;
  const tag = String(release.tag_name || '').toLowerCase();
  if (channel === 'stable') return !release.prerelease && !/alpha|beta|dev|rc/.test(tag);
  if (channel === 'beta') return !/alpha|dev/.test(tag) && (/beta|rc/.test(tag) || Boolean(release.prerelease));
  return true; // development incluye las más recientes
}

function selectReleaseForChannel(releases, channel = 'stable') {
  if (!Array.isArray(releases)) return null;
  return releases.find((r) => matchesChannel(r, channel)) || null;
}

function compareSemver(current, remote) {
  const norm = (v) => String(v || '').trim().replace(/^v/i, '').split('-')[0].split('.').map((n) => parseInt(n, 10) || 0);
  const c = norm(current);
  const r = norm(remote);
  for (let i = 0; i < Math.max(c.length, r.length); i++) {
    if ((r[i] || 0) !== (c[i] || 0)) return (r[i] || 0) - (c[i] || 0);
  }
  return 0;
}

function checkForUpdates(currentVersion, channel = 'stable') {
  return new Promise((resolve, reject) => {
    const req = https.get(RELEASES_API, {
      headers: {
        'Accept': 'application/vnd.github+json',
        'User-Agent': 'NEXUS-Desktop/1.0'
      }
    }, (res) => {
      let body = '';
      res.on('data', (chunk) => { body += chunk; });
      res.on('end', () => {
        if (res.statusCode !== 200) {
          reject(new Error(`GitHub Releases API devolvió HTTP ${res.statusCode}`));
          return;
        }
        try {
          const releases = JSON.parse(body);
          const candidate = selectReleaseForChannel(releases, channel);
          if (!candidate) {
            resolve({ available: false, channel, currentVersion });
            return;
          }
          const isNewer = compareSemver(currentVersion, candidate.tag_name) > 0;
          resolve({
            available: isNewer,
            channel,
            currentVersion,
            latestTag: candidate.tag_name,
            notes: candidate.body || '',
            htmlUrl: candidate.html_url,
            assets: (candidate.assets || []).map((a) => ({
              name: a.name,
              size: a.size,
              url: a.browser_download_url
            }))
          });
        } catch (err) {
          reject(err);
        }
      });
    });
    req.on('error', reject);
  });
}

module.exports = { matchesChannel, selectReleaseForChannel, compareSemver, checkForUpdates };
