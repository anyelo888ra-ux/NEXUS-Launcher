'use strict';

const ALLOWED_LOCAL_OLLAMA_HOSTS = new Set(['127.0.0.1', 'localhost', '::1']);
const PRIVATE_IP_PATTERNS = [
  /^10\./,
  /^127\./,
  /^169\.254\./,
  /^172\.(1[6-9]|2\d|3[0-1])\./,
  /^192\.168\./,
  /^0\./,
  /^fc00:/i,
  /^fe80:/i,
  /^::1$/i
];

function isPrivateOrLoopbackHost(hostname) {
  const h = String(hostname || '').toLowerCase();
  if (!h || h === 'localhost' || h === 'metadata.google.internal') return true;
  return PRIVATE_IP_PATTERNS.some((re) => re.test(h));
}

function validateExternalHttpsUrl(rawUrl) {
  const parsed = new URL(rawUrl);
  if (parsed.protocol !== 'https:') {
    throw new Error('La URL del proveedor externo debe utilizar HTTPS.');
  }
  if (isPrivateOrLoopbackHost(parsed.hostname)) {
    throw new Error('No se permiten direcciones privadas o loopback para proveedores externos.');
  }
  return parsed;
}

function validateOllamaUrl(rawUrl) {
  const parsed = new URL(rawUrl);
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('OLLAMA_BASE_URL debe usar http:// o https://.');
  }
  if (parsed.protocol === 'http:' && !ALLOWED_LOCAL_OLLAMA_HOSTS.has(parsed.hostname.toLowerCase())) {
    throw new Error('Ollama remoto debe usar HTTPS.');
  }
  return parsed;
}

const LOCAL_KNOWLEDGE = [
  {
    keywords: ['launcher', 'predeterminado', 'inicio', 'home'],
    topic: 'Launcher predeterminado',
    answer: 'Abre NEXUS Settings -> Pantalla / Sistema -> "Establecer como launcher predeterminado" y elige NEXUS Launcher en el diálogo oficial de Android.'
  },
  {
    keywords: ['tema', 'oscuro', 'claro', 'acento', 'color', 'icono', 'icon'],
    topic: 'Personalización visual',
    answer: 'En NEXUS Settings -> Personalización puedes alternar entre tema Oscuro/Claro/Sistema, 8 colores de acento, formas de iconos y 4 packs visuales (Sistema, Monocromo, Contorno neón, Cristal oscuro).'
  },
  {
    keywords: ['actualiz', 'update', 'beta', 'stable', 'development', 'sha'],
    topic: 'Actualizaciones multicanal',
    answer: 'El centro de actualizaciones consulta GitHub Releases según el canal elegido (Stable, Beta o Development), permite cancelar descargas y verifica el SHA-256 antes de abrir el instalador oficial.'
  },
  {
    keywords: ['backup', 'copia', 'respaldo', 'json', 'restaurar', 'exportar'],
    topic: 'Copia de seguridad JSON',
    answer: 'Ve a NEXUS Settings -> Almacenamiento o Opciones avanzadas para exportar o restaurar tus preferencias en JSON usando el selector oficial de Android (sin permisos amplios de almacenamiento).'
  },
  {
    keywords: ['desktop', 'windows', 'vm', 'qemu', 'virtual', 'iso', 'android 9', 'android 10', 'android 11'],
    topic: 'NEXUS Desktop y Android virtual',
    answer: 'NEXUS Desktop gestiona máquinas virtuales Android reales con QEMU usando únicamente imágenes verificadas de Android-x86 9.0-r2 (x86/x86_64) y Bliss OS 12/14 (solo x86_64).'
  },
  {
    keywords: ['browser', 'navegador', 'https', 'seguro', 'marcador'],
    topic: 'NEXUS Browser',
    answer: 'NEXUS Browser incluye pestañas, marcadores, historial y modo HTTPS únicamente. Bloquea esquemas inseguros como javascript: y file://.'
  },
  {
    keywords: ['search', 'buscador', 'fts5', 'robots', 'crawler'],
    topic: 'NEXUS Search',
    answer: 'NEXUS Search usa SQLite FTS5, cola de URLs y respeto a robots.txt. No afirma indexar toda Internet y etiqueta explícitamente resultados de fuentes externas de respaldo.'
  },
  {
    keywords: ['ia', 'ai', 'proveedor', 'modelo', 'api key', 'clave'],
    topic: 'Configuración de NEXUS AI Core',
    answer: 'No hay ningún modelo propio entrenado ni claves guardadas en el cliente. Configura GEMINI_API_KEY, OPENAI_API_KEY u OLLAMA_BASE_URL en el servidor ai-core para habilitar respuestas generativas.'
  }
];

