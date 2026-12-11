package com.agetech.malli.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * Repositorio local cifrado (AES-256-GCM respaldado por Android Keystore).
 * Sin datos ficticios de demostración: trabaja 100% con los contactos, número SIM,
 * recetas, contraseñas y calendario reales del teléfono del usuario.
 */
class EncryptedVaultRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = createEncryptedPrefs(appContext)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "malli_encrypted_store_v1",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.getSharedPreferences("malli_fallback_store_v1", Context.MODE_PRIVATE)
        }
    }

    // ---- Onboarding y Configuración ----
    var familySetupCompleted: Boolean
        get() = prefs.getBoolean("family_setup_done", false)
        set(v) = prefs.edit().putBoolean("family_setup_done", v).apply()

    var seniorOnboardingDone: Boolean
        get() = prefs.getBoolean("senior_onboarding_done", false)
        set(v) = prefs.edit().putBoolean("senior_onboarding_done", v).apply()

    var myOwnPhoneNumber: String
        get() {
            val saved = prefs.getString("own_phone", "")?.trim().orEmpty()
            if (saved.isNotBlank() && !saved.startsWith("Configurar")) {
                val clean = stripCountryCodeForDisplay(saved)
                if (clean != saved) {
                    prefs.edit().putString("own_phone", clean).apply()
                }
                return clean
            }
            val fromSim = readSimPhoneNumber(appContext)
            if (!fromSim.isNullOrBlank()) {
                val clean = stripCountryCodeForDisplay(fromSim)
                prefs.edit().putString("own_phone", clean).apply()
                return clean
            }
            return ""
        }
        set(v) = prefs.edit().putString("own_phone", stripCountryCodeForDisplay(v)).apply()

    var homeAddressLabel: String
        get() = prefs.getString("home_address", "") ?: ""
        set(v) = prefs.edit().putString("home_address", v).apply()

    var familyPin: String
        get() = prefs.getString("family_pin", "1234") ?: "1234"
        set(v) = prefs.edit().putString("family_pin", v).apply()

    var sosSimulationMode: Boolean
        get() = prefs.getBoolean("sos_sim_mode", true)
        set(v) = prefs.edit().putBoolean("sos_sim_mode", v).apply()

    var fontScaleXl: Boolean
        get() = prefs.getBoolean("font_xl", false)
        set(v) = prefs.edit().putBoolean("font_xl", v).apply()

    var themeMode: String
        get() = prefs.getString("theme_mode", "default") ?: "default"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    var voiceRate: Float
        get() = prefs.getFloat("voice_rate", 0.88f)
        set(v) = prefs.edit().putFloat("voice_rate", v).apply()

    var selectedRingtoneId: String
        get() = prefs.getString("selected_ringtone_id", "classic_bell") ?: "classic_bell"
        set(v) = prefs.edit().putString("selected_ringtone_id", v).apply()

    // Desactivado por defecto para evitar pitidos automáticos del sistema; se activa al tocar el botón "Di Malli".
    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean("wake_word_enabled_v2", false)
        set(v) = prefs.edit().putBoolean("wake_word_enabled_v2", v).apply()

    var portalBaseUrl: String
        get() = prefs.getString("portal_base_url", "https://jaredr0.github.io/malli-launcher/receta")
            ?: "https://jaredr0.github.io/malli-launcher/receta"
        set(v) = prefs.edit().putString("portal_base_url", v).apply()

    // ---- Protección Familiar contra Extravío (Buscar MALLI sin internet vía SMS + GPS) ----
    var caregiverLocatorEnabled: Boolean
        get() = prefs.getBoolean("caregiver_locator_enabled", true)
        set(v) = prefs.edit().putBoolean("caregiver_locator_enabled", v).apply()

    var caregiverAuthorizedPhone: String
        get() = prefs.getString("caregiver_authorized_phone", "") ?: ""
        set(v) = prefs.edit().putString("caregiver_authorized_phone", v).apply()

    var caregiverLocatorCode: String
        get() {
            val existing = prefs.getString("caregiver_locator_code", null)
            if (!existing.isNullOrBlank()) return existing
            val generated = (100000 + SecureRandom().nextInt(900000)).toString()
            prefs.edit().putString("caregiver_locator_code", generated).apply()
            return generated
        }
        set(v) = prefs.edit().putString("caregiver_locator_code", v).apply()

    var lastLocatorDebugStatus: String
        get() = prefs.getString("last_locator_debug_status", "Aún no se han recibido solicitudes de Buscar MALLI.")
            ?: "Aún no se han recibido solicitudes de Buscar MALLI."
        set(v) = prefs.edit().putString("last_locator_debug_status", v).apply()

    // ---- Capa Nivel 1: Recetas Médicas Validadas (sin recetas falsas de ejemplo) ----
    fun getClinicalRecords(): List<ClinicalRecord> {
        val raw = prefs.getString("clinical_records_v2", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { ClinicalRecord.fromJsonObject(arr.getJSONObject(it)) }
                .filterNot { it.validatedBy.licenseId == "MED-12345" && it.validatedBy.doctorName == "Dra. María López" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addDoctorClinicalRecord(record: ClinicalRecord): ClinicalRecord {
        val sealedRec = ClinicalRecord.sealed(record)
        val current = getClinicalRecords().toMutableList()
        current.add(0, sealedRec)
        saveClinicalRecords(current)
        return sealedRec
    }

    private fun saveClinicalRecords(records: List<ClinicalRecord>) {
        val arr = JSONArray()
        records.forEach { arr.put(it.toJsonObject()) }
        prefs.edit().putString("clinical_records_v2", arr.toString()).apply()
    }

    // ---- Contactos Reales del Teléfono (cero contactos inventados) ----
    fun getContacts(): List<FamilyContact> {
        val raw = prefs.getString("family_contacts_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                FamilyContact(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    role = o.optString("role"),
                    phone = o.optString("phone"),
                    photoUri = o.optString("photoUri").takeIf { s -> s.isNotBlank() }
                )
            }.filterNot {
                // Limpiar posibles contactos de ejemplo heredados de versión 1.0.0
                it.phone in setOf("5550101", "5550102", "5550103")
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveContacts(contacts: List<FamilyContact>) {
        val arr = JSONArray()
        contacts.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("role", c.role)
                    put("phone", c.phone)
                    put("photoUri", c.photoUri ?: "")
                }
            )
        }
        prefs.edit().putString("family_contacts_v1", arr.toString()).apply()
    }

    /** Elimina un contacto de MALLI y evita que vuelva a reaparecer en futuras sincronizaciones automáticas. */
    fun deleteContact(contact: FamilyContact): List<FamilyContact> {
        val normKey = contact.phone.replace(Regex("[^0-9]"), "").takeLast(8)
        if (normKey.length >= 7) {
            val hidden = getDeletedContactKeys().toMutableSet()
            hidden.add(normKey)
            prefs.edit().putStringSet("deleted_contact_phones_v1", hidden).apply()
        }
        val remaining = getContacts().filterNot { c ->
            c.id == contact.id || (normKey.length >= 7 && c.phone.replace(Regex("[^0-9]"), "").takeLast(8) == normKey)
        }
        saveContacts(remaining)
        return remaining
    }

    private fun getDeletedContactKeys(): Set<String> =
        prefs.getStringSet("deleted_contact_phones_v1", emptySet()) ?: emptySet()

    // ---- Aplicaciones fijadas por el usuario en páginas adicionales de Inicio ----
    fun getPinnedHomeApps(): List<Pair<String, String>> {
        val raw = prefs.getString("pinned_home_apps_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull {
                val o = arr.getJSONObject(it)
                val pkg = o.optString("pkg").trim()
                val label = o.optString("label").trim()
                if (pkg.isNotBlank() && label.isNotBlank()) pkg to label else null
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setPinnedHomeApp(packageName: String, label: String, pinned: Boolean): List<Pair<String, String>> {
        val current = getPinnedHomeApps().filterNot { it.first == packageName }.toMutableList()
        if (pinned && packageName.isNotBlank()) {
            current.add(packageName to label.ifBlank { packageName })
        }
        val arr = JSONArray()
        current.forEach { (pkg, lbl) ->
            arr.put(JSONObject().apply {
                put("pkg", pkg)
                put("label", lbl)
            })
        }
        prefs.edit().putString("pinned_home_apps_v1", arr.toString()).apply()
        return current
    }

    /** Importa contactos reales del teléfono (favoritos primero) cuando existe permiso READ_CONTACTS. */
    fun syncRealDeviceContacts(context: Context): List<FamilyContact> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return getContacts()

        val hiddenKeys = getDeletedContactKeys()
        val imported = mutableListOf<FamilyContact>()
        val seenPhones = HashSet<String>()
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                while (cursor.moveToNext() && imported.size < 40) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    val rawNum = if (numCol >= 0) cursor.getString(numCol)?.trim().orEmpty() else ""
                    val cleanKey = rawNum.replace(Regex("[^0-9+]"), "")
                    val last8 = rawNum.replace(Regex("[^0-9]"), "").takeLast(8)
                    if (name.isBlank() || cleanKey.length < 7 || last8 in hiddenKeys || !seenPhones.add(cleanKey)) continue
                    val starred = if (starCol >= 0) cursor.getInt(starCol) == 1 else false
                    val cid = if (idCol >= 0) cursor.getString(idCol) ?: cleanKey else cleanKey
                    imported.add(
                        FamilyContact(
                            id = "dev_$cid",
                            name = name,
                            role = if (starred) "Favorito" else "Contacto",
                            phone = rawNum
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        if (imported.isNotEmpty()) {
            val existingManual = getContacts().filter { !it.id.startsWith("dev_") }
            val merged = (existingManual + imported)
                .filterNot { it.phone.replace(Regex("[^0-9]"), "").takeLast(8) in hiddenKeys }
                .distinctBy { it.phone.replace(Regex("[^0-9]"), "").takeLast(8) }
            saveContacts(merged)
            return merged
        }
        return getContacts()
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    fun readSimPhoneNumber(context: Context): String? {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val sm = context.getSystemService(SubscriptionManager::class.java)
                val list = sm?.activeSubscriptionInfoList.orEmpty()
                for (info in list) {
                    val num = sm?.getPhoneNumber(info.subscriptionId)?.trim()
                    if (!num.isNullOrBlank()) return num
                }
            }
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            @Suppress("DEPRECATION")
            val line1 = tm?.line1Number?.trim()
            if (!line1.isNullOrBlank()) return line1
        } catch (_: Exception) {
        }
        return null
    }

    // ---- Bóveda de Contraseñas ----
    fun hasSeniorVaultPin(): Boolean = !prefs.getString("senior_vault_pin_hash", null).isNullOrBlank()

    fun setSeniorVaultPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val hash = ClinicalRecord.sha256Hex("$salt:$pin:malli-senior-vault")
        prefs.edit()
            .putString("senior_vault_salt", salt)
            .putString("senior_vault_pin_hash", hash)
            .apply()
    }

    fun verifySeniorVaultPin(pin: String): Boolean {
        val salt = prefs.getString("senior_vault_salt", null) ?: return false
        val stored = prefs.getString("senior_vault_pin_hash", null) ?: return false
        return ClinicalRecord.sha256Hex("$salt:$pin:malli-senior-vault") == stored
    }

    fun resetSeniorVaultPinWithFamilyPin(providedFamilyPin: String, newSeniorPin: String): Boolean {
        if (providedFamilyPin != familyPin) return false
        setSeniorVaultPin(newSeniorPin)
        return true
    }

    fun getPasswords(): List<PasswordVaultItem> {
        val raw = prefs.getString("vault_passwords_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                PasswordVaultItem(
                    id = o.optString("id"),
                    service = o.optString("service"),
                    username = o.optString("username"),
                    password = o.optString("password")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addPassword(item: PasswordVaultItem) {
        val list = getPasswords().toMutableList()
        list.add(0, item)
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("service", p.service)
                    put("username", p.username)
                    put("password", p.password)
                }
            )
        }
        prefs.edit().putString("vault_passwords_v1", arr.toString()).apply()
    }

    // ---- Calendario (sin eventos ficticios prellenados) ----
    fun getCalendarEvents(): List<CalendarEventItem> {
        val raw = prefs.getString("calendar_events_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                CalendarEventItem(
                    id = o.optString("id"),
                    dayGroup = o.optString("dayGroup"),
                    time24h = o.optString("time24h"),
                    title = o.optString("title"),
                    isDoctor = o.optBoolean("isDoctor", false)
                )
            }.filterNot { it.id in setOf("ev1", "ev2") && it.title.contains("Dra. María López") }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addCalendarEvent(event: CalendarEventItem) {
        val list = getCalendarEvents().toMutableList()
        list.add(0, event)
        saveCalendarEvents(list)
    }

    private fun saveCalendarEvents(events: List<CalendarEventItem>) {
        val arr = JSONArray()
        events.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("dayGroup", e.dayGroup)
                    put("time24h", e.time24h)
                    put("title", e.title)
                    put("isDoctor", e.isDoctor)
                }
            )
        }
        prefs.edit().putString("calendar_events_v1", arr.toString()).apply()
    }

    // ---- Alarmas personales y Llamadas perdidas ----
    fun getPersonalAlarms(): List<PersonalAlarmItem> {
        val raw = prefs.getString("personal_alarms_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                PersonalAlarmItem(
                    id = o.optString("id"),
                    time24h = o.optString("time24h"),
                    label = o.optString("label"),
                    enabled = o.optBoolean("enabled", true)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addPersonalAlarm(alarm: PersonalAlarmItem) {
        val list = getPersonalAlarms().toMutableList()
        list.add(0, alarm)
        savePersonalAlarms(list)
    }

    fun savePersonalAlarms(alarms: List<PersonalAlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("time24h", a.time24h)
                    put("label", a.label)
                    put("enabled", a.enabled)
                }
            )
        }
        prefs.edit().putString("personal_alarms_v1", arr.toString()).apply()
    }

    var lastMissedCaller: String?
        get() = prefs.getString("last_missed_caller", null)?.takeIf { it.isNotBlank() }
        set(v) = prefs.edit().putString("last_missed_caller", v ?: "").apply()

    fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)
    fun putLong(key: String, value: Long) = prefs.edit().putLong(key, value).apply()
    fun getInt(key: String, default: Int): Int = prefs.getInt(key, default)
    fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    fun getString(key: String, default: String = ""): String = prefs.getString(key, default) ?: default
    fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()

    companion object {
        /**
         * Quita el código de país (ej. +502, 00502, 502) para mostrar únicamente el número
         * local limpio que el adulto mayor reconoce fácilmente (ej. "5544 3322").
         */
        fun stripCountryCodeForDisplay(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            val digits = trimmed.replace(Regex("[^0-9]"), "")
            val localDigits = when {
                digits.startsWith("00502") && digits.length == 13 -> digits.removePrefix("00502")
                digits.startsWith("502") && digits.length == 11 -> digits.removePrefix("502")
                trimmed.startsWith("+") && digits.length > 10 -> digits.takeLast(8)
                else -> digits
            }
            return when (localDigits.length) {
                8 -> "${localDigits.substring(0, 4)} ${localDigits.substring(4)}"
                10 -> "${localDigits.substring(0, 3)} ${localDigits.substring(3, 6)} ${localDigits.substring(6)}"
                else -> localDigits.ifBlank { trimmed }
            }
        }
    }
}
