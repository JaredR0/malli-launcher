package com.agetech.buscarmalli

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cliente gratuito por Wi-Fi / Internet (0 saldo SMS) para Buscar MALLI.
 * Usa cifrado extremo-a-extremo AES-256-GCM derivado del código secreto de 6 dígitos.
 */
object FreeCloudLocatorClient {

    private const val RELAY_BASE = "https://ntfy.sh"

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

    /** Envía un ping gratuito al teléfono del adulto mayor para pedir ubicación fresca inmediata. */
    fun sendFreePing(secretCode: String): Boolean {
        return try {
            val url = URL("$RELAY_BASE/${reqTopic(secretCode)}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            }
            val payload = encryptForCode(secretCode, "PING ${System.currentTimeMillis()}")
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        } catch (_: Exception) {
            false
        }
    }

    data class CloudPollResult(
        val fix: BuscarMalliProtocol.LocationFix? = null,
        val noFix: BuscarMalliProtocol.NoFixNotice? = null,
        val serverTimestampSec: Long = 0L,
        val networkError: Boolean = false
    )

    /** Consulta la última ubicación cifrada publicada por MALLI en las últimas 24 horas. */
    fun fetchLatestLocation(secretCode: String): CloudPollResult {
        return try {
            val url = URL("$RELAY_BASE/${posTopic(secretCode)}/json?poll=1&since=24h")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
            }
            var bestFix: BuscarMalliProtocol.LocationFix? = null
            var bestNoFix: BuscarMalliProtocol.NoFixNotice? = null
            var latestTimeSec = 0L

            BufferedReader(InputStreamReader(conn.inputStream)).useLines { lines ->
                for (line in lines) {
                    if (line.isBlank()) continue
                    try {
                        val obj = JSONObject(line)
                        if (obj.optString("event") != "message") continue
                        val msgTime = obj.optLong("time", 0L)
                        val body = obj.optString("message", "")
                        val plain = decryptForCode(secretCode, body) ?: continue
                        val fix = BuscarMalliProtocol.parseLocationReply(plain)
                        if (fix != null && msgTime >= latestTimeSec) {
                            bestFix = fix.copy(receivedAtMs = if (msgTime > 0) msgTime * 1000L else System.currentTimeMillis())
                            bestNoFix = null
                            latestTimeSec = msgTime
                        } else {
                            val nf = BuscarMalliProtocol.parseNoFixReply(plain)
                            if (nf != null && bestFix == null && msgTime >= latestTimeSec) {
                                bestNoFix = nf
                                latestTimeSec = msgTime
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
            conn.disconnect()
            CloudPollResult(fix = bestFix, noFix = bestNoFix, serverTimestampSec = latestTimeSec)
        } catch (_: Exception) {
            CloudPollResult(networkError = true)
        }
    }
}
