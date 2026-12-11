package com.agetech.malli.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.agetech.malli.data.EncryptedVaultRepository
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Canal 1 GRATIS (sin saldo SMS): sincronización cifrada extremo-a-extremo (AES-256-GCM)
 * de la ubicación GPS usando un relay HTTPS gratuito (ntfy.sh) cuando el teléfono toca cualquier
 * Wi-Fi o datos móviles.
 *
 * - La clave y el canal se derivan únicamente del código secreto de 6 dígitos (SHA-256),
 *   de modo que el servidor jamás puede leer las coordenadas.
 * - Si el adulto mayor sale a la calle sin internet, el hijo ve al instante su última ubicación
 *   guardada y además puede abrir la Red Bluetooth Sin Internet de Google.
 */
object FreeCloudLocatorSync {

    private const val RELAY_BASE = "https://ntfy.sh"
    private const val AUTO_PUBLISH_INTERVAL_MS = 600_000L // cada 10 min para cuidar batería (o al recibir ping)
    private const val MIN_PING_CHECK_INTERVAL_MS = 120_000L // evita polling HTTPS repetido en reposo

    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var lastPublishMs: Long = 0L
    @Volatile private var lastPingCheckMs: Long = 0L
    @Volatile private var lastHandledPingId: String = ""

    fun deriveTopicSuffix(secretCode: String): String {
        val clean = secretCode.trim().uppercase(Locale.US)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("malli-free-relay-v1:$clean".toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun posTopic(secretCode: String): String = "malli_pos_${deriveTopicSuffix(secretCode)}"
    fun reqTopic(secretCode: String): String = "malli_req_${deriveTopicSuffix(secretCode)}"

    fun encryptForCode(secretCode: String, plaintext: String): String {
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest("malli-aes-key-v1:${secretCode.trim().uppercase(Locale.US)}".toByteArray(Charsets.UTF_8))
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return "ENC1:" + Base64.getEncoder().encodeToString(combined)
    }

    fun decryptForCode(secretCode: String, encoded: String): String? {
        if (!encoded.startsWith("ENC1:")) return null
        return try {
            val raw = Base64.getDecoder().decode(encoded.removePrefix("ENC1:").trim())
            if (raw.size <= 12) return null
            val iv = raw.copyOfRange(0, 12)
            val ct = raw.copyOfRange(12, raw.size)
            val keyBytes = MessageDigest.getInstance("SHA-256")
                .digest("malli-aes-key-v1:${secretCode.trim().uppercase(Locale.US)}".toByteArray(Charsets.UTF_8))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun syncIfEnabled(context: Context, forceNow: Boolean = false, onDone: ((String) -> Unit)? = null) {
        val appCtx = context.applicationContext
        executor.execute {
            val repo = EncryptedVaultRepository(appCtx)
            if (!repo.caregiverLocatorEnabled) {
                onDone?.invoke("Localizador familiar desactivado.")
                return@execute
            }
            if (!hasAnyInternet(appCtx)) {
                onDone?.invoke("Sin Wi-Fi ni datos en este momento.")
                return@execute
            }

            val code = repo.caregiverLocatorCode
            val now = System.currentTimeMillis()
            val shouldCheckPing = !forceNow && (now - lastPingCheckMs >= MIN_PING_CHECK_INTERVAL_MS)
            val pingRequested = if (shouldCheckPing) {
                lastPingCheckMs = now
                hasPendingCloudPing(code)
            } else {
                false
            }
            val elapsed = now - lastPublishMs
            if (!forceNow && !pingRequested && elapsed < AUTO_PUBLISH_INTERVAL_MS) {
                onDone?.invoke("Ubicación ya actualizada recientemente.")
                return@execute
            }

            val resultMsg = publishLocationInternal(appCtx, repo, code)
            onDone?.invoke(resultMsg)
        }
    }

    private fun hasPendingCloudPing(code: String): Boolean {
        return try {
            val url = URL("$RELAY_BASE/${reqTopic(code)}/json?poll=1&since=3m")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            val latestId = BufferedReader(InputStreamReader(conn.inputStream)).useLines { lines ->
                var lastId = ""
                for (line in lines) {
                    if (line.isBlank()) continue
                    try {
                        val obj = JSONObject(line)
                        if (obj.optString("event") == "message") {
                            lastId = obj.optString("id", "")
                        }
                    } catch (_: Exception) {
                    }
                }
                lastId
            }
            conn.disconnect()
            if (latestId.isNotBlank() && latestId != lastHandledPingId) {
                lastHandledPingId = latestId
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun publishLocationInternal(context: Context, repo: EncryptedVaultRepository, code: String): String {
        val nowStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasLoc) {
            val msg = "[$nowStr] Falta permiso de Ubicación para compartir por Wi-Fi."
            repo.lastLocatorDebugStatus = msg
            return msg
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = lm?.let { bestLastKnownLocation(it) }
        val battery = readBatteryPercent(context)
        val payload = if (loc != null) {
            CaregiverLocationResponder.formatLocationReply(
                code = code,
                lat = loc.latitude,
                lon = loc.longitude,
                accuracyMeters = loc.accuracy.toInt().coerceAtLeast(1),
                batteryPercent = battery,
                timeHHmm = nowStr
            )
        } else {
            CaregiverLocationResponder.formatNoFixReply(code, battery, nowStr)
        }

        val encrypted = encryptForCode(code, payload)
        val ok = postToRelay(posTopic(code), encrypted)
        if (ok) lastPublishMs = System.currentTimeMillis()

        val status = when {
            ok && loc != null -> "[$nowStr] ✅ Ubicación cifrada enviada gratis por Wi-Fi/Internet (±${loc.accuracy.toInt()}m)."
            ok -> "[$nowStr] ⚠️ Enlace Wi-Fi OK, pero el teléfono aún no tiene fijación GPS (abre '¿Dónde estoy?' o enciende GPS)."
            else -> "[$nowStr] ❌ No se pudo conectar al enlace gratuito por internet."
        }
        repo.lastLocatorDebugStatus = status
        return status
    }

    private fun postToRelay(topic: String, body: String): Boolean {
        return try {
            val url = URL("$RELAY_BASE/$topic")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (_: Exception) {
            false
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

    private fun hasAnyInternet(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }
}
