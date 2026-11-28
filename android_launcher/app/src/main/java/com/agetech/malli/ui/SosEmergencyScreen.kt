package com.agetech.malli.ui

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.ui.theme.MalliColors
import kotlinx.coroutines.delay

/**
 * Pantalla de Emergencia / Ayuda Urgente:
 * - Sube el brillo al 100% automáticamente mientras está abierta (útil a plena luz del sol).
 * - Cuenta regresiva hablada de 12 segundos cancelable por si fue toque accidental.
 * - Muestra la Tarjeta de Datos Médicos de Emergencia (tipo de sangre, alergias y medicinas).
 * - Respeta el Modo Práctica (sosSimulationMode) para demostraciones seguras.
 */
@Composable
fun SosEmergencyScreen(
    fontBump: Float,
    simulationMode: Boolean,
    latestRecord: ClinicalRecord?,
    primaryContact: FamilyContact?,
    onSpeak: (String) -> Unit,
    onCallEmergencyNow: (phone: String, name: String) -> Unit,
    onCancelSos: () -> Unit
) {
    val context = LocalContext.current
    var secondsLeft by remember { mutableIntStateOf(12) }
    var dispatched by remember { mutableStateOf(false) }

    // Subir brillo de la ventana al 100% durante una emergencia y restaurar al salir
    DisposableEffect(Unit) {
        val act = context as? Activity
        val original = act?.window?.attributes?.screenBrightness ?: -1f
        act?.window?.attributes = act?.window?.attributes?.apply { screenBrightness = 1.0f }
        onSpeak("Tranquilo, estoy aquí contigo. En 12 segundos avisaré a tu familia. Si tocaste por error, presiona el botón azul para cancelar.")
        onDispose {
            act?.window?.attributes = act?.window?.attributes?.apply { screenBrightness = original }
        }
    }

    LaunchedEffect(secondsLeft, dispatched) {
        if (!dispatched && secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
            if (secondsLeft == 0) {
                dispatched = true
                if (simulationMode) {
                    onSpeak("Modo de práctica activo. En uso real estaría llamando ahora mismo a tu contacto principal y enviando tu ubicación.")
                } else {
                    val phone = primaryContact?.phone ?: "911"
                    val name = primaryContact?.name ?: "Emergencias"
                    onSpeak("Llamando ahora mismo a $name.")
                    onCallEmergencyNow(phone, name)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MalliColors.DangerBg),
            border = BorderStroke(2.5.dp, MalliColors.Crimson),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "🆘 AYUDA URGENTE",
                    fontSize = (24f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Crimson
                )
                if (!dispatched) {
                    Text(
                        "Llamando a ${primaryContact?.name ?: "tu familia"} en:",
                        fontSize = (18f * fontBump).sp,
                        textAlign = TextAlign.Center,
                        color = MalliColors.Ink
                    )
                    Text(
                        "$secondsLeft s",
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Crimson
                    )
                    Button(
                        onClick = onCancelSos,
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    ) {
                        Text(
                            "Estoy bien — Cancelar aviso",
                            fontSize = (19f * fontBump).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = {
                            dispatched = true
                            val phone = primaryContact?.phone ?: "911"
                            val name = primaryContact?.name ?: "Emergencias"
                            if (simulationMode) {
                                onSpeak("Prueba completada en modo seguro. No se realizó llamada real.")
                            } else {
                                onCallEmergencyNow(phone, name)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    ) {
                        Text("📞 Llamar AHORA sin esperar", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = if (simulationMode) {
                            "✅ Modo Práctica Activo: Se simuló la llamada a ${primaryContact?.name ?: "tu familia"} sin marcar a emergencias reales."
                        } else {
                            "📞 Aviso enviado a ${primaryContact?.name ?: "tu familia"}."
                        },
                        fontSize = (18f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MalliColors.SafeInk
                    )
                    Button(
                        onClick = onCancelSos,
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    ) {
                        Text("← Volver al Inicio", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Tarjeta de Datos Médicos de Emergencia para paramédicos
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "🏥 Tarjeta de Datos Médicos",
                    fontSize = (19f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
                if (latestRecord != null) {
                    Text(
                        "Tipo de sangre: ${latestRecord.medicalProfile.bloodType}",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Crimson
                    )
                    if (latestRecord.medicalProfile.allergies.isNotEmpty()) {
                        Text(
                            "Alergias: ${latestRecord.medicalProfile.allergies.joinToString(", ")}",
                            fontSize = (16f * fontBump).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MalliColors.DangerInk
                        )
                    }
                    if (latestRecord.medicalProfile.conditions.isNotEmpty()) {
                        Text(
                            "Condiciones: ${latestRecord.medicalProfile.conditions.joinToString(", ")}",
                            fontSize = (15f * fontBump).sp
                        )
                    }
                    if (latestRecord.medications.isNotEmpty()) {
                        Text(
                            "Medicinas actuales: ${latestRecord.medications.joinToString(", ") { "${it.name} ${it.dose}" }}",
                            fontSize = (15f * fontBump).sp
                        )
                    }
                } else {
                    Text("No hay datos médicos cargados todavía en Mi Doctor.", fontSize = (15f * fontBump).sp)
                }
                if (primaryContact != null) {
                    Text(
                        "Familiar principal: ${primaryContact.name} (${primaryContact.phone})",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                }
            }
        }
    }
}
