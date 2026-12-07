package com.agetech.malli.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.agetech.malli.data.EncryptedVaultRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Respondedor de localización familiar SIN INTERNET (GPS por satélite + SMS celular tradicional).
 *
 * - Compatible con teléfonos Dual-SIM (Xiaomi Redmi / Samsung).
 * - Usa callback onFinished para mantener vivo BroadcastReceiver.goAsync() hasta enviar la respuesta.
 * - Registra el diagnóstico exacto del último intento en Ajustes de Familia para verificación fácil.
 */
object CaregiverLocationResponder {

    private val requestRegex = Regex("""MALLI_LOC\s+([A-Za-z0-9_-]{4,16})""", RegexOption.IGNORE_CASE)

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
        smsBody: String,
        onFinished: () -> Unit = {}
    ): Boolean {
        val providedCode = parseRequestCode(smsBody) ?: return false
        val appCtx = context.applicationContext
        val repo = EncryptedVaultRepository(appCtx)
        val nowStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        if (!repo.caregiverLocatorEnabled) {
            repo.lastLocatorDebugStatus = "[$nowStr] Solicitud recibida de $senderPhone pero el interruptor está apagado."
            onFinished()
            return true
        }

        val authorized = isAuthorizedRequest(
            providedCode = providedCode,
            expectedCode = repo.caregiverLocatorCode,
            senderPhone = senderPhone,
            authorizedPhone = repo.caregiverAuthorizedPhone
        )
        if (!authorized) {
            repo.lastLocatorDebugStatus = "[$nowStr] Solicitud rechazada de $senderPhone (código o número autorizado no coincide)."
            onFinished()
            return true
        }

        if (ContextCompat.checkSelfPermission(appCtx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            repo.lastLocatorDebugStatus = "[$nowStr] Solicitud válida de $senderPhone, pero falta permiso SEND_SMS en MALLI."
            onFinished()
            return true
        }

        repo.lastLocatorDebugStatus = "[$nowStr] Solicitud válida recibida de $senderPhone. Obteniendo GPS..."
        fetchAndReplyBySms(appCtx, repo, senderPhone, repo.caregiverLocatorCode, onFinished)
        return true
    }

    @SuppressLint("MissingPermission")
    private fun fetchAndReplyBySms(
        context: Context,
        repo: EncryptedVaultRepository,
        replyToPhone: String,
        code: String,
        onFinished: () -> Unit
    ) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val battery = readBatteryPercent(context)
        val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val hasLocPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (lm == null || !hasLocPerm) {
            val sent = sendSmsSafe(context, replyToPhone, formatNoFixReply(code, battery, timeNow))
            repo.lastLocatorDebugStatus = "[$timeNow] Falta permiso de Ubicación. Aviso NOFIX enviado=$sent."
            onFinished()
            return
        }

        val replied = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())

        fun deliverLocation(loc: Location?) {
            if (!replied.compareAndSet(false, true)) return
            val finalLoc = loc ?: bestLastKnownLocation(lm)
            val replyTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val msg = if (finalLoc != null) {
                formatLocationReply(
                    code = code,
                    lat = finalLoc.latitude,
                    lon = finalLoc.longitude,
                    accuracyMeters = finalLoc.accuracy.toInt().coerceAtLeast(1),
                    batteryPercent = readBatteryPercent(context),
                    timeHHmm = replyTime
                )
            } else {
                formatNoFixReply(code, readBatteryPercent(context), replyTime)
            }
            val sentOk = sendSmsSafe(context, replyToPhone, msg)
            repo.lastLocatorDebugStatus = if (finalLoc != null) {
                "[$replyTime] ✅ Ubicación enviada a $replyToPhone (sent=$sentOk, ±${finalLoc.accuracy.toInt()}m)."
            } else {
                "[$replyTime] ⚠️ Sin señal GPS aún; enviado aviso NOFIX a $replyToPhone (sent=$sentOk)."
            }
            onFinished()
        }

        // Si tenemos una ubicación reciente (< 2 minutos), responder de inmediato
        val recent = bestLastKnownLocation(lm)
        if (recent != null && (System.currentTimeMillis() - recent.time) < 120_000L) {
            deliverLocation(recent)
            return
        }

        // Intentar fijación fresca por satélite GPS / Fused (sin datos móviles) con tope de 6 segundos (dentro del límite goAsync)
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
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
            }, 6_000L)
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
            }, 6_000L)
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
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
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
    private fun resolveSmsManager(context: Context): SmsManager? {
        return try {
            val subId = SmsManager.getDefaultSmsSubscriptionId()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && base != null) {
                    base.createForSubscriptionId(subId)
                } else {
                    base
                }
            } else {
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    SmsManager.getSmsManagerForSubscriptionId(subId)
                } else {
                    SmsManager.getDefault()
                }
            }
        } catch (_: Exception) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    SmsManager.getDefault()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun sendSmsSafe(context: Context, destinationPhone: String, message: String): Boolean {
        if (destinationPhone.isBlank()) return false
        return try {
            val smsManager = resolveSmsManager(context) ?: return false
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(destinationPhone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(destinationPhone, null, message, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
