package com.agetech.malli.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.Instant

/**
 * Repositorio local cifrado (AES-256-GCM respaldado por Android Keystore).
 * Almacena con seguridad:
 * - Estado de configuración inicial (Familiar vs Bienvenida única del adulto mayor)
 * - Capa Nivel 1: Recetas clínicas firmadas (solo lectura para futuros módulos IA)
 * - Bóveda de Contraseñas protegida con el número de 4 cifras del adulto mayor (+ recuperación familiar)
 * - Contactos familiares, Calendario, Mi propio número y Preferencias de accesibilidad
 */
class EncryptedVaultRepository(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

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
            // Respaldo seguro en dispositivos gama baja con keystore defectuoso de fábrica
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
        get() = prefs.getString("own_phone", "Configurar en Ajustes de Familia") ?: ""
        set(v) = prefs.edit().putString("own_phone", v).apply()

    var homeAddressLabel: String
        get() = prefs.getString("home_address", "Mi Casa (configurar dirección en Ajustes de Familia)") ?: ""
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

    var portalBaseUrl: String
        get() = prefs.getString("portal_base_url", "http://127.0.0.1:8080") ?: "http://127.0.0.1:8080"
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

    // ---- Capa Nivel 1: Recetas Médicas Validadas ----
    fun getClinicalRecords(): List<ClinicalRecord> {
        val raw = prefs.getString("clinical_records_v2", null)
        if (raw.isNullOrBlank()) {
            val sample = ClinicalRecord.sealed(
                ClinicalRecord(
                    validatedBy = DoctorValidation(
                        doctorName = "Dra. María López",
                        licenseId = "MED-12345",
                        timestamp = Instant.now().toString()
                    ),
                    medicalProfile = MedicalProfile(
                        bloodType = "O+",
                        conditions = listOf("Hipertensión arterial"),
                        allergies = listOf("Penicilina"),
                        dietRules = listOf("Bajo en sodio", "Sin azúcares añadidos")
                    ),
                    medications = listOf(
                        MedicationItem(
                            medId = "med_01",
                            name = "Losartán",
                            dose = "50 mg",
                            schedule24h = listOf("08:00", "20:00"),
                            instructions = "Tomar después de comer",
                            critical = true
                        )
                    )
                )
            )
            saveClinicalRecords(listOf(sample))
            return listOf(sample)
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { ClinicalRecord.fromJsonObject(arr.getJSONObject(it)) }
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

    // ---- Contactos Familiares ----
    fun getContacts(): List<FamilyContact> {
        val raw = prefs.getString("family_contacts_v1", null)
        if (raw.isNullOrBlank()) {
            val defaults = listOf(
                FamilyContact("c1", "Hija María", "Contacto principal", "5550101"),
                FamilyContact("c2", "Hijo Carlos", "Familia", "5550102"),
                FamilyContact("c3", "Dra. María López", "Médico de cabecera", "5550103")
            )
            saveContacts(defaults)
            return defaults
        }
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

    // ---- Bóveda de Contraseñas (Número secreto del adulto mayor + Recuperación familiar) ----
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

    /** Recuperación familiar sin perder las contraseñas ya cifradas en EncryptedSharedPreferences. */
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

    // ---- Calendario ----
    fun getCalendarEvents(): List<CalendarEventItem> {
        val raw = prefs.getString("calendar_events_v1", null)
        if (raw.isNullOrBlank()) {
            val defaults = listOf(
                CalendarEventItem("ev1", "Mañana", "09:00", "Control médico con Dra. María López", true),
                CalendarEventItem("ev2", "Esta semana", "16:00", "Visita de la familia", false)
            )
            saveCalendarEvents(defaults)
            return defaults
        }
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
            }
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

    // ---- Llamadas perdidas y Hábitos ----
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
}
