package com.agetech.malli.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * Controladores de hardware reales (brillo, volumen, altavoz, linterna, tiempo de pantalla 90 s)
 * + Guardián automático contra silencio accidental.
 */
object RingtoneGuardian {

    /**
     * Si el adulto mayor bajó sin querer el volumen del timbre por debajo del 20%,
     * MALLI lo restaura automáticamente a ~60% para que nunca quede incomunicado.
     */
    fun ensureAudibleRingtone(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_RING)
            if (current.toFloat() / max < 0.20f) {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                val safeVol = (max * 0.6f).toInt().coerceAtLeast(1)
                am.setStreamVolume(AudioManager.STREAM_RING, safeVol, 0)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Extiende el apagado de pantalla a 60 segundos (equilibrio entre comodidad y batería) si tiene WRITE_SETTINGS. */
    fun extendScreenTimeoutForSeniors(context: Context) {
        if (!Settings.System.canWrite(context)) return
        try {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 30000)
            if (current < 60_000) {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
            }
        } catch (_: Exception) {
        }
    }

    fun adjustBrightness(context: Context, increase: Boolean): Int {
        val current = getBrightnessPercent(context)
        val next = if (increase) (current + 20).coerceAtMost(100) else (current - 20).coerceAtLeast(25)
        if (Settings.System.canWrite(context)) {
            try {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    ((next / 100f) * 255).toInt().coerceIn(30, 255)
                )
            } catch (_: Exception) {
            }
        }
        return next
    }

    fun getBrightnessPercent(context: Context): Int {
        return try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 200)
            ((raw / 255f) * 100).toInt().coerceIn(10, 100)
        } catch (_: Exception) {
            80
        }
    }

    fun adjustVolume(context: Context, increase: Boolean): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 75
        return try {
            val direction = if (increase) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            am.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, direction, 0)
            am.adjustStreamVolume(AudioManager.STREAM_RING, direction, 0)
            getVolumePercent(context)
        } catch (_: Exception) {
            75
        }
    }

    fun maximizeVolume(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 95
        try {
            listOf(AudioManager.STREAM_VOICE_CALL, AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING).forEach { stream ->
                val max = am.getStreamMaxVolume(stream)
                am.setStreamVolume(stream, (max * 0.95f).toInt().coerceAtLeast(1), 0)
            }
        } catch (_: Exception) {
        }
        return 95
    }

    fun getVolumePercent(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 75
        return try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((cur * 100f) / max).toInt().coerceIn(0, 100)
        } catch (_: Exception) {
            75
        }
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(context: Context, enable: Boolean) {
        // 1. Si hay llamada activa manejada por MalliInCallService, usar ruta nativa Telecom
        MalliInCallService.setSpeakerphone(enable)

        // 2. Respaldo AudioManager compatible Android 8-14 (incluyendo llamadas VoIP como WhatsApp/Messenger)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (enable && am.mode == AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
            } else if (!enable && am.mode == AudioManager.MODE_IN_COMMUNICATION) {
                am.mode = AudioManager.MODE_NORMAL
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enable) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) am.setCommunicationDevice(speaker)
                } else {
                    am.clearCommunicationDevice()
                }
            }
            am.isSpeakerphoneOn = enable
        } catch (_: Exception) {
        }
    }

    fun setFlashlight(context: Context, enable: Boolean): Boolean {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return try {
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(camId, enable)
            enable
        } catch (_: Exception) {
            false
        }
    }
}
