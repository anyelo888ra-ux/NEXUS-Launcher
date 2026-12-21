# NEXUS AI Core — Arquitectura e integración

**NEXUS AI Core** (`ai-core/`) es el backend compartido de inteligencia artificial para **NEXUS Launcher**, **NEXUS Desktop**, **NEXUS Browser** y el futuro **NEXUS OS**.

## Principios

- **Sin claves en clientes ni en la web estática**: `GEMINI_API_KEY`, `OPENAI_API_KEY` y el token opcional `NEXUS_AI_ACCESS_TOKEN` viven exclusivamente en variables de entorno del servidor (`ai-core/.env.example`).
- **Transparencia**: no existe todavía un modelo propio entrenado. Cuando no hay proveedor externo configurado, el servicio responde mediante reglas locales deterministas (`isGenerativeAi: false`).
- **Herramientas autorizadas con confirmación**: las acciones que navegan pantallas o cambian el tema requieren confirmación explícita (`confirmed: true`). No existe ejecución de comandos arbitrarios ni privilegiados.

## Adaptadores disponibles

- `local` (activo por defecto, sin red ni claves).
- `gemini` (usa `GEMINI_API_KEY` en servidor).
- `openai_compatible` (requiere HTTPS y bloquea IPs privadas/loopback).
- `ollama` (permite `http://127.0.0.1:11434` en local o HTTPS en remoto).

## Ejecución local

```bash
cd ai-core
cp .env.example .env
# Define NEXUS_AI_PROVIDER y la clave en tu entorno seguro del servidor
node src/server.js
```

## Pruebas

```bash
node --test ai-core/tests/ai-core.test.js
```
