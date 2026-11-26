package com.agetech.malli.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.CalendarEventItem
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Calendario Simplificado (Hoy / Mañana / Esta semana) + Avisador rápido de cocina (5 / 15 / 30 min).
 */
@Composable
fun CalendarSimpleScreen(
    fontBump: Float,
    events: List<CalendarEventItem>,
    initialTimerSeconds: Int,
    onAddEvent: (CalendarEventItem) -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var timerSeconds by remember(initialTimerSeconds) { mutableIntStateOf(initialTimerSeconds) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(timerSeconds) {
        if (timerSeconds > 0) {
            delay(1000L)
            timerSeconds -= 1
            if (timerSeconds == 0) {
                onSpeak("Atención: ya se cumplió el tiempo de tu aviso en la cocina.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("📅 Mi Calendario y Avisos", fontBump, onBack, onHelp)

        // Avisador rápido de cocina
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⏱️ Aviso rápido (cocina o descanso)", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                if (timerSeconds > 0) {
                    val m = timerSeconds / 60
                    val s = timerSeconds % 60
                    Text(
                        text = "Faltan %02d:%02d minutos".format(m, s),
                        fontSize = (22f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Teal
                    )
                    OutlinedButton(
                        onClick = { timerSeconds = 0 },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Detener aviso", fontWeight = FontWeight.Bold, color = MalliColors.Crimson)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 30).forEach { mins ->
                            OutlinedButton(
                                onClick = {
                                    timerSeconds = mins * 60
                                    onSpeak("Listo, te avisaré en $mins minutos.")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Text("$mins min", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(54.dp)
            ) {
                Text("+ Anotar cita", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val summary = if (events.isEmpty()) {
                        "No tienes citas anotadas para esta semana."
                    } else {
                        events.take(4).joinToString(". ") { "${it.dayGroup} a las ${it.time24h}: ${it.title}" }
                    }
                    onSpeak(summary)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(54.dp)
            ) {
                Text("🔊 Escuchar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            }
        }

        listOf("Hoy", "Mañana", "Esta semana").forEach { group ->
            val groupItems = events.filter { it.dayGroup == group }
            Text(group, fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            if (groupItems.isEmpty()) {
                Text("Sin pendientes anotados para $group.", fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
            } else {
                groupItems.forEach { ev ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (ev.isDoctor) MalliColors.SafeBg else MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.5.dp, if (ev.isDoctor) MalliColors.SafeBorder else MalliColors.Border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${if (ev.isDoctor) "🩺" else "📌"} ${ev.time24h} · ${ev.title}",
                                fontSize = (17f * fontBump).sp,
                                fontWeight = FontWeight.Bold,
                                color = MalliColors.Ink
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var day by remember { mutableStateOf("Mañana") }
        var time by remember { mutableStateOf("10:00") }
        var isDoc by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Anotar cita o evento", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("¿Qué tienes que hacer?") }, singleLine = true)
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Hora (ej. 10:00)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Hoy", "Mañana", "Esta semana").forEach { opt ->
                            FilterChip(selected = day == opt, onClick = { day = opt }, label = { Text(opt) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(checked = isDoc, onCheckedChange = { isDoc = it })
                        Text("Es una cita médica", modifier = Modifier.padding(top = 12.dp))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddEvent(CalendarEventItem(UUID.randomUUID().toString(), day, time.ifBlank { "10:00" }, title.trim(), isDoc))
                            showAddDialog = false
                            onSpeak("Anotado para $day: $title.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
