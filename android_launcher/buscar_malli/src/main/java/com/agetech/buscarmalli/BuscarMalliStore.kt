package com.agetech.buscarmalli

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class BuscarMalliStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("buscar_malli_v1", Context.MODE_PRIVATE)

    companion object {
        private val _historyFlow = MutableStateFlow<List<BuscarMalliProtocol.LocationFix>>(emptyList())
        val historyFlow: StateFlow<List<BuscarMalliProtocol.LocationFix>> = _historyFlow.asStateFlow()

        private val _statusMessageFlow = MutableStateFlow<String>("Listo para localizar (funciona sin datos en el teléfono de tu familiar).")
        val statusMessageFlow: StateFlow<String> = _statusMessageFlow.asStateFlow()

        fun publishStatus(msg: String) {
            _statusMessageFlow.value = msg
        }
    }

    init {
        if (_historyFlow.value.isEmpty()) {
            _historyFlow.value = loadHistory()
        }
    }

    var parentName: String
        get() = prefs.getString("parent_name", "Mi Familiar") ?: "Mi Familiar"
        set(v) = prefs.edit().putString("parent_name", v).apply()

    var parentPhone: String
        get() = prefs.getString("parent_phone", "") ?: ""
        set(v) = prefs.edit().putString("parent_phone", v).apply()

    var pairingCode: String
        get() = prefs.getString("pairing_code", "") ?: ""
        set(v) = prefs.edit().putString("pairing_code", v).apply()

    fun loadHistory(): List<BuscarMalliProtocol.LocationFix> {
        val raw = prefs.getString("history_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                BuscarMalliProtocol.LocationFix(
                    code = o.optString("code"),
                    latitude = o.optDouble("lat"),
                    longitude = o.optDouble("lon"),
                    accuracyMeters = o.optInt("acc"),
                    batteryPercent = o.optInt("bat"),
                    timeLabel = o.optString("time"),
                    receivedAtMs = o.optLong("ts")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordLocationFix(fix: BuscarMalliProtocol.LocationFix) {
        val updated = (listOf(fix) + loadHistory()).take(12)
        val arr = JSONArray()
        updated.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("code", item.code)
                    put("lat", item.latitude)
                    put("lon", item.longitude)
                    put("acc", item.accuracyMeters)
                    put("bat", item.batteryPercent)
                    put("time", item.timeLabel)
                    put("ts", item.receivedAtMs)
                }
            )
        }
        prefs.edit().putString("history_v1", arr.toString()).apply()
        _historyFlow.value = updated
        _statusMessageFlow.value = "✅ Ubicación recibida a las ${fix.timeLabel} (Batería: ${fix.batteryPercent}%, precisión ±${fix.accuracyMeters} m)."
    }
}
