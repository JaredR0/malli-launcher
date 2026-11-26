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
 * Receptor de alarmas exactas de medicinas (Capa Nivel 1).
 * Verifica el sello local antes de sonar la alerta al adulto mayor.
 */
class MedicationAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_MED_NAME = "extra_med_name"
        const val EXTRA_MED_DOSE = "extra_med_dose"
        const val EXTRA_MED_INSTR = "extra_med_instr"

        fun scheduleNextRecordAlarms(context: Context, record: ClinicalRecord) {
            if (!ClinicalRecord.verifyLocalSeal(record)) return
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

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

                    val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
                        putExtra(EXTRA_MED_NAME, med.name)
                        putExtra(EXTRA_MED_DOSE, med.dose)
                        putExtra(EXTRA_MED_INSTR, med.instructions)
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        reqCode++,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                        } else {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val medName = intent?.getStringExtra(EXTRA_MED_NAME) ?: "Tu medicina"
        val medDose = intent?.getStringExtra(EXTRA_MED_DOSE) ?: ""
        val medInstr = intent?.getStringExtra(EXTRA_MED_INSTR) ?: ""

        val openIntent = Intent(context, MainLauncherActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("open_med_reminder", true)
            putExtra(EXTRA_MED_NAME, medName)
            putExtra(EXTRA_MED_DOSE, medDose)
            putExtra(EXTRA_MED_INSTR, medInstr)
        }
        val pi = PendingIntent.getActivity(
            context,
            4001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(context, MalliApp.CHANNEL_MEDICATIONS)
            .setSmallIcon(R.drawable.ic_malli_launcher)
            .setContentTitle("Es hora de tu medicina: $medName")
            .setContentText("$medDose · $medInstr".trim(' ', '·'))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(4001, notif)
    }
}

/** Reprograma alarmas médicas automáticamente al encender el teléfono sin pedir nada al usuario. */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val repo = EncryptedVaultRepository(context)
        repo.getClinicalRecords().firstOrNull()?.let { latest ->
            MedicationAlarmReceiver.scheduleNextRecordAlarms(context, latest)
        }
    }
}