function buildLocalAnswer(message, context) {
  const text = String(message || '').toLowerCase();
  let matched = null;
  let bestScore = 0;
  for (const entry of LOCAL_KNOWLEDGE) {
    let score = 0;
    for (const k of entry.keywords) {
      if (text.includes(k)) {
        // Specific intents weigh slightly more than generic product name "launcher"
        score += k === 'launcher' ? 1 : 2;
      }
    }
    if (score > bestScore) {
      bestScore = score;
      matched = entry;
    }
  }
  if (matched) {
    return {
      text: `[Asistente local determinista · ${matched.topic}]\n${matched.answer}\n\nNota: no hay un proveedor generativo externo conectado en este servidor; esta respuesta proviene de la guía integrada de NEXUS.`,
      provider: 'local',
      model: 'nexus-local-rules-v2',
      isGenerativeAi: false
    };
  }
  const extra = context && typeof context.screen === 'string'
    ? ` Pantalla actual: ${context.screen}.`
    : '';
  return {
    text: `[Asistente local determinista]\nPuedo ayudarte sin conexión a explicar configuraciones, buscar ajustes, revisar el estado del dispositivo, diagnosticar errores o preparar acciones permitidas con confirmación.${extra}\n\nPara conversación generativa abierta, configura un proveedor (Gemini, OpenAI compatible u Ollama) en el servidor NEXUS AI Core.`,
    provider: 'local',
    model: 'nexus-local-rules-v2',
    isGenerativeAi: false
  };
}

function createProviderConfig(env = process.env) {
  const requested = String(env.NEXUS_AI_PROVIDER || 'local').trim().toLowerCase();
  const model = String(env.NEXUS_AI_MODEL || '').trim();
  const geminiKey = String(env.GEMINI_API_KEY || '').trim();
  const openaiKey = String(env.OPENAI_API_KEY || '').trim();
  const openaiBaseUrl = String(env.OPENAI_BASE_URL || 'https://api.openai.com/v1').trim();
  const ollamaBaseUrl = String(env.OLLAMA_BASE_URL || 'http://127.0.0.1:11434').trim();

  if (requested === 'gemini' && geminiKey) {
    return {
      provider: 'gemini',
      configured: true,
      isGenerativeAi: true,
      model: model || 'gemini-2.5-flash',
      apiKey: geminiKey
    };
  }
  if (requested === 'openai_compatible' && openaiKey) {
    const valid = validateExternalHttpsUrl(openaiBaseUrl);
    return {
      provider: 'openai_compatible',
      configured: true,
      isGenerativeAi: true,
      model: model || 'gpt-4o-mini',
      apiKey: openaiKey,
      baseUrl: valid.toString().replace(/\/+$/, '')
    };
  }
  if (requested === 'ollama' && ollamaBaseUrl) {
    const valid = validateOllamaUrl(ollamaBaseUrl);
    return {
      provider: 'ollama',
      configured: true,
      isGenerativeAi: true,
      model: model || 'llama3.2',
      baseUrl: valid.toString().replace(/\/+$/, '')
    };
  }

  return {
    provider: 'local',
    configured: false,
    requestedProvider: requested,
    isGenerativeAi: false,
    model: 'nexus-local-rules-v2',
    reason: requested === 'local'
      ? 'No hay proveedor de IA externo configurado; usando asistente local de reglas.'
      : `Faltan credenciales en servidor para el proveedor "${requested}". Se mantiene el asistente local.`
  };
}

function getPublicProviderStatus(config) {
  return {
    provider: config.provider,
    configured: Boolean(config.configured),
    isGenerativeAi: Boolean(config.isGenerativeAi),
    model: config.model,
    hasOwnTrainedModel: false,
    availableAdapters: ['local', 'gemini', 'openai_compatible', 'ollama'],
    notice: config.configured
      ? `Proveedor activo: ${config.provider} (${config.model}). Las claves permanecen en el servidor.`
      : (config.reason || 'Sin proveedor externo configurado. Funciones locales disponibles.')
  };
}

