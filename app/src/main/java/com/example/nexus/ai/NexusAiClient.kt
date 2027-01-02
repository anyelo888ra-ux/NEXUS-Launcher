package com.example.nexus.ai

import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiServerStatus(
    val online: Boolean,
    val provider: String,
    val model: String,
    val isGenerativeAi: Boolean,
    val notice: String
)

data class AiProposedAction(
    val label: String,
    val description: String,
    val targetScreen: AppScreen? = null,
    val themeMode: ThemeMode? = null
)

data class AiChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val badge: String,
    val proposedAction: AiProposedAction? = null,
    val deviceAction: NexusDeviceAction? = null,
    val actionStatus: String? = null
)

object NexusAiClient {

    data class SettingGuide(val category: String, val name: String, val summary: String)

    val settingsCatalog: List<SettingGuide> = listOf(
        SettingGuide("Personalización", "Tema y acentos", "Alterna entre modo Oscuro, Claro o Sistema, 8 colores de acento y 4 packs de iconos."),
        SettingGuide("Pantalla", "Cuadrícula y animaciones", "Ajusta columnas para teléfono y tablet, tamaño de iconos y velocidad de animaciones."),
        SettingGuide("Aplicaciones", "Cajón y categorías", "Configura el orden del cajón, favoritas, ocultas y acceso a NEXUS Apps."),
        SettingGuide("Rendimiento", "Modo ligero", "Reduce animaciones y uso de memoria de iconos en dispositivos modestos."),
        SettingGuide("Almacenamiento", "Copia JSON (SAF)", "Exporta e importa tus preferencias en JSON sin permisos amplios de almacenamiento."),
        SettingGuide("Seguridad", "HTTPS estricto", "Bloquea enlaces inseguros en el navegador integrado y valida hashes SHA-256."),
        SettingGuide("Actualizaciones", "Canales Stable / Beta / Dev", "Elige el canal de GitHub Releases y cancela descargas en curso si lo necesitas."),
        SettingGuide("Integraciones", "Search, Desktop y AI Core", "Configura las URLs de tus servidores locales sin guardar claves API en el teléfono.")
    )

    fun parseLocalAction(rawInput: String): AiProposedAction? {
        val text = rawInput.trim().lowercase()
        return when {
            Regex("(modo|tema)\\s+(oscuro|dark)").containsMatchIn(text) ->
                AiProposedAction("Cambiar a tema Oscuro", "Modificar el tema visual global de NEXUS Launcher.", themeMode = ThemeMode.DARK)
            Regex("(modo|tema)\\s+(claro|light)").containsMatchIn(text) ->
                AiProposedAction("Cambiar a tema Claro", "Modificar el tema visual global de NEXUS Launcher.", themeMode = ThemeMode.LIGHT)
            text.contains("actualiz") || text.contains("update") ->
                AiProposedAction("Abrir Actualizador", "Ir a NEXUS Update Center (GitHub Releases).", targetScreen = AppScreen.UPDATE_CENTER)
            text.contains("fondo") || text.contains("wallpaper") ->
                AiProposedAction("Abrir Fondos", "Ir a Wallpaper Manager.", targetScreen = AppScreen.WALLPAPER_MANAGER)
            text.contains("ajuste") || text.contains("configur") || text.contains("setting") ->
                AiProposedAction("Abrir NEXUS Settings", "Ir al centro de configuración de 12 categorías.", targetScreen = AppScreen.SETTINGS)
            text.contains("store") || text.contains("tienda") ->
                AiProposedAction("Abrir NEXUS Store", "Ir al catálogo curado de apps y verificador APK SHA-256.", targetScreen = AppScreen.NEXUS_STORE)
            text.contains("app") || text.contains("instal") ->
                AiProposedAction("Abrir NEXUS Apps", "Ir al gestor de aplicaciones e instalador APK.", targetScreen = AppScreen.APPS_MANAGER)
            text.contains("ecosistema") || text.contains("browser") || text.contains("search") ->
                AiProposedAction("Abrir NEXUS Ecosystem", "Ir a la vista unificada de Ecosistema, Search y Browser.", targetScreen = AppScreen.ECOSYSTEM)
            else -> null
        }
    }

