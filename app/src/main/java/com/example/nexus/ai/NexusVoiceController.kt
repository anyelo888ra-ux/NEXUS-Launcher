package com.example.nexus.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

private const val TAG = "NexusVoiceController"

private val WAKE_PHRASES = listOf(
    "hey nexus",
    "ey nexus",
    "oye nexus",
    "hei nexus",
    "ok nexus",
    "hola nexus",
    "ei nexus"
)

fun containsWakeWord(transcript: String): Boolean {
    val normalized = transcript.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9áéíóúñ\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return WAKE_PHRASES.any { phrase -> normalized.contains(phrase) }
}

fun stripWakeWord(transcript: String): String {
    var result = transcript.trim()
    for (phrase in WAKE_PHRASES) {
        val regex = Regex("(?i)\\b${Regex.escape(phrase)}\\b[,.:;!?\\s]*")
        if (regex.containsMatchIn(result)) {
            result = result.replaceFirst(regex, "").trim()
            break
        }
    }
    return result
}

class NexusVoiceController(
    context: Context,
    private val onRmsChanged: (Float) -> Unit = {},
    private val onPartialResult: (String) -> Unit = {},
    private val onFinalResult: (String) -> Unit = {},
    private val onWakeWordDetected: (String) -> Unit = {},
    private val onListeningStateChanged: (Boolean) -> Unit = {},
    private val onSpeakingStateChanged: (Boolean) -> Unit = {},
    private val onSpeechDone: () -> Unit = {},
    private val onError: (String) -> Unit = {}
) {
    private val rmsCallback = onRmsChanged
    private val errorCallback = onError
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isWakeWordMode = false
    private var isWakeWordArmed = false
    private var isListening = false
    private var isSpeaking = false
    private var destroyed = false
    private var speechRate = 1.05f

    val isRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val esMx = Locale("es", "MX")
                val esEs = Locale("es", "ES")
                val resMx = tts?.setLanguage(esMx) ?: TextToSpeech.LANG_NOT_SUPPORTED
                if (resMx == TextToSpeech.LANG_MISSING_DATA || resMx == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val resEs = tts?.setLanguage(esEs) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (resEs == TextToSpeech.LANG_MISSING_DATA || resEs == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.getDefault())
                    }
                }
                tts?.setSpeechRate(speechRate)
                tts?.setPitch(1.0f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = true
                            onSpeakingStateChanged(true)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = false
                            onSpeakingStateChanged(false)
                            onSpeechDone()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            isSpeaking = false
                            onSpeakingStateChanged(false)
                            onSpeechDone()
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            isSpeaking = false
                            onSpeakingStateChanged(false)
                            onSpeechDone()
                        }
                    }
                })
                ttsReady = true
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.75f, 1.5f)
        tts?.setSpeechRate(speechRate)
    }

    fun startSingleTurnListening() {
        mainHandler.post {
            if (destroyed) return@post
            if (!isRecognitionAvailable) {
                onError("Reconocimiento de voz no disponible en este dispositivo.")
                return@post
            }
            stopSpeaking()
            isWakeWordMode = false
            isWakeWordArmed = false
            startRecognizerInternal()
        }
    }

    fun startWakeWordLoop() {
        mainHandler.post {
            if (destroyed) return@post
            if (!isRecognitionAvailable) return@post
            if (isWakeWordArmed && isListening) return@post
            isWakeWordMode = true
            isWakeWordArmed = true
            if (!isSpeaking) {
                startRecognizerInternal()
            }
        }
    }

    fun stopWakeWordLoop() {
        mainHandler.post {
            isWakeWordArmed = false
            if (isWakeWordMode) {
                isWakeWordMode = false
                stopRecognizerInternal()
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            isWakeWordArmed = false
            isWakeWordMode = false
            stopRecognizerInternal()
        }
    }

    fun speak(rawText: String, flush: Boolean = true) {
        mainHandler.post {
            if (destroyed || !ttsReady) {
                onSpeechDone()
                return@post
            }
            val clean = cleanForSpeech(rawText)
            if (clean.isBlank()) {
                onSpeechDone()
                return@post
            }
            val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "nexus_${System.nanoTime()}"
            val result = tts?.speak(clean, queueMode, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                isSpeaking = false
                onSpeakingStateChanged(false)
                onSpeechDone()
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            if (ttsReady) {
                runCatching { tts?.stop() }
            }
            if (isSpeaking) {
                isSpeaking = false
                onSpeakingStateChanged(false)
            }
        }
    }

    fun destroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerInternal()
        runCatching {
            recognizer?.destroy()
            recognizer = null
        }
        runCatching {
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (recognizer == null && isRecognitionAvailable) {
            recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext).also { sr ->
                    sr.setRecognitionListener(listener)
                }
            }.onFailure {
                Log.e(TAG, "Failed to create SpeechRecognizer", it)
            }.getOrNull()
        }
        return recognizer
    }

    private fun startRecognizerInternal() {
        val sr = ensureRecognizer()
        if (sr == null) {
            if (!isWakeWordMode) {
                onError("No se pudo iniciar el reconocimiento de voz en este sistema.")
            }
            return
        }
        runCatching { sr.cancel() }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (isWakeWordMode) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
        }
        runCatching {
            sr.startListening(intent)
            isListening = true
            if (!isWakeWordMode) onListeningStateChanged(true)
        }.onFailure {
            isListening = false
            if (!isWakeWordMode) {
                onListeningStateChanged(false)
                onError("No se pudo abrir el micrófono: ${it.localizedMessage ?: "error desconocido"}")
            } else {
                scheduleWakeRestart(1800L)
            }
        }
    }

    private fun stopRecognizerInternal() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        if (isListening) {
            isListening = false
            onListeningStateChanged(false)
        }
        onRmsChanged(0f)
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (destroyed || !isWakeWordArmed || !isWakeWordMode || isSpeaking) return
        mainHandler.postDelayed({
            if (!destroyed && isWakeWordArmed && isWakeWordMode && !isSpeaking) {
                startRecognizerInternal()
            }
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isListening = true
            if (!isWakeWordMode) onListeningStateChanged(true)
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!isWakeWordMode) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                rmsCallback(normalized)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            isListening = false
            rmsCallback(0f)
            if (!isWakeWordMode) onListeningStateChanged(false)
        }

        override fun onError(error: Int) {
            isListening = false
            rmsCallback(0f)
            if (isWakeWordMode) {
                val delay = when (error) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1200L
                    SpeechRecognizer.ERROR_AUDIO -> 2000L
                    else -> 650L
                }
                scheduleWakeRestart(delay)
                return
            }
            onListeningStateChanged(false)
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Error de audio del micrófono."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta permiso de micrófono (RECORD_AUDIO)."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Sin conexión para reconocimiento de voz."
                SpeechRecognizer.ERROR_NO_MATCH -> "No te escuché claro. Intenta de nuevo."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tiempo de espera agotado sin detectar voz."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El micrófono está ocupado. Espera un momento."
                else -> "Error de voz ($error). Verifica micrófono en tu dispositivo o VM."
            }
            errorCallback(message)
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            rmsCallback(0f)
            val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = candidates.firstOrNull().orEmpty().trim()
            if (isWakeWordMode) {
                val hit = candidates.firstOrNull { containsWakeWord(it) }
                if (hit != null) {
                    val trailing = stripWakeWord(hit)
                    onWakeWordDetected(trailing)
                } else {
                    scheduleWakeRestart(400L)
                }
                return
            }
            onListeningStateChanged(false)
            if (best.isNotBlank()) {
                onFinalResult(best)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val candidates = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = candidates.firstOrNull().orEmpty().trim()
            if (best.isBlank()) return
            if (isWakeWordMode) {
                val hit = candidates.firstOrNull { containsWakeWord(it) }
                if (hit != null) {
                    val trailing = stripWakeWord(hit)
                    isWakeWordArmed = false
                    isWakeWordMode = false
                    stopRecognizerInternal()
                    onWakeWordDetected(trailing)
                }
            } else {
                onPartialResult(best)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun cleanForSpeech(raw: String): String =
        raw.replace(Regex("```[\\s\\S]*?```"), " bloque de código ")
            .replace(Regex("[*_`#~>]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