async function callGemini(config, messages, systemPrompt) {
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(config.model)}:generateContent`;
  const contents = messages.map((m) => ({
    role: m.role === 'assistant' ? 'model' : 'user',
    parts: [{ text: String(m.content || '').slice(0, 4000) }]
  }));
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-goog-api-key': config.apiKey
    },
    body: JSON.stringify({
      systemInstruction: systemPrompt ? { parts: [{ text: systemPrompt }] } : undefined,
      contents
    })
  });
  if (!res.ok) {
    throw new Error(`Error del proveedor Gemini (HTTP ${res.status}).`);
  }
  const data = await res.json();
  const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || '').join('\n').trim();
  if (!text) throw new Error('Gemini devolvió una respuesta vacía.');
  return { text, provider: 'gemini', model: config.model, isGenerativeAi: true };
}

async function callOpenAiCompatible(config, messages, systemPrompt) {
  const endpoint = `${config.baseUrl}/chat/completions`;
  const payloadMessages = [];
  if (systemPrompt) payloadMessages.push({ role: 'system', content: systemPrompt });
  for (const m of messages) {
    payloadMessages.push({
      role: m.role === 'assistant' ? 'assistant' : 'user',
      content: String(m.content || '').slice(0, 4000)
    });
  }
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${config.apiKey}`
    },
    body: JSON.stringify({
      model: config.model,
      messages: payloadMessages,
      temperature: 0.4
    })
  });
  if (!res.ok) {
    throw new Error(`Error del proveedor compatible OpenAI (HTTP ${res.status}).`);
  }
  const data = await res.json();
  const text = data?.choices?.[0]?.message?.content?.trim();
  if (!text) throw new Error('El proveedor externo devolvió una respuesta vacía.');
  return { text, provider: 'openai_compatible', model: config.model, isGenerativeAi: true };
}

async function callOllama(config, messages, systemPrompt) {
  const endpoint = `${config.baseUrl}/api/chat`;
  const payloadMessages = [];
  if (systemPrompt) payloadMessages.push({ role: 'system', content: systemPrompt });
  for (const m of messages) {
    payloadMessages.push({
      role: m.role === 'assistant' ? 'assistant' : 'user',
      content: String(m.content || '').slice(0, 4000)
    });
  }
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      model: config.model,
      messages: payloadMessages,
      stream: false
    })
  });
  if (!res.ok) {
    throw new Error(`Error de Ollama (HTTP ${res.status}).`);
  }
  const data = await res.json();
  const text = data?.message?.content?.trim();
  if (!text) throw new Error('Ollama devolvió una respuesta vacía.');
  return { text, provider: 'ollama', model: config.model, isGenerativeAi: true };
}

const SYSTEM_PROMPT = [
  'Eres NEXUS AI, el asistente del ecosistema NEXUS (Launcher, Desktop, Browser, Search y futuro NEXUS OS).',
  'Responde en español claro, preciso y conciso.',
  'Nunca afirmes ser un modelo propio entrenado si no lo eres, ni ejecutes comandos privilegiados arbitrarios.',
  'Si una acción modifica configuraciones, pide confirmación explícita del usuario.'
].join(' ');

async function generateReply({ config, messages, context, customFetch }) {
  if (!config.configured || config.provider === 'local') {
    const lastUser = [...messages].reverse().find((m) => m.role === 'user')?.content || '';
    return buildLocalAnswer(lastUser, context);
  }
  const originalFetch = global.fetch;
  if (customFetch) global.fetch = customFetch;
  try {
    if (config.provider === 'gemini') return await callGemini(config, messages, SYSTEM_PROMPT);
    if (config.provider === 'openai_compatible') return await callOpenAiCompatible(config, messages, SYSTEM_PROMPT);
    if (config.provider === 'ollama') return await callOllama(config, messages, SYSTEM_PROMPT);
    return buildLocalAnswer(messages[messages.length - 1]?.content || '', context);
  } finally {
    if (customFetch) global.fetch = originalFetch;
  }
}

module.exports = {
  createProviderConfig,
  getPublicProviderStatus,
  generateReply,
  buildLocalAnswer,
  validateExternalHttpsUrl,
  validateOllamaUrl
};
