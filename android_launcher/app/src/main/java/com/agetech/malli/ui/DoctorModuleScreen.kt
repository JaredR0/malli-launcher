package com.agetech.malli.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.DoctorValidation
import com.agetech.malli.data.MedicalProfile
import com.agetech.malli.data.MedicationItem
import com.agetech.malli.data.QrCodeEncoder
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import java.time.Instant
import java.util.UUID

/**
 * Módulo "Mi Doctor" (Capa Nivel 1 - Arquitectura Offline-First):
 * - Muestra recetas activas verificadas con su sello local.
 * - Formulario directo en el teléfono para que el médico capture receta de 1 o varias medicinas sin internet.
 * - Alternativa secundaria al pie: Código QR escaneable (ISO/IEC 18004) para el portal médico de computadora.
 */
@Composable
fun DoctorModuleScreen(
    fontBump: Float,
    records: List<ClinicalRecord>,
    portalBaseUrl: String,
    onSaveDoctorRecord: (ClinicalRecord) -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var showForm by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    var doctorName by remember { mutableStateOf("") }
    var licenseId by remember { mutableStateOf("") }
    var bloodType by remember { mutableStateOf("O+") }
    var allergiesText by remember { mutableStateOf("") }
    var conditionsText by remember { mutableStateOf("") }
    var dietText by remember { mutableStateOf("") }
    var medDrafts by remember {
        mutableStateOf(
            listOf(MedDraft("", "", "08:00", ""))
        )
    }
    var formError by remember { mutableStateOf<String?>(null) }

    val qrSessionUrl = remember(portalBaseUrl, records) {
        val cleanBase = portalBaseUrl.trim().let { raw ->
            if (raw.isBlank() || raw.contains("127.0.0.1") || raw.contains("localhost")) {
                "https://jaredr0.github.io/malli-launcher/receta"
            } else {
                raw.trimEnd('/')
            }
        }
        val latest = records.firstOrNull()
        if (latest == null) {
            "$cleanBase/"
        } else {
            val doc = latest.validatedBy.doctorName.take(20)
            val blood = latest.medicalProfile.bloodType.take(5)
            val allergy = latest.medicalProfile.allergies.firstOrNull().orEmpty().take(16)
            val medSummary = latest.medications.take(2).joinToString(",") {
                "${it.name.take(12)} ${it.schedule24h.firstOrNull().orEmpty()}"
            }.take(34)
            val params = buildList {
                if (doc.isNotBlank()) add("d=${Uri.encode(doc)}")
                if (blood.isNotBlank()) add("s=${Uri.encode(blood)}")
                if (allergy.isNotBlank()) add("a=${Uri.encode(allergy)}")
                if (medSummary.isNotBlank()) add("m=${Uri.encode(medSummary)}")
            }.joinToString("&")
            val candidate = if (params.isNotBlank()) "$cleanBase/?$params" else "$cleanBase/"
            if (candidate.toByteArray(Charsets.UTF_8).size <= 130) candidate else "$cleanBase/?s=${Uri.encode(blood)}"
        }
    }
    val qrMatrix = remember(qrSessionUrl) { QrCodeEncoder.encode(qrSessionUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🩺 Mi Doctor y Recetas", fontBump, onBack, onHelp)

        // Resumen de recetas activas
        if (records.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Todavía no hay una receta médica cargada.",
                    fontSize = (16f * fontBump).sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            records.take(3).forEach { rec ->
                val intact = ClinicalRecord.verifyLocalSeal(rec)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, if (intact) MalliColors.SafeBorder else MalliColors.DangerBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                rec.validatedBy.doctorName,
                                fontSize = (18f * fontBump).sp,
                                fontWeight = FontWeight.Bold,
                                color = MalliColors.Navy
                            )
                            Surface(
                                color = if (intact) MalliColors.SafeBg else MalliColors.DangerBg,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (intact) "Verificada" else "Revisar",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (intact) MalliColors.SafeInk else MalliColors.DangerInk,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            "Cédula: ${rec.validatedBy.licenseId} · Sangre: ${rec.medicalProfile.bloodType}",
                            fontSize = (14f * fontBump).sp,
                            color = MalliColors.InkMuted
                        )
                        if (rec.medicalProfile.allergies.isNotEmpty()) {
                            Text(
                                "Alergias: ${rec.medicalProfile.allergies.joinToString(", ")}",
                                fontSize = (15f * fontBump).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MalliColors.DangerInk
                            )
                        }
                        rec.medications.forEach { med ->
                            Surface(
                                color = MalliColors.ScreenBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        "💊 ${med.name} (${med.dose})",
                                        fontSize = (16f * fontBump).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MalliColors.Navy
                                    )
                                    Text(
                                        "Horarios: ${med.schedule24h.joinToString(" y ")}",
                                        fontSize = (15f * fontBump).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MalliColors.Teal
                                    )
                                    if (med.instructions.isNotBlank()) {
                                        Text(med.instructions, fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { showForm = !showForm },
            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
        ) {
            Text(
                if (showForm) "Ocultar formulario del médico" else "🩺 Soy el Médico: Cargar receta en este teléfono",
                fontSize = (16f * fontBump).sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (showForm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Captura médica directa (funciona incluso sin internet)",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                    OutlinedTextField(value = doctorName, onValueChange = { doctorName = it }, label = { Text("Nombre completo del médico") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = licenseId, onValueChange = { licenseId = it }, label = { Text("Cédula profesional / Colegiado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bloodType, onValueChange = { bloodType = it }, label = { Text("Tipo de sangre (ej. O+, A+)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = allergiesText, onValueChange = { allergiesText = it }, label = { Text("Alergias (separadas por coma)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = conditionsText, onValueChange = { conditionsText = it }, label = { Text("Diagnósticos (separados por coma)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dietText, onValueChange = { dietText = it }, label = { Text("Indicaciones de dieta (separadas por coma)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Text("Medicamentos recetados:", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    medDrafts.forEachIndexed { idx, draft ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MalliColors.ScreenBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Medicina #${idx + 1}", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                                OutlinedTextField(
                                    value = draft.name,
                                    onValueChange = { v -> medDrafts = medDrafts.toMutableList().also { it[idx] = draft.copy(name = v) } },
                                    label = { Text("Nombre del medicamento") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draft.dose,
                                    onValueChange = { v -> medDrafts = medDrafts.toMutableList().also { it[idx] = draft.copy(dose = v) } },
                                    label = { Text("Dosis (ej. 50 mg)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draft.times,
                                    onValueChange = { v -> medDrafts = medDrafts.toMutableList().also { it[idx] = draft.copy(times = v) } },
                                    label = { Text("Horarios HH:MM separados por coma (ej. 08:00, 20:00)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draft.instructions,
                                    onValueChange = { v -> medDrafts = medDrafts.toMutableList().also { it[idx] = draft.copy(instructions = v) } },
                                    label = { Text("Indicaciones (ej. Con desayuno)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { medDrafts = medDrafts + MedDraft("", "", "08:00", "") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Agregar otra medicina a esta receta", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }

                    if (formError != null) {
                        Text(formError!!, color = MalliColors.DangerInk, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (doctorName.isBlank() || licenseId.isBlank()) {
                                formError = "Por favor escribe el nombre del médico y su cédula."
                                return@Button
                            }
                            val parsedMeds = medDrafts.mapIndexedNotNull { i, d ->
                                if (d.name.isBlank()) return@mapIndexedNotNull null
                                val times = d.times.split(",").map { it.trim() }.filter { ClinicalRecord.isValidTime24h(it) }
                                if (times.isEmpty()) {
                                    formError = "Usa formato de hora 24h como 08:00 o 20:00 en ${d.name}."
                                    return@Button
                                }
                                MedicationItem(
                                    medId = "med_${i + 1}",
                                    name = d.name.trim(),
                                    dose = d.dose.trim().ifBlank { "1 tableta" },
                                    schedule24h = times,
                                    instructions = d.instructions.trim()
                                )
                            }
                            if (parsedMeds.isEmpty()) {
                                formError = "Agrega al menos un medicamento válido."
                                return@Button
                            }
                            formError = null
                            val newRecord = ClinicalRecord(
                                validatedBy = DoctorValidation(
                                    doctorName = doctorName.trim(),
                                    licenseId = licenseId.trim(),
                                    timestamp = Instant.now().toString()
                                ),
                                medicalProfile = MedicalProfile(
                                    bloodType = bloodType.trim().ifBlank { "O+" },
                                    conditions = splitCommaList(conditionsText),
                                    allergies = splitCommaList(allergiesText),
                                    dietRules = splitCommaList(dietText)
                                ),
                                medications = parsedMeds
                            )
                            onSaveDoctorRecord(newRecord)
                            showForm = false
                            onSpeak("Receta guardada y protegida. Programé los avisos de tus medicinas.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) {
                        Text("✅ Guardar receta y activar recordatorios", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Código QR público de la receta (funciona desde cualquier cámara de teléfono)
        OutlinedButton(
            onClick = { showQr = !showQr },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(
                if (showQr) "Ocultar Código QR de mi receta" else "📱 Mostrar Código QR de mi receta médica",
                fontWeight = FontWeight.Bold,
                color = MalliColors.Navy
            )
        }

        if (showQr) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "El médico puede escanear este código con su teléfono o tableta:",
                        fontSize = (14f * fontBump).sp,
                        color = MalliColors.InkMuted
                    )
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cell = size.width / qrMatrix.size
                            for (r in 0 until qrMatrix.size) {
                                for (c in 0 until qrMatrix.size) {
                                    if (qrMatrix.modules[r][c]) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell + 0.5f, cell + 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(qrSessionUrl, fontSize = 12.sp, color = MalliColors.InkMuted)
                }
            }
        }
    }
}

private data class MedDraft(
    val name: String,
    val dose: String,
    val times: String,
    val instructions: String
)

private fun splitCommaList(raw: String): List<String> =
    raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
