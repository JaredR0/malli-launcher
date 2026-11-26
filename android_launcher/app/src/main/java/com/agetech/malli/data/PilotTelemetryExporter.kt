package com.agetech.malli.data

import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.time.Instant

/**
 * Exportador anónimo de métricas de usabilidad, adherencia y seguridad
 * para el estudio piloto IEEE AgeTech / CONESCAPAN (cero datos personales).
 */
class PilotTelemetryExporter(private val repo: EncryptedVaultRepository) {

    fun increment(metricKey: String) {
        val k = "tele_$metricKey"
        repo.putInt(k, repo.getInt(k, 0) + 1)
    }

    fun getMetric(metricKey: String): Int = repo.getInt("tele_$metricKey", 0)

    fun buildAnonymousJson(): String {
        val obj = JSONObject().apply {
            put("pilot_schema", "malli-android-pilot-v1")
            put("exported_at", Instant.now().toString())
            put("dns_blocked", getMetric("dns_blocked"))
            put("scam_messages_blocked", getMetric("scam_messages_blocked"))
            put("scam_websites_blocked", getMetric("scam_websites_blocked"))
            put("accidental_stories_prevented", getMetric("accidental_stories_prevented"))
            put("voice_commands_ok", getMetric("voice_commands_ok"))
            put("meds_taken_on_time", getMetric("meds_taken_on_time"))
            put("meds_snoozed", getMetric("meds_snoozed"))
            put("accidental_mutes_prevented", getMetric("accidental_mutes_prevented"))
            put("sos_triggered", getMetric("sos_triggered"))
            put("sos_cancelled", getMetric("sos_cancelled"))
        }
        return obj.toString(2)
    }

    fun shareTelemetryReport(context: Context) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MALLI 1.0 - Reporte Anónimo Piloto CONESCAPAN")
            putExtra(Intent.EXTRA_TEXT, buildAnonymousJson())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Compartir métricas anónimas"))
    }
}
