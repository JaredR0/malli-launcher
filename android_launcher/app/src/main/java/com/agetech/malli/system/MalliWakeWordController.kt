package com.agetech.malli.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Escucha continua en primer plano de la palabra de activación "Malli"
 * mientras la pantalla de MALLI está abierta.
 *
 * - Solo funciona cuando el permiso RECORD_AUDIO está concedido y el interruptor está activo.
 * - Si el usuario dice "Malli" o "Malli sube el brillo", dispara inmediatamente onWakePhraseDetected.
 * - Se pausa limpiamente al abrir el diálogo de voz, al contestar una llamada o al pasar a segundo plano.
 */
class MalliWakeWordController(
    private val context: Context,
    private val onWakePhraseDetected: (spokenPhrase: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var listening = false
    private var lastTriggerMs = 0L

    private val wakeTokens = listOf("malli", "mali", "maly", "mayi", "malla", "molly", "marli")

    private val restartRunnable = Runnable {
        if (active) startListeningInternal()
    }

    fun start() {
        if (active) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        active = true
        mainHandler.postDelayed(restartRunnable, 500L)
    }

    fun stop() {
        active = false
        listening = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
        }
    }

    fun destroy() {
        stop()
        mainHandler.post {
            try {
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
        }
    }

    private fun startListeningInternal() {
        if (!active || listening) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            active = false
            return
        }
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)?.apply {
                    setRecognitionListener(listener)
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            listening = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            listening = false
            scheduleRestart(2500L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!active) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun checkMatches(results: Bundle?, isFinal: Boolean): Boolean {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val hit = matches.firstOrNull { phrase ->
            val lower = phrase.lowercase()
            wakeTokens.any { token -> lower.contains(token) }
        } ?: return false

        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < 2400L) return true
        // Si es parcial y solo dijo "malli", esperar 1 instante a ver si agrega comando; si ya tiene comando o es final, disparar ya.
        val words = hit.trim().split(Regex("\\s+"))
        if (!isFinal && words.size < 2) return false

        lastTriggerMs = now
        stop()
        onWakePhraseDetected(hit)
        return true
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            listening = false
            val backoff = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 2200L
                SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT -> 2500L
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    active = false
                    return
                }
                else -> 900L
            }
            scheduleRestart(backoff)
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val triggered = checkMatches(results, isFinal = true)
            if (!triggered) {
                scheduleRestart(750L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            checkMatches(partialResults, isFinal = false)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
