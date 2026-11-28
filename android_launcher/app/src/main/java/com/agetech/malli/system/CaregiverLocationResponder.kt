package com.agetech.malli.system

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import com.agetech.malli.data.EncryptedVaultRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Respondedor de localización familiar SIN INTERNET (GPS por satélite + SMS celular tradicional).
 *
 * Permite que la app compañera "Buscar MALLI" del hijo/cuidador autorizado obtenga la ubicación
 * exacta del adulto mayor aunque el teléfono del adulto mayor NO tenga datos móviles ni Wi-Fi.
 * - Solo responde si la función está activa en Ajustes de Familia y el código secreto de 6 dígitos
 *   (y el número autorizado si fue configurado) coinciden.
 * - No interrumpe ni asusta al adulto mayor con ventanas emergentes.
 */
object CaregiverLocationResponder {

    private val requestRegex = Regex("""^\s*MALLI_LOC\s+([A-Za-z0-9_-]{4,16})\s*$""", RegexOption.IGNORE_CASE)

    /** Extrae el código de solicitud de un SMS entrante "MALLI_LOC 123456", o null si no es comando. */
    fun parseRequestCode(smsBody: String): String? {
        val m = requestRegex.find(smsBody.trim()) ?: return null
        return m.groupValues[1].uppercase(Locale.US)
    }

    /** Valida que el remitente esté autorizado (por código exacto + últimos 8 dígitos si se configuró teléfono). */
    fun isAuthorizedRequest(
        providedCode: String,
        expectedCode: String,
        senderPhone: String,
        authorizedPhone: String
    ): Boolean {
        if (expectedCode.isBlank()) return false
        if (!providedCode.equals(expectedCode.trim(), ignoreCase = true)) return false

        val cleanAuth = authorizedPhone.replace(Regex("[^0-9]"), "")
        if (cleanAuth.length < 7) return true // Código único verificado si aún no fijaron teléfono específico

        val cleanSender = senderPhone.replace(Regex("[^0-9]"), "")
        val tailLen = minOf(8, cleanAuth.length, cleanSender.length)
        if (tailLen < 7) return false
        return cleanSender.takeLast(tailLen) == cleanAuth.takeLast(tailLen)
    }

    /** Formatea la respuesta compacta SMS (< 160 caracteres) entendida por "Buscar MALLI" y por humanos. */
    fun formatLocationReply(
        code: String,
        lat: Double,
        lon: Double,
        accuracyMeters: Int,
        batteryPercent: Int,
        timeHHmm: String
    ): String {
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lonStr = String.format(Locale.US, "%.6f", lon)
        return "MALLI_POS $code $latStr,$lonStr ${accuracyMeters}m ${batteryPercent}% $timeHHmm https://maps.google.com/?q=$latStr,$lonStr"
    }

    fun formatNoFixReply(code: String, batteryPercent: Int, timeHHmm: String): String {
        return "MALLI_NOFIX $code ${batteryPercent}% $timeHHmm Sin señal GPS en este momento"
    }

    fun handleIncomingLocatorSms(
        context: Context,
        senderPhone: String,
        smsBody: String
    ): Boolean {
        val providedCode = parseRequestCode(smsBody) ?: return false
        val repo = EncryptedVaultRepository(context.applicationContext)
        if (!repo.caregiverLocatorEnabled) return true // Silenciar comando sin molestar al adulto mayor

        val authorized = isAuthorizedRequest(
            providedCode = providedCode,
            expectedCode = repo.caregiverLocatorCode,
            senderPhone = senderPhone,
            authorizedPhone = repo.caregiverAuthorizedPhone
        )
        if (!authorized) return true

        fetchAndReplyBySms(context.applicationContext, senderPhone, repo.caregiverLocatorCode)
        return true
    }

    @SuppressLint("MissingPermission")
    private fun fetchAndReplyBySms(context: Context, replyToPhone: String, code: String) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val battery = readBatteryPercent(context)
        val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        if (lm == null) {
            sendSmsSafe(context, replyToPhone, formatNoFixReply(code, battery, timeNow))
            return
        }

        val replied = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())

        fun deliverLocation(loc: Location?) {
            if (!replied.compareAndSet(false, true)) return
            val finalLoc = loc ?: bestLastKnownLocation(lm)
            val msg = if (finalLoc != null) {
                formatLocationReply(
                    code = code,
                    lat = finalLoc.latitude,
                    lon = finalLoc.longitude,
                    accuracyMeters = finalLoc.accuracy.toInt().coerceAtLeast(1),
                    batteryPercent = readBatteryPercent(context),
                    timeHHmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                )
            } else {
                formatNoFixReply(code, readBatteryPercent(context), SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            }
            sendSmsSafe(context, replyToPhone, msg)
        }

        // Si tenemos una ubicación GPS reciente (< 90 segundos), responder al instante
        val recent = bestLastKnownLocation(lm)
        if (recent != null && (System.currentTimeMillis() - recent.time) < 90_000L) {
            deliverLocation(recent)
            return
        }

        // Intentar fijación fresca por satélite GPS (sin datos móviles) con tope de 8 segundos
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (provider == null) {
            deliverLocation(recent)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancelSignal = CancellationSignal()
            mainHandler.postDelayed({
                cancelSignal.cancel()
                deliverLocation(recent)
            }, 8_000L)
            try {
                lm.getCurrentLocation(provider, cancelSignal, Executors.newSingleThreadExecutor()) { loc ->
                    deliverLocation(loc ?: recent)
                }
            } catch (_: Exception) {
                deliverLocation(recent)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    try { lm.removeUpdates(this) } catch (_: Exception) {}
                    deliverLocation(location)
                }
                @Deprecated("Deprecated in Android API 29")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            mainHandler.postDelayed({
                try { lm.removeUpdates(listener) } catch (_: Exception) {}
                deliverLocation(recent)
            }, 8_000L)
            try {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            } catch (_: Exception) {
                deliverLocation(recent)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLocation(lm: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers.mapNotNull { p ->
            try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }
        }.maxByOrNull { it.time }
    }

    private fun readBatteryPercent(context: Context): Int {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
        } catch (_: Exception) {
            0
        }
    }

    @Suppress("DEPRECATION")
    private fun sendSmsSafe(context: Context, destinationPhone: String, message: String) {
        if (destinationPhone.isBlank()) return
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            } ?: return
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(destinationPhone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(destinationPhone, null, message, null, null)
            }
        } catch (_: Exception) {
        }
    }
}
