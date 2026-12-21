'use strict';

const http = require('node:http');
const crypto = require('node:crypto');
const {
  createProviderConfig,
  getPublicProviderStatus,
  generateReply
} = require('./providers/adapters');
const { SessionStore } = require('./sessions');
const { listTools, parseNaturalCommand, executeTool } = require('./tools');

const MAX_BODY_BYTES = 64 * 1024;

function parseAllowedOrigins(raw) {
  return new Set(
    String(raw || 'http://127.0.0.1:8787,http://localhost:8787')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
  );
}

function constantTimeEquals(a, b) {
  const bufA = Buffer.from(String(a || ''));
  const bufB = Buffer.from(String(b || ''));
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(new Error('PAYLOAD_TOO_LARGE'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (chunks.length === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8')));
      } catch {
        reject(new Error('INVALID_JSON'));
      }
    });
    req.on('error', reject);
  });
}

function applyCorsHeaders(req, res, allowedOrigins, requireAuth) {
  const origin = req.headers.origin;
  if (origin && allowedOrigins.has(origin)) {
    res.setHeader('Access-Control-Allow-Origin', origin);
    res.setHeader('Vary', 'Origin');
  } else if (!requireAuth && origin) {
    // No se usa wildcard con endpoints autenticados
    res.setHeader('Vary', 'Origin');
  }
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,DELETE,OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,Authorization');
  res.setHeader('X-Content-Type-Options', 'nosniff');
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body)
  });
  res.end(body);
}

function createAiServer({ env = process.env, customFetch = null } = {}) {
  const config = createProviderConfig(env);
  const accessToken = String(env.NEXUS_AI_ACCESS_TOKEN || '').trim();
  const allowedOrigins = parseAllowedOrigins(env.NEXUS_AI_ALLOWED_ORIGINS);
  const sessions = new SessionStore();

  function isAuthorized(req) {
    if (!accessToken) return true;
    const header = String(req.headers.authorization || '');
    if (!header.startsWith('Bearer ')) return false;
    return constantTimeEquals(header.slice(7).trim(), accessToken);
  }

  const server = http.createServer(async (req, res) => {
    applyCorsHeaders(req, res, allowedOrigins, Boolean(accessToken));
    if (req.method === 'OPTIONS') {
      res.writeHead(204);
      res.end();
      return;
    }

    let urlObj;
    try {
      urlObj = new URL(req.url || '/', 'http://127.0.0.1');
    } catch {
      sendJson(res, 400, { error: 'URL no válida.' });
      return;
    }
    const pathname = urlObj.pathname;

    if (req.method === 'GET' && (pathname === '/health' || pathname === '/api/health')) {
      sendJson(res, 200, { ok: true, service: 'nexus-ai-core', status: getPublicProviderStatus(config) });
      return;
    }

    if (req.method === 'GET' && pathname === '/api/config') {
      sendJson(res, 200, {
        ...getPublicProviderStatus(config),
        authRequired: Boolean(accessToken),
        tools: listTools()
      });
      return;
    }

    if (!isAuthorized(req)) {
      sendJson(res, 401, { error: 'No autorizado. Envía Authorization: Bearer <token>.' });
      return;
    }

    try {
      if (req.method === 'POST' && pathname === '/api/chat') {
        const body = await readJsonBody(req);
        const message = String(body.message || '').trim();
        if (!message) {
          sendJson(res, 400, { error: 'El campo "message" es obligatorio.' });
          return;
        }
        const remember = body.saveHistory !== false;
        const sessionId = sessions.ensureId(body.sessionId);
        const history = remember ? sessions.getHistory(sessionId) : [];
        const messages = [...history, { role: 'user', content: message.slice(0, 4000) }];
        const reply = await generateReply({
          config,
          messages,
          context: body.context && typeof body.context === 'object' ? body.context : null,
          customFetch
        });
        sessions.append(sessionId, 'user', message, remember);
        sessions.append(sessionId, 'assistant', reply.text, remember);
        const suggestedAction = parseNaturalCommand(message);
        sendJson(res, 200, {
          sessionId,
          reply: reply.text,
          provider: reply.provider,
          model: reply.model,
          isGenerativeAi: reply.isGenerativeAi,
          suggestedAction
        });
        return;
      }

      if (req.method === 'POST' && pathname === '/api/summarize') {
        const body = await readJsonBody(req);
        const text = String(body.text || '').trim();
        if (!text) {
          sendJson(res, 400, { error: 'El campo "text" es obligatorio.' });
          return;
        }
        const messages = [{ role: 'user', content: `Resume brevemente en puntos claros:\n\n${text.slice(0, 3500)}` }];
        const reply = await generateReply({ config, messages, customFetch });
        sendJson(res, 200, {
          summary: reply.isGenerativeAi
            ? reply.text
            : text.split(/(?<=[.!?])\s+/).slice(0, 3).join(' ').slice(0, 360),
          provider: reply.provider,
          isGenerativeAi: reply.isGenerativeAi
        });
        return;
      }

      if (req.method === 'POST' && pathname === '/api/command') {
        const body = await readJsonBody(req);
        const proposal = parseNaturalCommand(body.command || '');
        if (!proposal) {
          sendJson(res, 200, {
            matched: false,
            message: 'No se encontró una acción autorizada para esa instrucción.'
          });
          return;
        }
        sendJson(res, 200, { matched: true, proposal });
        return;
      }

      if (req.method === 'POST' && pathname === '/api/tools/execute') {
        const body = await readJsonBody(req);
        const result = executeTool({
          toolId: String(body.toolId || ''),
          args: body.args && typeof body.args === 'object' ? body.args : {},
          confirmed: body.confirmed === true
        });
        sendJson(res, 200, result);
        return;
      }

      if (pathname.startsWith('/api/sessions/')) {
        const rawId = pathname.slice('/api/sessions/'.length).trim();
        if (!/^[a-zA-Z0-9_-]{4,64}$/.test(rawId)) {
          sendJson(res, 400, { error: 'Identificador de sesión inválido.' });
          return;
        }
        if (req.method === 'GET') {
          sendJson(res, 200, { sessionId: rawId, messages: sessions.getHistory(rawId) });
          return;
        }
        if (req.method === 'DELETE') {
          sessions.clear(rawId);
          sendJson(res, 200, { sessionId: rawId, cleared: true });
          return;
        }
      }

      sendJson(res, 404, { error: 'Ruta no encontrada.' });
    } catch (err) {
      if (err.message === 'PAYLOAD_TOO_LARGE') {
        sendJson(res, 413, { error: 'El cuerpo de la petición excede el límite permitido (64 KB).' });
      } else if (err.message === 'INVALID_JSON') {
        sendJson(res, 400, { error: 'JSON inválido.' });
      } else if (err.message && /no autorizada|no permitido|no válido/i.test(err.message)) {
        sendJson(res, 403, { error: err.message });
      } else {
        sendJson(res, 502, { error: err.message || 'Error interno en NEXUS AI Core.' });
      }
    }
  });

  return server;
}

if (require.main === module) {
  const host = process.env.NEXUS_AI_HOST || '127.0.0.1';
  const port = Number(process.env.NEXUS_AI_PORT || 8790);
  const server = createAiServer({ env: process.env });
  server.listen(port, host, () => {
    const status = getPublicProviderStatus(createProviderConfig(process.env));
    console.log(`NEXUS AI Core escuchando en http://${host}:${port} — ${status.notice}`);
  });
}

module.exports = { createAiServer };