    fun buildLocalReply(rawInput: String, settings: LauncherSettings): AiChatMessage {
        val text = rawInput.trim().lowercase()
        val action = parseLocalAction(text)
        val body = when {
            text.contains("error") || text.contains("fallo") || text.contains("lento") ->
                "Recomendaciones seguras: activa Modo ligero si hay poca RAM, verifica las URLs del servidor en Integraciones y revisa el hash SHA-256 antes de instalar APKs."
            text.contains("backup") || text.contains("copia") || text.contains("respaldo") ->
                "Puedes exportar o restaurar tus preferencias en JSON desde NEXUS Settings -> Almacenamiento usando el selector oficial de Android."
            text.contains("ia") || text.contains("ai") || text.contains("proveedor") ->
                "No existe un modelo propio entrenado ni claves API en esta app. Configura la URL de tu servidor NEXUS AI Core en Integraciones para usar Gemini, OpenAI compatible u Ollama desde el backend."
            else -> {
                val match = settingsCatalog.firstOrNull {
                    it.category.lowercase().contains(text.take(6)) ||
                        it.name.lowercase().split(" ").any { w -> w.length > 3 && text.contains(w) }
                }
                if (match != null) {
                    "${match.category} · ${match.name}: ${match.summary}"
                } else {
                    "Asistente local sin conexión (no es un modelo generativo). Puedo explicar ajustes, diagnosticar errores comunes o proponer acciones permitidas con confirmación (por ejemplo: \"abrir actualizaciones\" o \"cambiar a tema claro\"). Canal actual: ${settings.updateChannel.label}."
                }
            }
        }
        return AiChatMessage(
            id = System.nanoTime(),
            fromUser = false,
            text = body,
            badge = "Asistente local · reglas",
            proposedAction = action
        )
    }

    suspend fun fetchStatus(baseUrl: String): AiServerStatus = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            return@withContext AiServerStatus(
                online = false,
                provider = "local",
                model = "nexus-local-rules-v2",
                isGenerativeAi = false,
                notice = "URL inválida. Usa http:// o https://."
            )
        }
        runCatching {
            val conn = (URL("$clean/api/config").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3500
                requestMethod = "GET"
            }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                AiServerStatus(
                    online = true,
                    provider = json.optString("provider", "local"),
                    model = json.optString("model", "nexus-local-rules-v2"),
                    isGenerativeAi = json.optBoolean("isGenerativeAi", false),
                    notice = json.optString("notice", "Conectado con NEXUS AI Core.")
                )
            } else {
                AiServerStatus(
                    online = false,
                    provider = "local",
                    model = "nexus-local-rules-v2",
                    isGenerativeAi = false,
                    notice = "Servidor respondió HTTP ${conn.responseCode}. Se usa el asistente local."
                )
            }
        }.getOrElse {
            AiServerStatus(
                online = false,
                provider = "local",
                model = "nexus-local-rules-v2",
                isGenerativeAi = false,
                notice = "Servidor NEXUS AI Core no accesible. Funciones locales disponibles sin IA externa."
            )
        }
    }

    suspend fun sendMessage(
        settings: LauncherSettings,
        message: String,
        sessionId: String
    ): AiChatMessage = withContext(Dispatchers.IO) {
        val cleanUrl = settings.nexusAiBaseUrl.trim().trimEnd('/')
        if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
            val remote = runCatching {
                val conn = (URL("$cleanUrl/api/chat").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 10000
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val payload = JSONObject()
                    .put("sessionId", sessionId)
                    .put("message", message)
                    .put("saveHistory", settings.aiSaveHistory)
                    .put("context", JSONObject().put("client", "nexus-launcher-android"))
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val provider = json.optString("provider", "local")
                    val generative = json.optBoolean("isGenerativeAi", false)
                    val localAction = parseLocalAction(message)
                    AiChatMessage(
                        id = System.nanoTime(),
                        fromUser = false,
                        text = json.optString("reply"),
                        badge = if (generative) "AI Core · $provider" else "AI Core · local",
                        proposedAction = localAction
                    )
                } else {
                    null
                }
            }.getOrNull()
            if (remote != null) return@withContext remote
        }
        buildLocalReply(message, settings)
    }
}
