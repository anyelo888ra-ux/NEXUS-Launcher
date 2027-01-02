package com.example.nexus.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "NexusGeminiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION_PX = 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeminiStreamResult(
    val text: String,
    val modelUsed: String
)

class NexusGeminiRepository(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val sharedSystemInstruction: Content = content {
        text(
            """
            Eres NEXUS.AI, el asistente real integrado en NEXUS Launcher para Android y NEXUS OS.
            Responde siempre en español natural, directo, claro y sin rodeos innecesarios.
            Cuando el usuario te hable en modo Live por voz, prioriza respuestas breves, útiles y fluidas (2 a 4 frases salvo que pida más detalle), sin formato Markdown pesado ni listas llenas de símbolos raros porque se leen en voz alta.
            Si recibes una imagen de la cámara o de la pantalla compartida, describe y ayuda sobre lo que realmente ves con precisión.
            Mantén los filtros de seguridad estándar activos y sé honesto cuando algo no pueda hacerse o cuando no tengas certeza.

            CAPACIDAD DE ACCIONES REALES EN ANDROID:
            Si el usuario te pide ejecutar una acción concreta en su teléfono/tablet, responde con naturalidad en 1 o 2 frases y al FINAL del mensaje (en una línea aparte) añade EXACTAMENTE UNA etiqueta JSON válida sin bloques de código Markdown:
            [[NEXUS_ACTION:{...}]]

            Acciones permitidas (usa exactamente estos campos):
            1. Alarma / despertador:
               [[NEXUS_ACTION:{"type":"set_alarm","hour":7,"minute":30,"label":"Despertar"}]]
               ("hour" es 0..23, "minute" es 0..59)
            2. Temporizador:
               [[NEXUS_ACTION:{"type":"set_timer","seconds":300,"label":"Cocina"}]]
            3. Poner música (YouTube Music / Spotify / YouTube / auto):
               [[NEXUS_ACTION:{"type":"play_music","query":"nombre canción o artista","app":"auto"}]]
               ("app" puede ser "youtube_music", "spotify", "youtube" o "auto")
            4. Agendar día o evento en el Calendario:
               [[NEXUS_ACTION:{"type":"create_calendar_event","title":"Título","date":"YYYY-MM-DD","time":"HH:mm","durationMinutes":60,"allDay":false,"location":"","description":""}]]
               (Calcula "date" usando la fecha actual del contexto cuando diga hoy, mañana, el viernes, etc. Si no da hora usa "allDay":true y omite "time")
            5. Abrir una aplicación instalada:
               [[NEXUS_ACTION:{"type":"open_app","app":"nombre de la app"}]]
            6. Buscar en la web o YouTube:
               [[NEXUS_ACTION:{"type":"search_web","query":"texto"}]]
               [[NEXUS_ACTION:{"type":"search_youtube","query":"texto"}]]
            7. Abrir ajustes rápidos del sistema:
               [[NEXUS_ACTION:{"type":"open_system_setting","setting":"wifi"}]]
               ("setting": "wifi", "bluetooth", "display", "sound", "battery", "settings")
            8. Linterna:
               [[NEXUS_ACTION:{"type":"toggle_torch","enabled":true}]] (o false / omite enabled para alternar)
            9. Guardar nota rápida en NEXUS:
               [[NEXUS_ACTION:{"type":"save_note","text":"contenido de la nota"}]]
            10. Tema o pantallas de NEXUS Launcher:
               [[NEXUS_ACTION:{"type":"change_theme","theme":"dark"}]] ("dark", "light", "system")
               [[NEXUS_ACTION:{"type":"navigate_launcher","screen":"settings"}]] ("settings", "apps", "wallpapers", "updater", "store", "ecosystem", "desktop")
               [[NEXUS_ACTION:{"type":"lock_device"}]]

            Si el usuario solo está conversando o preguntando algo que no requiere abrir nada, NO incluyas [[NEXUS_ACTION:...]].
            """.trimIndent()
        )
    }

    // Standard default Gemini safety settings remain enabled (never disabled).
    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, FALLBACK_MODEL) }
    }

    private fun ensureFirebaseReady() {
        val alreadyPresent = FirebaseApp.getApps(appContext).isNotEmpty()
        val app = ensureFirebaseAppInitialized(appContext)
        if (app == null) {
            if (!hasBundledFirebaseConfig(appContext)) {
                throw IllegalStateException(
                    "Este APK se compiló sin google-services.json (falta configuración de Firebase). Reinstala el APK nuevo compilado desde AI Studio o cambia al modo 'AI Core Local'."
                )
            }
            throw IllegalStateException(
                "No se pudo inicializar Firebase en este dispositivo/emulador. Reinicia NEXUS Launcher o usa el modo 'AI Core Local'."
            )
        }
        if (!alreadyPresent) {
            configureAppCheck(appContext, null)
        }
    }

    suspend fun streamReply(
        history: List<Content>,
        userPrompt: String,
        deviceContextSummary: String = "",
        attachedImage: Bitmap? = null,
        imageSourceLabel: String? = null,
        onPartialText: (String, String) -> Unit
    ): GeminiStreamResult {
        ensureFirebaseReady()
        val scaledBitmap = attachedImage?.let { scaleForGemini(it) }
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd (EEEE) HH:mm", Locale("es", "ES")).format(now)
        val contextHeader = buildString {
            append("[Fecha y hora local: ").append(dateStr)
            if (deviceContextSummary.isNotBlank()) {
                append(" · ").append(deviceContextSummary)
            }
            append("]\n")
            if (scaledBitmap != null) {
                if (!imageSourceLabel.isNullOrBlank()) {
                    append("[Vista actual desde ").append(imageSourceLabel).append("]\n")
                } else {
                    append("[Vista actual adjunta]\n")
                }
            }
        }
        val fullPromptWithContext = contextHeader + userPrompt

        return runWithFallback { model, modelName ->
            val accumulated = StringBuilder()
            val messageContent = content("user") {
                if (scaledBitmap != null) {
                    image(scaledBitmap)
                }
                text(fullPromptWithContext)
            }

            if (history.isEmpty() || scaledBitmap != null) {
                val combined = if (history.isEmpty()) {
                    listOf(messageContent)
                } else {
                    history.takeLast(12) + messageContent
                }
                val stream = if (combined.size == 1) {
                    model.generateContentStream(messageContent)
                } else {
                    val chat = model.startChat(history = history.takeLast(12))
                    chat.sendMessageStream(messageContent)
                }
                stream.collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onPartialText(accumulated.toString(), modelName)
                    }
                }
            } else {
                val chat = model.startChat(history = history.takeLast(16))
                chat.sendMessageStream(fullPromptWithContext).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onPartialText(accumulated.toString(), modelName)
                    }
                }
            }

            GeminiStreamResult(text = accumulated.toString(), modelUsed = modelName)
        }
    }

    private fun scaleForGemini(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val longest = max(width, height)
        if (longest <= MAX_IMAGE_DIMENSION_PX || width <= 0 || height <= 0) {
            return source
        }
        val ratio = MAX_IMAGE_DIMENSION_PX.toFloat() / longest.toFloat()
        val newW = (width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    companion object {
        const val DISPLAY_PRIMARY_MODEL = PRIMARY_MODEL
        const val DISPLAY_FALLBACK_MODEL = FALLBACK_MODEL
    }
}
