'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createAiServer } = require('../src/server');
const {
  createProviderConfig,
  validateExternalHttpsUrl,
  validateOllamaUrl
} = require('../src/providers/adapters');
const { executeTool, parseNaturalCommand } = require('../src/tools');

async function startTempServer(options = {}) {
  const server = createAiServer(options);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  return {
    baseUrl: `http://127.0.0.1:${port}`,
    close: () => new Promise((resolve) => server.close(resolve))
  };
}

test('default config uses honest local rules without exposing credentials', () => {
  const cfg = createProviderConfig({});
  assert.equal(cfg.provider, 'local');
  assert.equal(cfg.configured, false);
  assert.equal(cfg.isGenerativeAi, false);
});

test('provider URL validation blocks HTTP and private hosts for external adapters', () => {
  assert.throws(() => validateExternalHttpsUrl('http://api.openai.com/v1'));
  assert.throws(() => validateExternalHttpsUrl('https://127.0.0.1/v1'));
  assert.throws(() => validateExternalHttpsUrl('https://192.168.1.10/v1'));
  assert.ok(validateExternalHttpsUrl('https://api.openai.com/v1'));
  assert.ok(validateOllamaUrl('http://127.0.0.1:11434'));
  assert.throws(() => validateOllamaUrl('http://example.com:11434'));
});

test('authorized tools require confirmation for mutating actions and reject unknown tools', () => {
  const proposal = parseNaturalCommand('Activar modo oscuro');
  assert.equal(proposal.toolId, 'toggle_theme');
  assert.equal(proposal.requiresConfirmation, true);

  const pending = executeTool({ toolId: 'toggle_theme', args: { themeMode: 'DARK' }, confirmed: false });
  assert.equal(pending.status, 'confirmation_required');

  const applied = executeTool({ toolId: 'toggle_theme', args: { themeMode: 'DARK' }, confirmed: true });
  assert.equal(applied.status, 'ok');
  assert.equal(applied.action.themeMode, 'DARK');

  assert.throws(() => executeTool({ toolId: 'run_shell', args: { cmd: 'whoami' }, confirmed: true }));
});

test('HTTP API supports health, local chat, optional session memory, and bearer auth', async () => {
  const srv = await startTempServer({
    env: {
      NEXUS_AI_PROVIDER: 'local',
      NEXUS_AI_ACCESS_TOKEN: 'unit-test-token-123'
    }
  });
  try {
    const health = await fetch(`${srv.baseUrl}/health`).then((r) => r.json());
    assert.equal(health.ok, true);
    assert.equal(health.status.hasOwnTrainedModel, false);

    const unauthorized = await fetch(`${srv.baseUrl}/api/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: 'hola' })
    });
    assert.equal(unauthorized.status, 401);

    const chatRes = await fetch(`${srv.baseUrl}/api/chat`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer unit-test-token-123'
      },
      body: JSON.stringify({ sessionId: 'sess_test_1', message: '¿Cómo actualizo el launcher?' })
    });
    assert.equal(chatRes.status, 200);
    const data = await chatRes.json();
    assert.equal(data.provider, 'local');
    assert.equal(data.isGenerativeAi, false);
    assert.ok(data.reply.includes('GitHub Releases'));
    assert.equal(data.suggestedAction.toolId, 'navigate_screen');

    const hist = await fetch(`${srv.baseUrl}/api/sessions/sess_test_1`, {
      headers: { Authorization: 'Bearer unit-test-token-123' }
    }).then((r) => r.json());
    assert.equal(hist.messages.length, 2);

    const del = await fetch(`${srv.baseUrl}/api/sessions/sess_test_1`, {
      method: 'DELETE',
      headers: { Authorization: 'Bearer unit-test-token-123' }
    }).then((r) => r.json());
    assert.equal(del.cleared, true);
  } finally {
    await srv.close();
  }
});

test('mocked external Gemini adapter works via server proxy without exposing API keys', async () => {
  const srv = await startTempServer({
    env: {
      NEXUS_AI_PROVIDER: 'gemini',
      GEMINI_API_KEY: 'fake-server-only-key',
      NEXUS_AI_MODEL: 'gemini-2.5-flash'
    },
    customFetch: async (_url, init) => {
      assert.equal(init.headers['x-goog-api-key'], 'fake-server-only-key');
      return {
        ok: true,
        json: async () => ({
          candidates: [{ content: { parts: [{ text: 'Respuesta simulada desde adaptador Gemini.' }] } }]
        })
      };
    }
  });
  try {
    const cfg = await fetch(`${srv.baseUrl}/api/config`).then((r) => r.json());
    assert.equal(cfg.configured, true);
    assert.equal(cfg.provider, 'gemini');
    assert.equal(JSON.stringify(cfg).includes('fake-server-only-key'), false);

    const res = await fetch(`${srv.baseUrl}/api/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: 'Resume qué es NEXUS' })
    }).then((r) => r.json());
    assert.equal(res.isGenerativeAi, true);
    assert.ok(res.reply.includes('adaptador Gemini'));
  } finally {
    await srv.close();
  }
});
