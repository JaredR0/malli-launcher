package com.agetech.malli.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.CalendarEventItem
import com.agetech.malli.data.PersonalAlarmItem
import com.agetech.malli.system.MedicationAlarmReceiver
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Calendario, Alarmas, Temporizador, Cronómetro y Recordatorios de MALLI 1.0.
 * Todo aviso (alarma, temporizador, recordatorio o pastilla) suena con tono claro,
 * se silencia automáticamente al levantar el teléfono, dice qué es en voz alta
 * y mantiene el mensaje fijo en pantalla hasta confirmarlo.
 */
@Composable
fun CalendarSimpleScreen(
    fontBump: Float,
    events: List<CalendarEventItem>,
    alarms: List<PersonalAlarmItem>,
    initialTimerSeconds: Int,
    onAddEvent: (CalendarEventItem) -> Unit,
    onAddAlarm: (hour24: Int, minute: Int, label: String) -> Unit,
    onStartTimedAlert: (minutes: Int, title: String) -> Unit,
    onTriggerPersistentAlert: (PersistentAlertPayload) -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var timerSeconds by remember(initialTimerSeconds) { mutableIntStateOf(initialTimerSeconds) }
    var stopwatchRunning by remember { mutableStateOf(false) }
    var stopwatchSeconds by remember { mutableIntStateOf(0) }

    var showAddEventDialog by remember { mutableStateOf(false) }
    var showAddAlarmDialog by remember { mutableStateOf(false) }

    // Cuenta regresiva del temporizador: al llegar a 0 abre la alerta persistente con sonido + levantar para silenciar
    LaunchedEffect(timerSeconds) {
        if (timerSeconds > 0) {
            delay(1000L)
            timerSeconds -= 1
            if (timerSeconds == 0) {
                onTriggerPersistentAlert(
                    PersistentAlertPayload(
                        kind = MedicationAlarmReceiver.KIND_TIMER,
                        title = "Se cumplió el tiempo de tu aviso",
                        subtitle = "Revisa tu cocina, comida o descanso.",
                        timeLabel = "Ahora",
                        spokenMessage = "Se cumplió el tiempo de tu aviso. Por favor revisa lo que tenías pendiente."
                    )
                )
            }
        }
    }

    // Cronómetro sencillo (segundos transcurridos)
    LaunchedEffect(stopwatchRunning) {
        while (stopwatchRunning) {
            delay(1000L)
            stopwatchSeconds += 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("📅 Calendario, Alarmas y Reloj", fontBump, onBack, onHelp)

        // 1. Mis Alarmas personales
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⏰ Mis Alarmas", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                Text(
                    "Al sonar, solo levanta el teléfono: el tono se apaga solo, MALLI te dice qué es y el mensaje queda en pantalla.",
                    fontSize = (14f * fontBump).sp,
                    color = MalliColors.InkMuted
                )
                if (alarms.isEmpty()) {
                    Text("No tienes alarmas programadas todavía.", fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                } else {
                    alarms.take(5).forEach { al ->
                        Surface(
                            color = MalliColors.ScreenBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "⏰ ${al.time24h} · ${al.label}",
                                    fontSize = (16f * fontBump).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MalliColors.Navy
                                )
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddAlarmDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.2f).heightIn(min = 52.dp)
                    ) {
                        Text("+ Poner alarma", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onTriggerPersistentAlert(
                                PersistentAlertPayload(
                                    kind = MedicationAlarmReceiver.KIND_MEDICATION,
                                    title = "Losartán (50 mg)",
                                    subtitle = "Tomar después de comer · Prueba de aviso",
                                    timeLabel = "08:00",
                                    spokenMessage = "Es hora de tu pastilla Losartán, 50 miligramos, de las 8 de la mañana. Tomar después de comer."
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text("🔔 Probar aviso", fontWeight = FontWeight.Bold, color = MalliColors.Teal)
                    }
                }
            }
        }

        // 2. Temporizador rápido (cocina / descanso)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⏱️ Temporizador (cocina o descanso)", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                if (timerSeconds > 0) {
                    val m = timerSeconds / 60
                    val s = timerSeconds % 60
                    Text(
                        text = "Faltan %02d:%02d minutos".format(m, s),
                        fontSize = (24f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Teal
                    )
                    OutlinedButton(
                        onClick = { timerSeconds = 0 },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Detener temporizador", fontWeight = FontWeight.Bold, color = MalliColors.Crimson)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 30).forEach { mins ->
                            OutlinedButton(
                                onClick = {
                                    timerSeconds = mins * 60
                                    onStartTimedAlert(mins, "Aviso de $mins minutos")
                                    onSpeak("Listo, te avisaré en $mins minutos. Cuando suene, solo levanta el teléfono para apagarlo.")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            ) {
                                Text("$mins min", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            }
                        }
                    }
                }
            }
        }

        // 3. Cronómetro simple
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⏱️ Cronómetro", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                val swM = stopwatchSeconds / 60
                val swS = stopwatchSeconds % 60
                Text(
                    text = "%02d:%02d".format(swM, swS),
                    fontSize = (30f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            stopwatchRunning = !stopwatchRunning
                            onSpeak(if (stopwatchRunning) "Cronómetro iniciado." else "Cronómetro en pausa.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (stopwatchRunning) MalliColors.Navy else MalliColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Text(if (stopwatchRunning) "⏸️ Pausar" else "▶️ Iniciar", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            stopwatchRunning = false
                            stopwatchSeconds = 0
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Text("🔄 Reiniciar", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                }
            }
        }

        // 4. Citas y Recordatorios
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showAddEventDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 54.dp)
            ) {
                Text("+ Recordatorio", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val summary = if (events.isEmpty()) {
                        "No tienes citas ni recordatorios anotados."
                    } else {
                        events.take(4).joinToString(". ") { "${it.dayGroup} a las ${it.time24h}: ${it.title}" }
                    }
                    onSpeak(summary)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 54.dp)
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

    if (showAddAlarmDialog) {
        var hourText by remember { mutableStateOf("07") }
        var minText by remember { mutableStateOf("30") }
        var labelText by remember { mutableStateOf("Despertar y tomar agua") }
        AlertDialog(
            onDismissRequest = { showAddAlarmDialog = false },
            title = { Text("⏰ Poner nueva alarma", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { if (it.length <= 2) hourText = it.filter(Char::isDigit) },
                            label = { Text("Hora (00-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minText,
                            onValueChange = { if (it.length <= 2) minText = it.filter(Char::isDigit) },
                            label = { Text("Min (00-59)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text("¿Para qué es la alarma?") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 7
                        val m = minText.toIntOrNull()?.coerceIn(0, 59) ?: 0
                        onAddAlarm(h, m, labelText.trim().ifBlank { "Tu alarma" })
                        showAddAlarmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar alarma", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAlarmDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showAddEventDialog) {
        var title by remember { mutableStateOf("") }
        var day by remember { mutableStateOf("Hoy") }
        var time by remember { mutableStateOf("10:00") }
        var isDoc by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddEventDialog = false },
            title = { Text("📌 Anotar recordatorio o cita", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("¿Qué te recuerdo?") }, singleLine = true)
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
                            showAddEventDialog = false
                            onSpeak("Recordatorio anotado para $day: $title.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddEventDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
