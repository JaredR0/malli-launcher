package com.agetech.malli.security

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.PilotTelemetryExporter

/**
 * Capa 3: Analiza únicamente notificaciones de WhatsApp y Messenger en memoria volátil (RAM).
 * Jamás almacena ni sube chats privados del adulto mayor; solo advierte si detecta estafa.
 */
class MessagingNotificationFilterService : NotificationListenerService() {

    private val watchedPackages = setOf("com.whatsapp", "com.facebook.orca")

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg !in watchedPackages) return

        val extras = sbn.notification?.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        if (text.isBlank()) return

        val isNumericUnknown = sender.replace(Regex("[^0-9+]"), "").length >= 7
        val analysis = PhishingAnalyzer.analyzeMessage(
            senderIsKnownContact = !isNumericUnknown,
            messageText = text
        )

        if (analysis.riskLevel == PhishingAnalyzer.RiskLevel.HIGH) {
            val repo = EncryptedVaultRepository(applicationContext)
            PilotTelemetryExporter(repo).increment("scam_messages_blocked")
            showScamWarningNotification(
                appName = if (pkg == "com.whatsapp") "WhatsApp" else "Messenger",
                warning = analysis.seniorFriendlyWarning
            )
        }
    }

    private fun showScamWarningNotification(appName: String, warning: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, MalliApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_malli_launcher)
            .setContentTitle("¡Cuidado! Posible engaño en $appName")
            .setContentText(warning)
            .setStyle(NotificationCompat.BigTextStyle().bigText(warning))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(2001, notif)
    }
}
