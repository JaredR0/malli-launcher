package com.agetech.malli.system

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.agetech.malli.MainLauncherActivity
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.EncryptedVaultRepository
import java.util.Calendar

/**
 * Receptor unificado de alertas exactas de MALLI 1.0:
 * - Medicinas (Capa Nivel 1 verificada con sello SHA-256)
 * - Alarmas personales (HH:MM)
 * - Temporizadores de cocina / descanso
 * - Recordatorios hablados
 *
 * Al dispararse: empieza a sonar el tono de alerta (MalliRingtonePlayer.startAlertChime)
 * y abre la pantalla persistente que se silencia al levantar el teléfono y dice en voz alta qué es.
 */
class MedicationAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val KIND_MEDICATION = "medication"
        const val KIND_ALARM = "alarm"
        const val KIND_TIMER = "timer"
        const val KIND_REMINDER = "reminder"

        const val EXTRA_ALERT_KIND = "extra_alert_kind"
        const val EXTRA_ALERT_TITLE = "extra_alert_title"
        const val EXTRA_ALERT_SUBTITLE = "extra_alert_subtitle"
        const val EXTRA_ALERT_TIME = "extra_alert_time"
        const val EXTRA_ALERT_SPOKEN = "extra_alert_spoken"

        const val EXTRA_MED_NAME = "extra_med_name"
        const val EXTRA_MED_DOSE = "extra_med_dose"
        const val EXTRA_MED_INSTR = "extra_med_instr"

        fun scheduleNextRecordAlarms(context: Context, record: ClinicalRecord) {
            if (!ClinicalRecord.verifyLocalSeal(record)) return
            var reqCode = 3000
            for (med in record.medications) {
                for (timeStr in med.schedule24h) {
                    val parts = timeStr.split(":")
                    if (parts.size != 2) continue
                    val hour = parts[0].toIntOrNull() ?: continue
                    val minute = parts[1].toIntOrNull() ?: continue

                    val cal = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                    }

                    val spoken = buildString {
                        append("Es hora de tu pastilla ")
                        append(med.name)
                        if (med.dose.isNotBlank()) append(", ").append(med.dose)
                        append(", de las ").append(timeStr).append(". ")
                        if (med.instructions.isNotBlank()) append(med.instructions)
                    }

                    scheduleOneShotAlert(
                        context = context,
                        requestCode = reqCode++,
                        kind = KIND_MEDICATION,
                        title = "${med.name} (${med.dose})".trim(),
                        subtitle = med.instructions.ifBlank { "Indicación de tu médico" },
                        timeLabel = timeStr,
                        spokenMessage = spoken,
                        triggerAtMillis = cal.timeInMillis
                    )
                }
            }
        }

        fun scheduleDailyOrNextTimeAlarm(
            context: Context,
            requestCode: Int,
            hour24: Int,
            minute: Int,
            label: String
        ) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour24)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val timeStr = "%02d:%02d".format(hour24, minute)
            val cleanLabel = label.ifBlank { "Tu alarma programada" }
            scheduleOneShotAlert(
                context = context,
                requestCode = requestCode,
                kind = KIND_ALARM,
                title = cleanLabel,
                subtitle = "Alarma programada para las $timeStr",
                timeLabel = timeStr,
                spokenMessage = "Es tu alarma de las $timeStr: $cleanLabel.",
                triggerAtMillis = cal.timeInMillis
            )
        }

        fun scheduleOneShotAlert(
            context: Context,
            requestCode: Int,
            kind: String,
            title: String,
            subtitle: String,
            timeLabel: String,
            spokenMessage: String,
            triggerAtMillis: Long
        ) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
                putExtra(EXTRA_ALERT_KIND, kind)
                putExtra(EXTRA_ALERT_TITLE, title)
                putExtra(EXTRA_ALERT_SUBTITLE, subtitle)
                putExtra(EXTRA_ALERT_TIME, timeLabel)
                putExtra(EXTRA_ALERT_SPOKEN, spokenMessage)
                if (kind == KIND_MEDICATION) {
                    putExtra(EXTRA_MED_NAME, title)
                    putExtra(EXTRA_MED_INSTR, subtitle)
                }
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val kind = intent?.getStringExtra(EXTRA_ALERT_KIND) ?: KIND_MEDICATION
        val title = intent?.getStringExtra(EXTRA_ALERT_TITLE)
            ?: intent?.getStringExtra(EXTRA_MED_NAME)
            ?: "Tu recordatorio"
        val subtitle = intent?.getStringExtra(EXTRA_ALERT_SUBTITLE)
            ?: intent?.getStringExtra(EXTRA_MED_INSTR)
            ?: ""
        val timeLabel = intent?.getStringExtra(EXTRA_ALERT_TIME) ?: ""
        val spoken = intent?.getStringExtra(EXTRA_ALERT_SPOKEN)
            ?: "Tienes un aviso importante: $title. $subtitle"

        // Empezar a sonar inmediatamente el tono especial de aviso (se apaga al levantar el teléfono)
        MalliRingtonePlayer.startAlertChime(context)

        val openIntent = Intent(context, MainLauncherActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("open_persistent_alert", true)
            putExtra(EXTRA_ALERT_KIND, kind)
            putExtra(EXTRA_ALERT_TITLE, title)
            putExtra(EXTRA_ALERT_SUBTITLE, subtitle)
            putExtra(EXTRA_ALERT_TIME, timeLabel)
            putExtra(EXTRA_ALERT_SPOKEN, spoken)
        }
        val pi = PendingIntent.getActivity(
            context,
            4001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val header = when (kind) {
            KIND_ALARM -> "⏰ Alarma: $title"
            KIND_TIMER -> "⏱️ Se cumplió tu tiempo: $title"
            KIND_REMINDER -> "📌 Recordatorio: $title"
            else -> "💊 Es hora de tu medicina: $title"
        }

        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm != null) {
            val notif = NotificationCompat.Builder(context, MalliApp.CHANNEL_MEDICATIONS)
                .setSmallIcon(R.drawable.ic_malli_launcher)
                .setContentTitle(header)
                .setContentText(subtitle.ifBlank { "Levanta el teléfono para silenciar y escuchar." })
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setOngoing(true)
                .setAutoCancel(true)
                .build()
            nm.notify(4001, notif)
        }

        try {
            context.startActivity(openIntent)
        } catch (_: Exception) {
        }
    }
}

/** Reprograma alarmas médicas y personales automáticamente al encender el teléfono. */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val repo = EncryptedVaultRepository(context)
        repo.getClinicalRecords().firstOrNull()?.let { latest ->
            MedicationAlarmReceiver.scheduleNextRecordAlarms(context, latest)
        }
        repo.getPersonalAlarms().filter { it.enabled }.forEachIndexed { idx, alarm ->
            val parts = alarm.time24h.split(":")
            if (parts.size == 2) {
                val h = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (h != null && m != null) {
                    MedicationAlarmReceiver.scheduleDailyOrNextTimeAlarm(
                        context = context,
                        requestCode = 5000 + idx,
                        hour24 = h,
                        minute = m,
                        label = alarm.label
                    )
                }
            }
        }
    }
}
