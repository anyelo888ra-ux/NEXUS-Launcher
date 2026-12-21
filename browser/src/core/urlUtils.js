'use strict';

const DEFAULT_SEARCH_ENGINES = [
  {
    id: 'nexus_search',
    name: 'NEXUS Search',
    queryUrl: 'http://127.0.0.1:8787/?q={q}',
    description: 'Buscador híbrido local/público oficial de NEXUS'
  },
  {
    id: 'duckduckgo',
    name: 'DuckDuckGo',
    queryUrl: 'https://duckduckgo.com/?q={q}',
    description: 'Búsqueda privada externa'
  },
  {
    id: 'wikipedia_es',
    name: 'Wikipedia (ES)',
    queryUrl: 'https://es.wikipedia.org/wiki/Special:Search?search={q}',
    description: 'Enciclopedia abierta'
  }
];

function isBlockedScheme(rawInput) {
  const lower = String(rawInput || '').trim().toLowerCase();
  return lower.startsWith('javascript:') || lower.startsWith('vbscript:') || lower.startsWith('data:text/html');
}

function resolveOmniboxInput(rawInput, { searchEngineUrl, httpsOnly = true } = {}) {
  const input = String(rawInput || '').trim();
  if (!input) return { type: 'newtab', url: 'nexus://newtab', warning: null };
  if (input === 'nexus://newtab') return { type: 'newtab', url: 'nexus://newtab', warning: null };
  if (isBlockedScheme(input)) return { type: 'blocked', url: null, warning: 'Esquema potencialmente inseguro bloqueado.' };

  const hasScheme = /^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(input);
  const looksLikeHost = !/\s/.test(input) && (input.includes('.') || input.startsWith('localhost'));

  if (hasScheme) {
    try {
      const parsed = new URL(input);
      if (parsed.protocol === 'http:' && httpsOnly && parsed.hostname !== '127.0.0.1' && parsed.hostname !== 'localhost') {
        return {
          type: 'url',
          url: input.replace(/^http:/i, 'https:'),
          warning: 'Actualizado automáticamente a HTTPS.'
        };
      }
      if (!['http:', 'https:'].includes(parsed.protocol)) {
        return { type: 'blocked', url: null, warning: 'Solo se permiten direcciones HTTP y HTTPS.' };
      }
      return {
        type: 'url',
        url: parsed.toString(),
        warning: parsed.protocol === 'http:' && parsed.hostname !== '127.0.0.1' && parsed.hostname !== 'localhost'
          ? 'Conexión no cifrada (HTTP).'
          : null
      };
    } catch {
      return { type: 'search', url: buildSearchUrl(input, searchEngineUrl), warning: null };
    }
  }

  if (looksLikeHost) {
    const scheme = httpsOnly ? 'https://' : 'http://';
    return { type: 'url', url: `${scheme}${input}`, warning: null };
  }

  return { type: 'search', url: buildSearchUrl(input, searchEngineUrl), warning: null };
}

function buildSearchUrl(query, template) {
  const tpl = template || DEFAULT_SEARCH_ENGINES[0].queryUrl;
  return tpl.replace('{q}', encodeURIComponent(String(query || '').trim()));
}

module.exports = { DEFAULT_SEARCH_ENGINES, isBlockedScheme, resolveOmniboxInput, buildSearchUrl };
