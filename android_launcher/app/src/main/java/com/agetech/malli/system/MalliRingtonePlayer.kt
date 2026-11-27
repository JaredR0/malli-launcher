package com.agetech.malli.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Reproductor de 3 timbres musicales integrados dentro de MALLI 1.0 (100% offline, 0 archivos externos).
 * Diseñados especialmente para adultos mayores: volumen claro, melodía reconocible y cero estridencias.
 *
 * 1. classic_bell  — Timbre Clásico de Casa (doble repique cálido tradicional)
 * 2. marimba_warm  — Melodía de Marimba Suave (notas ascendentes cálidas y tranquilas)
 * 3. clear_chimes  — Campanas Claras de Alto Alcance (frecuencias nítidas fáciles de escuchar a distancia)
 */
object MalliRingtonePlayer {

    const val TONE_CLASSIC_BELL = "classic_bell"
    const val TONE_MARIMBA_WARM = "marimba_warm"
    const val TONE_CLEAR_CHIMES = "clear_chimes"
    const val TONE_ALERT_CHIME = "alert_chime"

    data class RingtoneOption(
        val id: String,
        val label: String,
        val description: String
    )

    val RINGTONE_OPTIONS: List<RingtoneOption> = listOf(
        RingtoneOption(
            id = TONE_CLASSIC_BELL,
            label = "🔔 Timbre Clásico de Casa",
            description = "Doble timbre tradicional muy fácil de reconocer."
        ),
        RingtoneOption(
            id = TONE_MARIMBA_WARM,
            label = "🎶 Melodía de Marimba Suave",
            description = "Melodía cálida y alegre que no asusta."
        ),
        RingtoneOption(
            id = TONE_CLEAR_CHIMES,
            label = "✨ Campanas Claras (Alto Alcance)",
            description = "Sonido fuerte y nítido para escuchar desde otro cuarto."
        )
    )

    private const val SAMPLE_RATE = 22050
    private val isPlaying = AtomicBoolean(false)
    @Volatile
    private var playThread: Thread? = null
    @Volatile
    private var activeTrack: AudioTrack? = null

    fun findOption(id: String): RingtoneOption =
        RINGTONE_OPTIONS.firstOrNull { it.id == id } ?: RINGTONE_OPTIONS.first()

