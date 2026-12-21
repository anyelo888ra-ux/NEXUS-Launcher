'use strict';

const AUTHORIZED_TOOLS = Object.freeze({
  search_settings: {
    id: 'search_settings',
    title: 'Buscar configuraciones de NEXUS',
    mutatesSystem: false,
    requiresConfirmation: false,
    description: 'Localiza categorías y ajustes relevantes en NEXUS Settings.'
  },
  explain_setting: {
    id: 'explain_setting',
    title: 'Explicar configuración',
    mutatesSystem: false,
    requiresConfirmation: false,
    description: 'Explica para qué sirve una opción sin modificarla.'
  },
  device_diagnostics: {
    id: 'device_diagnostics',
    title: 'Leer diagnóstico del dispositivo',
    mutatesSystem: false,
    requiresConfirmation: false,
    description: 'Consulta resumen de RAM, batería, almacenamiento o red proporcionado con permiso.'
  },
  error_advisor: {
    id: 'error_advisor',
    title: 'Asesor de errores',
    mutatesSystem: false,
    requiresConfirmation: false,
    description: 'Sugiere pasos seguros para resolver fallos comunes.'
  },
  navigate_screen: {
    id: 'navigate_screen',
    title: 'Abrir pantalla permitida de NEXUS',
    mutatesSystem: true,
    requiresConfirmation: true,
    description: 'Propone navegar a una pantalla del ecosistema (Ajustes, Apps, Fondos, Actualizador, Ecosistema).'
  },
  toggle_theme: {
    id: 'toggle_theme',
    title: 'Cambiar tema visual',
    mutatesSystem: true,
    requiresConfirmation: true,
    description: 'Propone cambiar el tema entre Oscuro, Claro o Sistema tras confirmación.'
  }
});

const ALLOWED_SCREENS = new Set([
  'HOME',
  'SETTINGS',
  'APPS_MANAGER',
  'WALLPAPER_MANAGER',
  'UPDATE_CENTER',
  'DESKTOP_MODE_INFO',
  'ECOSYSTEM',
  'AI_ASSISTANT'
]);

const SETTINGS_INDEX = [
  { key: 'themeMode', category: 'Personalización', label: 'Tema visual (Oscuro / Claro / Sistema)' },
  { key: 'accentPreset', category: 'Personalización', label: 'Color de acento (8 presets)' },
  { key: 'iconPackStyle', category: 'Personalización', label: 'Pack de iconos (Sistema, Mono, Neón, Cristal)' },
  { key: 'animationSpeed', category: 'Pantalla', label: 'Velocidad de animaciones' },
  { key: 'phoneColumns', category: 'Pantalla', label: 'Columnas del escritorio en teléfono' },
  { key: 'tabletColumns', category: 'Pantalla', label: 'Columnas del escritorio en tablet' },
  { key: 'lightweightMode', category: 'Rendimiento', label: 'Modo ligero para dispositivos modestos' },
  { key: 'updateChannel', category: 'Actualizaciones', label: 'Canal de actualizaciones (Stable / Beta / Development)' },
  { key: 'browserHttpsOnly', category: 'Seguridad', label: 'Modo HTTPS únicamente en navegador' },
  { key: 'nexusSearchBaseUrl', category: 'Integraciones', label: 'URL del backend NEXUS Search' },
  { key: 'nexusAiBaseUrl', category: 'Integraciones', label: 'URL del backend NEXUS AI Core' }
];

function listTools() {
  return Object.values(AUTHORIZED_TOOLS);
}

