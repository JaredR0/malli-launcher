package com.agetech.malli.system

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings

/**
 * Monitor activo de señal de internet con explicaciones humanas contra la frustración.
 * También abre el panel aislado oficial de Android (ACTION_INTERNET_CONNECTIVITY / ACTION_WIFI)
 * para conectar el Wi-Fi de otra casa o encender Datos Móviles sin exponer Ajustes complejos.
 */
object NetworkHealthMonitor {

    enum class Status { WIFI_GOOD, WIFI_WEAK, MOBILE_DATA, AIRPLANE_MODE, OFFLINE }

    data class NetworkUiState(
        val status: Status,
        val pillLabel: String,
        val advisorBanner: String?
    )

    fun evaluate(context: Context): NetworkUiState {
        val airplane = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        } catch (_: Exception) {
            false
        }
        if (airplane) {
            return NetworkUiState(
                status = Status.AIRPLANE_MODE,
                pillLabel = "Modo Avión",
                advisorBanner = "El teléfono está en Modo Avión y por eso no entran llamadas ni mensajes. Toca aquí para solucionarlo."
            )
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null

        if (caps == null) {
            return NetworkUiState(
                status = Status.OFFLINE,
                pillLabel = "Conectar Wi-Fi",
                advisorBanner = "Ahora no hay internet para WhatsApp ni videollamadas, pero sí puedes hacer llamadas telefónicas normales."
            )
        }

        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            val rssi = readWifiRssi(context)
            return if (rssi in -110..-79) {
                NetworkUiState(
                    status = Status.WIFI_WEAK,
                    pillLabel = "Señal débil",
                    advisorBanner = "Tu internet está muy lejos. Acércate un poco más a la cajita del internet para poder llamar bien."
                )
            } else {
                NetworkUiState(
                    status = Status.WIFI_GOOD,
                    pillLabel = "Wi-Fi activo",
                    advisorBanner = null
                )
            }
        }

        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            return NetworkUiState(
                status = Status.MOBILE_DATA,
                pillLabel = "Internet línea",
                advisorBanner = null
            )
        }

        return NetworkUiState(
            status = Status.OFFLINE,
            pillLabel = "Conectar Wi-Fi",
            advisorBanner = "Toca arriba en 'Conectar Wi-Fi' si estás de visita en otra casa."
        )
    }

    @Suppress("DEPRECATION")
    private fun readWifiRssi(context: Context): Int {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.connectionInfo?.rssi ?: -50
        } catch (_: Exception) {
            -50
        }
    }

    /**
     * Abre únicamente el panel flotante oficial de Internet (Wi-Fi + Datos Móviles) en Android 10+,
     * sin dejar entrar al menú completo de Configuración de Android.
     */
    fun openSafeInternetPanel(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    }
}