    /**
     * Inicia el timbre en bucle continuo durante una llamada entrante.
     * Se detiene automáticamente al contestar, rechazar o colgar llamando a stop().
     */
    fun startRinging(context: Context, ringtoneId: String) {
        stop()
        RingtoneGuardian.ensureAudibleRingtone(context)
        startPlaybackThread(ringtoneId, loop = true, usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
    }

    /**
     * Inicia el tono especial de medicina, alarma, temporizador o recordatorio.
     * Usa USAGE_ALARM para sonar claro y se detiene al instante al levantar el teléfono.
     */
    fun startAlertChime(context: Context) {
        stop()
        RingtoneGuardian.ensureAudibleRingtone(context)
        startPlaybackThread(TONE_ALERT_CHIME, loop = true, usage = AudioAttributes.USAGE_ALARM)
    }

    /** Reproduce una muestra completa (1 ciclo ~1.6 s) para que el usuario elija su favorito. */
    fun previewOnce(context: Context, ringtoneId: String) {
        stop()
        RingtoneGuardian.ensureAudibleRingtone(context)
        startPlaybackThread(ringtoneId, loop = false, usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
    }

    fun stop() {
        isPlaying.set(false)
        try {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        }
        activeTrack = null
        playThread?.interrupt()
        playThread = null
    }

    private fun startPlaybackThread(ringtoneId: String, loop: Boolean, usage: Int) {
        val samples = generatePcmSamples(ringtoneId)
        isPlaying.set(true)
        playThread = Thread({
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val byteLen = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(byteLen)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                activeTrack = track
                track.write(samples, 0, samples.size)
                if (loop) {
                    track.setLoopPoints(0, samples.size, -1)
                }
                if (!isPlaying.get()) {
                    track.release()
                    return@Thread
                }
                track.play()

                if (!loop) {
                    val durationMs = (samples.size * 1000L) / SAMPLE_RATE
                    Thread.sleep(durationMs + 80L)
                    stop()
                }
            } catch (_: InterruptedException) {
                // Cancelado normalmente al contestar o colgar
            } catch (_: Exception) {
                isPlaying.set(false)
            }
        }, "MalliRingtonePlayer").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Genera muestras PCM 16-bit mono (22050 Hz) para cualquiera de los 3 timbres integrados.
     * Función pura (testeable en JVM sin hardware de audio).
     */
    fun generatePcmSamples(ringtoneId: String): ShortArray {
        return when (ringtoneId) {
            TONE_MARIMBA_WARM -> buildMarimbaMelody()
            TONE_CLEAR_CHIMES -> buildClearChimes()
            TONE_ALERT_CHIME -> buildGentleAlertChime()
            else -> buildClassicBell()
        }
    }

    /** Tono dedicado para Pastillas, Alarmas, Temporizadores y Recordatorios (distinto al de llamadas). */
    private fun buildGentleAlertChime(): ShortArray {
        val total = (SAMPLE_RATE * 2.20).toInt()
        val buf = DoubleArray(total)
        val notes = listOf(
            Triple(0.00, 0.30, 587.33),  // Re5
            Triple(0.24, 0.30, 739.99),  // Fa#5
            Triple(0.48, 0.35, 880.00),  // La5
            Triple(0.86, 0.30, 587.33),  // Re5
            Triple(1.10, 0.45, 1174.66)  // Re6
        )
        for ((start, dur, freq) in notes) {
            addHarmonicNote(buf, start, dur, freq, decay = 5.5, gain = 0.80, secondHarm = 0.30)
        }
        return toShortPcm(buf)
    }

    private fun buildClassicBell(): ShortArray {
        // Dos repiques clásicos de 0.42 s separados por 0.16 s + 0.9 s de pausa (ciclo 1.9 s)
        val total = (SAMPLE_RATE * 1.90).toInt()
        val buf = DoubleArray(total)
        addBellBurst(buf, startSec = 0.00, durSec = 0.42, f1 = 440.0, f2 = 554.37, modHz = 18.0, gain = 0.80)
        addBellBurst(buf, startSec = 0.56, durSec = 0.42, f1 = 440.0, f2 = 554.37, modHz = 18.0, gain = 0.80)
        return toShortPcm(buf)
    }

    private fun buildMarimbaMelody(): ShortArray {
        // Melodía cálida ascendente C5 - E5 - G5 - C6 - G5 - C6 con pausa tranquila (ciclo 2.0 s)
        val total = (SAMPLE_RATE * 2.00).toInt()
        val buf = DoubleArray(total)
        val notes = listOf(
            Triple(0.00, 0.24, 523.25),  // Do5
            Triple(0.22, 0.24, 659.25),  // Mi5
            Triple(0.44, 0.24, 783.99),  // Sol5
            Triple(0.66, 0.34, 1046.50), // Do6
            Triple(1.02, 0.22, 783.99),  // Sol5
            Triple(1.22, 0.38, 1046.50)  // Do6
        )
        for ((start, dur, freq) in notes) {
            addHarmonicNote(buf, start, dur, freq, decay = 7.5, gain = 0.78, secondHarm = 0.25)
        }
        return toShortPcm(buf)
    }

    private fun buildClearChimes(): ShortArray {
        // Campanas claras de alto alcance (F5-A5-C6-F6) con armónicos brillantes (ciclo 2.1 s)
        val total = (SAMPLE_RATE * 2.10).toInt()
        val buf = DoubleArray(total)
        val notes = listOf(
            Triple(0.00, 0.40, 698.46),  // Fa5
            Triple(0.32, 0.40, 880.00),  // La5
            Triple(0.64, 0.45, 1046.50), // Do6
            Triple(1.02, 0.58, 1396.91)  // Fa6
        )
        for ((start, dur, freq) in notes) {
            addHarmonicNote(buf, start, dur, freq, decay = 5.0, gain = 0.82, secondHarm = 0.42)
        }
        return toShortPcm(buf)
    }

    private fun addBellBurst(
        buf: DoubleArray,
        startSec: Double,
        durSec: Double,
        f1: Double,
        f2: Double,
        modHz: Double,
        gain: Double
    ) {
        val s0 = (startSec * SAMPLE_RATE).toInt()
        val count = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until count) {
            val idx = s0 + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.015)).coerceAtMost(1.0)
            val release = ((count - i) / (SAMPLE_RATE * 0.03)).coerceAtMost(1.0)
            val tremolo = 0.65 + 0.35 * sin(2.0 * PI * modHz * t)
            val wave = 0.55 * sin(2.0 * PI * f1 * t) +
                0.35 * sin(2.0 * PI * f2 * t) +
                0.10 * sin(2.0 * PI * f2 * 2.0 * t)
            buf[idx] += wave * tremolo * attack * release * gain
        }
    }

    private fun addHarmonicNote(
        buf: DoubleArray,
        startSec: Double,
        durSec: Double,
        freq: Double,
        decay: Double,
        gain: Double,
        secondHarm: Double
    ) {
        val s0 = (startSec * SAMPLE_RATE).toInt()
        val count = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until count) {
            val idx = s0 + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.012)).coerceAtMost(1.0)
            val env = attack * exp(-decay * t)
            val wave = sin(2.0 * PI * freq * t) + secondHarm * sin(2.0 * PI * freq * 2.0 * t)
            buf[idx] += (wave / (1.0 + secondHarm)) * env * gain
        }
    }

    private fun toShortPcm(buf: DoubleArray): ShortArray {
        return ShortArray(buf.size) { i ->
            val clamped = buf[i].coerceIn(-0.95, 0.95)
            (clamped * 32000.0).toInt().toShort()
        }
    }
}
