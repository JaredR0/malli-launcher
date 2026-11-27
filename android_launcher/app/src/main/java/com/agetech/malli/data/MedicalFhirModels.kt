package com.agetech.malli.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/**
 * Esquema clínico unificado agetech-fhir-lite-v2 con Doble Sello de Integridad
 * (paridad criptográfica SHA-256 canónico con portal_medico/medical_store.py).
 */
data class MedicationItem(
    val medId: String,
    val name: String,
    val dose: String,
    val schedule24h: List<String>,
    val instructions: String,
    val critical: Boolean = true
)

data class MedicalProfile(
    val bloodType: String = "O+",
    val conditions: List<String> = emptyList(),
    val allergies: List<String> = emptyList(),
    val dietRules: List<String> = emptyList()
)

data class DoctorValidation(
    val doctorName: String,
    val licenseId: String,
    val timestamp: String,
    val localIntegrityHash: String = "",
    val serverSignature: String = ""
)

data class ClinicalRecord(
    val schema: String = SCHEMA_VERSION,
    val recordUuid: String = UUID.randomUUID().toString(),
    val patientId: String = "usr_001",
    val validationOrigin: String = "in_device_doctor_form",
    val syncStatus: String = "local_sealed",
    val validatedBy: DoctorValidation,
    val medicalProfile: MedicalProfile,
    val medications: List<MedicationItem>,
    val emergencyTriggers: List<String> = listOf("Dolor de pecho", "Falta de aire", "Caída")
) {
    companion object {
        const val SCHEMA_VERSION = "agetech-fhir-lite-v2"
        private val TIME_24H_REGEX = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

        fun isValidTime24h(time: String): Boolean = TIME_24H_REGEX.matches(time.trim())

        fun sha256Hex(input: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun canonicalJsonValue(value: Any?): String = when (value) {
            null, JSONObject.NULL -> "null"
            is Boolean, is Number -> value.toString()
            is String -> JSONObject.quote(value)
            is JSONArray -> {
                val parts = (0 until value.length()).map { canonicalJsonValue(value.get(it)) }
                "[${parts.joinToString(",")}]"
            }
            is JSONObject -> {
                val sortedKeys = value.keys().asSequence().toList().sorted()
                val parts = sortedKeys.map { k -> "${JSONObject.quote(k)}:${canonicalJsonValue(value.get(k))}" }
                "{${parts.joinToString(",")}}"
            }
            else -> JSONObject.quote(value.toString())
        }

        fun computeLocalIntegrityHash(record: ClinicalRecord): String {
            val root = record.toJsonObject()
            root.remove("sync_status")
            val validated = root.optJSONObject("validated_by")
            validated?.remove("local_integrity_hash")
            validated?.remove("server_signature")
            return "sha256:${sha256Hex(canonicalJsonValue(root))}"
        }

        fun verifyLocalSeal(record: ClinicalRecord): Boolean {
            if (record.validatedBy.localIntegrityHash.isBlank()) return false
            return computeLocalIntegrityHash(record) == record.validatedBy.localIntegrityHash
        }

        fun sealed(record: ClinicalRecord): ClinicalRecord {
            val hash = computeLocalIntegrityHash(record)
            return record.copy(validatedBy = record.validatedBy.copy(localIntegrityHash = hash))
        }

        fun fromJsonObject(obj: JSONObject): ClinicalRecord {
            val valObj = obj.getJSONObject("validated_by")
            val profObj = obj.optJSONObject("medical_profile") ?: JSONObject()
            val medsArr = obj.optJSONArray("medications") ?: JSONArray()
            val meds = (0 until medsArr.length()).map { idx ->
                val m = medsArr.getJSONObject(idx)
                val schedArr = m.optJSONArray("schedule_24h") ?: JSONArray()
                val sched = (0 until schedArr.length()).map { schedArr.getString(it) }
                MedicationItem(
                    medId = m.optString("med_id", "med_${idx + 1}"),
                    name = m.optString("name", ""),
                    dose = m.optString("dose", ""),
                    schedule24h = sched,
                    instructions = m.optString("instructions", ""),
                    critical = m.optBoolean("critical", true)
                )
            }
            val trigArr = obj.optJSONArray("emergency_triggers") ?: JSONArray()
            val triggers = (0 until trigArr.length()).map { trigArr.getString(it) }

            return ClinicalRecord(
                schema = obj.optString("schema", SCHEMA_VERSION),
                recordUuid = obj.optString("record_uuid", UUID.randomUUID().toString()),
                patientId = obj.optString("patient_id", "usr_001"),
                validationOrigin = obj.optString("validation_origin", "in_device_doctor_form"),
                syncStatus = obj.optString("sync_status", "local_sealed"),
                validatedBy = DoctorValidation(
                    doctorName = valObj.optString("doctor_name", ""),
                    licenseId = valObj.optString("license_id", ""),
                    timestamp = valObj.optString("timestamp", ""),
                    localIntegrityHash = valObj.optString("local_integrity_hash", ""),
                    serverSignature = valObj.optString("server_signature", "")
                ),
                medicalProfile = MedicalProfile(
                    bloodType = profObj.optString("blood_type", "O+"),
                    conditions = jsonArrayToList(profObj.optJSONArray("conditions")),
                    allergies = jsonArrayToList(profObj.optJSONArray("allergies")),
                    dietRules = jsonArrayToList(profObj.optJSONArray("diet_rules"))
                ),
                medications = meds,
                emergencyTriggers = triggers
            )
        }

        private fun jsonArrayToList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { arr.getString(it) }
        }
    }

    fun toJsonObject(): JSONObject {
        val valObj = JSONObject().apply {
            put("doctor_name", validatedBy.doctorName)
            put("license_id", validatedBy.licenseId)
            put("timestamp", validatedBy.timestamp)
            if (validatedBy.localIntegrityHash.isNotBlank()) put("local_integrity_hash", validatedBy.localIntegrityHash)
            if (validatedBy.serverSignature.isNotBlank()) put("server_signature", validatedBy.serverSignature)
        }
        val profObj = JSONObject().apply {
            put("blood_type", medicalProfile.bloodType)
            put("conditions", JSONArray(medicalProfile.conditions))
            put("allergies", JSONArray(medicalProfile.allergies))
            put("diet_rules", JSONArray(medicalProfile.dietRules))
        }
        val medsArr = JSONArray()
        medications.forEach { m ->
            medsArr.put(
                JSONObject().apply {
                    put("med_id", m.medId)
                    put("name", m.name)
                    put("dose", m.dose)
                    put("schedule_24h", JSONArray(m.schedule24h))
                    put("instructions", m.instructions)
                    put("critical", m.critical)
                }
            )
        }
        return JSONObject().apply {
            put("schema", schema)
            put("record_uuid", recordUuid)
            put("patient_id", patientId)
            put("validation_origin", validationOrigin)
            put("sync_status", syncStatus)
            put("validated_by", valObj)
            put("medical_profile", profObj)
            put("medications", medsArr)
            put("emergency_triggers", JSONArray(emergencyTriggers))
        }
    }
}

data class FamilyContact(
    val id: String,
    val name: String,
    val role: String,
    val phone: String,
    val photoUri: String? = null
)

data class PasswordVaultItem(
    val id: String,
    val service: String,
    val username: String,
    val password: String
)

data class CalendarEventItem(
    val id: String,
    val dayGroup: String, // "Hoy", "Mañana", "Esta semana"
    val time24h: String,
    val title: String,
    val isDoctor: Boolean = false
)

data class PersonalAlarmItem(
    val id: String,
    val time24h: String, // "07:30"
    val label: String,
    val enabled: Boolean = true
)
