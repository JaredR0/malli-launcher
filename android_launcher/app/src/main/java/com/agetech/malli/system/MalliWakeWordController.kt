package com.agetech.malli.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Escucha en modo STANDBY SILENCIOSO (cero pitidos constantes) para la palabra "Malli":
 *
 * - Etapa 1 (Standby silencioso): monitorea localmente el nivel de voz con AudioRecord (16 kHz)
 *   sin encender SpeechRecognizer ni emitir ningún sonido mientras el ambiente está en calma.
 * - Etapa 2 (Verificación puntual): únicamente cuando detecta voz humana clara sobre el ruido
 *   ambiente (60 ms), abre una ventana breve y silenciada de reconocimiento para comprobar si
 *   se dijo "Malli". Si no se dijo "Malli", vuelve de inmediato a standby silencioso.
 * - Al pulsar el botón "Di Malli" o entrar en llamada / segundo plano, se detiene limpiamente.
 */
class MalliWakeWordController(
    private val context: Context,
    private val onWakePhraseDetected: (spokenPhrase: String) -> Unit
) {
    companion object {
        private const val SAMPLE_RATE_HZ = 16_000
        private const val CHUNK_SAMPLES = 480 // 30 ms a 16 kHz
        private const val MIN_VOICE_RMS = 1150.0
        private const val NOISE_MULTIPLIER = 2.5

        private val WAKE_TOKENS = listOf(
            "malli", "mali", "maly", "mayi", "malla", "molly", "marli", "oye ali", "hola ali"
        )

        fun computeRms(samples: ShortArray, readCount: Int): Double {
            if (readCount <= 0) return 0.0
            var sumSq = 0.0
            val count = minOf(readCount, samples.size)
            for (i in 0 until count) {
                val s = samples[i].toDouble()
                sumSq += s * s
            }
            return sqrt(sumSq / count)
        }

        fun isVoiceOnset(rms: Double, ambientNoiseRms: Double): Boolean {
            val threshold = max(ambientNoiseRms * NOISE_MULTIPLIER, MIN_VOICE_RMS)
            return rms >= threshold
        }

        fun containsWakeWord(phrase: String): Boolean {
            val lower = phrase.lowercase().trim()
            return WAKE_TOKENS.any { lower.contains(it) }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var recognizer: SpeechRecognizer? = null

    private val active = AtomicBoolean(false)
    private val standbyRunning = AtomicBoolean(false)
    private var standbyThread: Thread? = null
    private var recognizing = false
    private var lastTriggerMs = 0L

    // Control de silenciamiento temporal (solo 280 ms al abrir el reconocedor para evitar el pitido de Android)
    private var mutedNotification = false
    private var mutedSystem = false
    private var mutedMusic = false

    private val unmuteRunnable = Runnable { restoreChimeStreams() }
    private val resumeStandbyRunnable = Runnable {
        if (active.get() && !recognizing) {
            startSilentStandbyMonitor()
        }
    }

    fun start() {
        if (active.get()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        active.set(true)
        scheduleStandbyResume(400L)
    }

    fun stop() {
        active.set(false)
        standbyRunning.set(false)
        recognizing = false
        mainHandler.removeCallbacks(resumeStandbyRunnable)
        mainHandler.removeCallbacks(unmuteRunnable)
        restoreChimeStreams()
        try {
            standbyThread?.interrupt()
        } catch (_: Exception) {
        }
        standbyThread = null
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

    private fun scheduleStandbyResume(delayMs: Long) {
        if (!active.get()) return
        mainHandler.removeCallbacks(resumeStandbyRunnable)
        mainHandler.postDelayed(resumeStandbyRunnable, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun startSilentStandbyMonitor() {
        if (!active.get() || recognizing || !standbyRunning.compareAndSet(false, true)) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            standbyRunning.set(false)
            active.set(false)
            return
        }

        val worker = Thread({
            var recorder: AudioRecord? = null
            var detectedSpeech = false
            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@Thread
                val bufSize = max(minBuf, CHUNK_SAMPLES * 4)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) return@Thread

                recorder.startRecording()
                val chunk = ShortArray(CHUNK_SAMPLES)
                var ambientRms = 420.0
                var warmupFrames = 0
                var consecutiveVoiceFrames = 0

                while (active.get() && standbyRunning.get() && !Thread.currentThread().isInterrupted) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read <= 0) {
                        Thread.sleep(40L)
                        continue
                    }
                    val rms = computeRms(chunk, read)
                    if (warmupFrames < 10) {
                        ambientRms = if (warmupFrames == 0) rms else (ambientRms * 0.75 + rms * 0.25)
                        warmupFrames++
                        continue
                    }

                    if (isVoiceOnset(rms, ambientRms)) {
                        consecutiveVoiceFrames++
                        if (consecutiveVoiceFrames >= 2) {
                            detectedSpeech = true
                            break
                        }
                    } else {
                        consecutiveVoiceFrames = 0
                        // Adaptar suavemente el piso de ruido del cuarto (ventilador/TV suave)
                        ambientRms = (ambientRms * 0.96 + rms * 0.04).coerceIn(200.0, 2200.0)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
                standbyRunning.set(false)
            }

            if (detectedSpeech && active.get()) {
                mainHandler.post { launchQuietSpeechCheck() }
            }
        }, "malli-standby-vad").apply {
            isDaemon = true
        }
        standbyThread = worker
        worker.start()
    }

    private fun suppressStartChimeBriefly() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            if (!mutedNotification) {
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
                mutedNotification = true
            }
            if (!mutedSystem) {
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                mutedSystem = true
            }
            if (!mutedMusic && !am.isMusicActive) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                mutedMusic = true
            }
        } catch (_: Exception) {
        }
        mainHandler.removeCallbacks(unmuteRunnable)
        mainHandler.postDelayed(unmuteRunnable, 320L)
    }

    private fun restoreChimeStreams() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            if (mutedNotification) {
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
                mutedNotification = false
            }
            if (mutedSystem) {
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
                mutedSystem = false
            }
            if (mutedMusic) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                mutedMusic = false
            }
        } catch (_: Exception) {
            mutedNotification = false
            mutedSystem = false
            mutedMusic = false
        }
    }

    private fun launchQuietSpeechCheck() {
        if (!active.get() || recognizing) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            active.set(false)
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
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
            recognizing = true
            suppressStartChimeBriefly()
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            recognizing = false
            restoreChimeStreams()
            scheduleStandbyResume(2000L)
        }
    }

    private fun checkMatches(results: Bundle?, isFinal: Boolean): Boolean {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val hit = matches.firstOrNull { containsWakeWord(it) } ?: return false

        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < 2400L) return true
        val words = hit.trim().split(Regex("\\s+"))
        if (!isFinal && words.size < 2) return false

        lastTriggerMs = now
        restoreChimeStreams()
        stop()
        onWakePhraseDetected(hit)
        return true
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            mainHandler.postDelayed(unmuteRunnable, 120L)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            suppressStartChimeBriefly()
        }

        override fun onError(error: Int) {
            recognizing = false
            mainHandler.postDelayed(unmuteRunnable, 180L)
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                active.set(false)
                return
            }
            // Volver silenciosamente a standby local (sin reiniciar SpeechRecognizer en bucle)
            scheduleStandbyResume(2000L)
        }

        override fun onResults(results: Bundle?) {
            recognizing = false
            val triggered = checkMatches(results, isFinal = true)
            if (!triggered) {
                mainHandler.postDelayed(unmuteRunnable, 180L)
                scheduleStandbyResume(1800L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            checkMatches(partialResults, isFinal = false)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
