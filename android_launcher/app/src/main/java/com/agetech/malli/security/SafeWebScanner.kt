package com.agetech.malli.security

import java.net.URI

/**
 * Analizador previo de URLs para "Buscar en Google" (antes de permitir la navegación en WebView).
 * Bloquea sitios de phishing, descargas .apk maliciosas, direcciones IP directas y esquemas peligrosos.
 */
object SafeWebScanner {

    data class ScanVerdict(
        val allowed: Boolean,
        val reason: String
    )

    private val dangerousTlds = listOf(".xyz", ".top", ".click", ".gq", ".tk", ".buzz", ".loan", ".work")
    private val scamHostKeywords = listOf(
        "premio-gratis",
        "bono-urgente",
        "banco-verificacion",
        "tu-telefono-tiene-virus",
        "gana-dinero-hoy",
        "clave-urgente"
    )
    private val rawIpRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    fun inspectUrl(rawUrl: String): ScanVerdict {
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase()

        if (lower.startsWith("javascript:") || lower.startsWith("intent:") || lower.startsWith("file:")) {
            return ScanVerdict(
                false,
                "MALLI detuvo este enlace porque intenta abrir una acción oculta no segura."
            )
        }

        if (lower.endsWith(".apk") || lower.contains(".apk?")) {
            return ScanVerdict(
                false,
                "MALLI bloqueó la descarga automática de un archivo peligroso para cuidar tu teléfono."
            )
        }

        val host = try {
            URI(trimmed).host?.lowercase() ?: ""
        } catch (_: Exception) {
            ""
        }

        if (host.isBlank()) {
            return ScanVerdict(false, "La dirección de esta página no es válida.")
        }

        if (rawIpRegex.matches(host)) {
            return ScanVerdict(
                false,
                "MALLI bloqueó esta página porque usa una dirección oculta de alto riesgo."
            )
        }

        if (dangerousTlds.any { host.endsWith(it) } || scamHostKeywords.any { host.contains(it) }) {
            return ScanVerdict(
                false,
                "MALLI bloqueó esta página antes de entrar porque parece un engaño para robar tus datos."
            )
        }

        return ScanVerdict(true, "Página revisada como segura por MALLI.")
    }
}
