package com.agetech.buscarmalli

import java.util.Locale

/**
 * Protocolo compacto SMS para localizar al adulto mayor SIN INTERNET en su teléfono.
 * - Solicitud del hijo -> padre: "MALLI_LOC <CODIGO>"
 * - Respuesta del padre -> hijo: "MALLI_POS <CODIGO> <LAT>,<LON> <ACC>m <BAT>% <HH:MM> https://maps.google.com/?q=..."
 */
object BuscarMalliProtocol {

    data class LocationFix(
        val code: String,
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Int,
        val batteryPercent: Int,
        val timeLabel: String,
        val receivedAtMs: Long = System.currentTimeMillis()
    )

    data class NoFixNotice(
        val code: String,
        val batteryPercent: Int,
        val timeLabel: String
    )

    private val posRegex = Regex(
        """MALLI_POS\s+([A-Za-z0-9_-]{4,16})\s+(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)\s+(\d+)m\s+(\d+)%\s+([0-2]\d:[0-5]\d)""",
        RegexOption.IGNORE_CASE
    )

    private val noFixRegex = Regex(
        """MALLI_NOFIX\s+([A-Za-z0-9_-]{4,16})\s+(\d+)%\s+([0-2]\d:[0-5]\d)""",
        RegexOption.IGNORE_CASE
    )

    fun buildRequestSms(code: String): String = "MALLI_LOC ${code.trim().uppercase(Locale.US)}"

    fun parseLocationReply(smsBody: String): LocationFix? {
        val m = posRegex.find(smsBody) ?: return null
        val lat = m.groupValues[2].toDoubleOrNull() ?: return null
        val lon = m.groupValues[3].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return LocationFix(
            code = m.groupValues[1].uppercase(Locale.US),
            latitude = lat,
            longitude = lon,
            accuracyMeters = m.groupValues[4].toIntOrNull() ?: 0,
            batteryPercent = (m.groupValues[5].toIntOrNull() ?: 0).coerceIn(0, 100),
            timeLabel = m.groupValues[6]
        )
    }

    fun parseNoFixReply(smsBody: String): NoFixNotice? {
        val m = noFixRegex.find(smsBody) ?: return null
        return NoFixNotice(
            code = m.groupValues[1].uppercase(Locale.US),
            batteryPercent = (m.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 100),
            timeLabel = m.groupValues[3]
        )
    }

    /** URL embebible de OpenStreetMap (muestra pin exacto en la casa del hijo sin requerir API key). */
    fun buildOsmEmbedUrl(lat: Double, lon: Double): String {
        val d = 0.0045
        val left = String.format(Locale.US, "%.6f", lon - d)
        val bottom = String.format(Locale.US, "%.6f", lat - d)
        val right = String.format(Locale.US, "%.6f", lon + d)
        val top = String.format(Locale.US, "%.6f", lat + d)
        val latS = String.format(Locale.US, "%.6f", lat)
        val lonS = String.format(Locale.US, "%.6f", lon)
        return "https://www.openstreetmap.org/export/embed.html?bbox=$left%2C$bottom%2C$right%2C$top&layer=mapnik&marker=$latS%2C$lonS"
    }
}
