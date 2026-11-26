package com.agetech.malli

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class MalliApp : Application() {

    companion object {
        const val CHANNEL_SHIELD = "malli_shield_channel"
        const val CHANNEL_ALERTS = "malli_alerts_channel"
        const val CHANNEL_MEDICATIONS = "malli_medications_channel"
        const val CHANNEL_SOS = "malli_sos_channel"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return

            val shield = NotificationChannel(
                CHANNEL_SHIELD,
                "Protección de MALLI",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene activa la protección silenciosa contra anuncios y engaños."
            }

            val alerts = NotificationChannel(
                CHANNEL_ALERTS,
                "Avisos de Seguridad",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Te avisa si llega un mensaje engañoso o una llamada sospechosa."
            }

            val meds = NotificationChannel(
                CHANNEL_MEDICATIONS,
                "Recordatorios de Medicinas",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Suena puntualmente a la hora de tus recetas médicas."
            }

            val sos = NotificationChannel(
                CHANNEL_SOS,
                "Emergencias y Ayuda",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas prioritarias de emergencia."
            }

            nm.createNotificationChannel(shield)
            nm.createNotificationChannel(alerts)
            nm.createNotificationChannel(meds)
            nm.createNotificationChannel(sos)
        }
    }
}
