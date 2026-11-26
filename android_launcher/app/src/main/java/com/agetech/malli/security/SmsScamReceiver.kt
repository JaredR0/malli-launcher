package com.agetech.malli.security

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.PilotTelemetryExporter

/**
 * Capa 3: Inspecciona SMS entrantes localmente para advertir intentos de estafa (smishing).
 */
class SmsScamReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val fullBody = messages.joinToString(" ") { it.messageBody ?: "" }
        if (fullBody.isBlank()) return

        val analysis = PhishingAnalyzer.analyzeMessage(senderIsKnownContact = false, messageText = fullBody)
        if (analysis.riskLevel == PhishingAnalyzer.RiskLevel.HIGH) {
            val repo = EncryptedVaultRepository(context)
            PilotTelemetryExporter(repo).increment("scam_messages_blocked")

            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val notif = NotificationCompat.Builder(context, MalliApp.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_malli_launcher)
                .setContentTitle("¡Cuidado! Mensaje SMS sospechoso")
                .setContentText(analysis.seniorFriendlyWarning)
                .setStyle(NotificationCompat.BigTextStyle().bigText(analysis.seniorFriendlyWarning))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(2002, notif)
        }
    }
}