function parseNaturalCommand(rawText) {
  const text = String(rawText || '').trim().toLowerCase();
  if (!text) return null;

  if (/(modo|tema)\s+(oscuro|dark)/.test(text)) {
    return {
      toolId: 'toggle_theme',
      args: { themeMode: 'DARK' },
      requiresConfirmation: true,
      summary: 'Cambiar el tema visual a Oscuro.'
    };
  }
  if (/(modo|tema)\s+(claro|light)/.test(text)) {
    return {
      toolId: 'toggle_theme',
      args: { themeMode: 'LIGHT' },
      requiresConfirmation: true,
      summary: 'Cambiar el tema visual a Claro.'
    };
  }
  if (/actualiz|update/.test(text)) {
    return {
      toolId: 'navigate_screen',
      args: { screen: 'UPDATE_CENTER' },
      requiresConfirmation: true,
      summary: 'Abrir el Centro de Actualizaciones.'
    };
  }
  if (/fondo|wallpaper/.test(text)) {
    return {
      toolId: 'navigate_screen',
      args: { screen: 'WALLPAPER_MANAGER' },
      requiresConfirmation: true,
      summary: 'Abrir Wallpaper Manager.'
    };
  }
  if (/ajuste|configur|setting/.test(text)) {
    return {
      toolId: 'navigate_screen',
      args: { screen: 'SETTINGS' },
      requiresConfirmation: true,
      summary: 'Abrir NEXUS Settings.'
    };
  }
  if (/app|instal/.test(text)) {
    return {
      toolId: 'navigate_screen',
      args: { screen: 'APPS_MANAGER' },
      requiresConfirmation: true,
      summary: 'Abrir NEXUS Apps.'
    };
  }
  if (/error|fallo|lento|crash|bug|no carga/.test(text)) {
    return {
      toolId: 'error_advisor',
      args: { symptom: text.slice(0, 200) },
      requiresConfirmation: false,
      summary: 'Analizar el problema y proponer soluciones seguras.'
    };
  }
  return null;
}

function executeTool({ toolId, args = {}, confirmed = false }) {
  const tool = AUTHORIZED_TOOLS[toolId];
  if (!tool) {
    throw new Error('Herramienta no autorizada. No se permiten comandos arbitrarios.');
  }
  if (tool.requiresConfirmation && confirmed !== true) {
    return {
      status: 'confirmation_required',
      toolId: tool.id,
      summary: tool.description,
      args
    };
  }

  if (toolId === 'search_settings') {
    const q = String(args.query || '').trim().toLowerCase();
    const matches = SETTINGS_INDEX.filter(
      (s) => !q || s.key.toLowerCase().includes(q) || s.category.toLowerCase().includes(q) || s.label.toLowerCase().includes(q)
    );
    return { status: 'ok', toolId, matches };
  }

  if (toolId === 'explain_setting') {
    const q = String(args.key || '').trim().toLowerCase();
    const found = SETTINGS_INDEX.find((s) => s.key.toLowerCase() === q || s.label.toLowerCase().includes(q));
    return {
      status: 'ok',
      toolId,
      explanation: found
        ? `${found.label} se encuentra en ${found.category}.`
        : 'No se encontró esa configuración exacta en el catálogo de NEXUS.'
    };
  }

  if (toolId === 'device_diagnostics') {
    return {
      status: 'ok',
      toolId,
      diagnostics: args.snapshot && typeof args.snapshot === 'object' ? args.snapshot : { note: 'Envía una instantánea autorizada desde el cliente.' }
    };
  }

  if (toolId === 'error_advisor') {
    const s = String(args.symptom || '').toLowerCase();
    const tips = [];
    if (s.includes('lento') || s.includes('ram')) tips.push('Activa Modo ligero y reduce la velocidad de animaciones en NEXUS Settings.');
    if (s.includes('red') || s.includes('http') || s.includes('no carga')) tips.push('Verifica la URL del backend en Integraciones y si HTTPS estricto bloquea un servidor local HTTP.');
    if (s.includes('apk') || s.includes('instal')) tips.push('Confirma que el SHA-256 coincida y que Android autorice instalar apps desde NEXUS.');
    if (s.includes('vm') || s.includes('qemu')) tips.push('Comprueba VT-x/AMD-V en BIOS y que QEMU esté en el PATH de Windows.');
    if (tips.length === 0) tips.push('Revisa el registro de errores, comprueba conectividad y reinicia el componente afectado.');
    return { status: 'ok', toolId, recommendations: tips };
  }

  if (toolId === 'navigate_screen') {
    const screen = String(args.screen || '').toUpperCase();
    if (!ALLOWED_SCREENS.has(screen)) {
      throw new Error('Destino de pantalla no permitido.');
    }
    return { status: 'ok', toolId, action: { type: 'navigate', screen } };
  }

  if (toolId === 'toggle_theme') {
    const themeMode = String(args.themeMode || '').toUpperCase();
    if (!['DARK', 'LIGHT', 'SYSTEM'].includes(themeMode)) {
      throw new Error('Valor de tema no válido.');
    }
    return { status: 'ok', toolId, action: { type: 'set_theme', themeMode } };
  }

  throw new Error('Operación no implementada.');
}

module.exports = {
  AUTHORIZED_TOOLS,
  SETTINGS_INDEX,
  listTools,
  parseNaturalCommand,
  executeTool
};
