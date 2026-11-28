package com.agetech.malli.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.system.MedicationAlarmReceiver
import com.agetech.malli.system.PhoneLiftDetector
import com.agetech.malli.ui.theme.MalliColors

data class PersistentAlertPayload(
    val id: Long = System.currentTimeMillis(),
    val kind: String, // medication | alarm | timer | reminder
    val title: String,
    val subtitle: String,
    val timeLabel: String,
    val spokenMessage: String
)

/**
 * Pantalla persistente de Alerta (Pastillas, Alarmas, Temporizador y Recordatorios):
 * 1. Empieza a sonar con un tono cálido distinto al de llamadas.
 * 2. Detecta automáticamente con el acelerómetro cuando el adulto mayor levanta el teléfono:
 *    - Apaga el sonido al instante.
 *    - MALLI dice en voz alta exactamente qué toca (ej. "Toca la pastilla Losartán de las 08:00").
 *    - El mensaje PERMANECE FIJO en pantalla hasta que la persona toque "Ya me la tomé / Entendido".
 */
@Composable
fun PersistentAlertScreen(
    alert: PersistentAlertPayload,
    fontBump: Float,
    onSpeak: (String) -> Unit,
    onConfirmDone: () -> Unit,
    onSnooze10Min: () -> Unit
) {
    val context = LocalContext.current
    var isRinging by remember(alert.id) { mutableStateOf(true) }
    var liftedByMotion by remember(alert.id) { mutableStateOf(false) }

    fun silenceAndAnnounce(byLift: Boolean) {
        if (!isRinging) return
        isRinging = false
        liftedByMotion = byLift
        MalliRingtonePlayer.stop()
        val prefix = if (byLift) "Ya levantaste tu teléfono. " else ""
        onSpeak("$prefix${alert.spokenMessage}")
    }

    // Iniciar tono y detector físico de levantamiento mientras esta pantalla esté activa
    DisposableEffect(alert.id) {
        MalliRingtonePlayer.startAlertChime(context)
        val detector = PhoneLiftDetector(context) {
            silenceAndAnnounce(byLift = true)
        }
        detector.start()
        onDispose {
            detector.stop()
            MalliRingtonePlayer.stop()
        }
    }

    val (icon, badgeLabel, accentColor) = when (alert.kind) {
        MedicationAlarmReceiver.KIND_ALARM -> Triple("⏰", "ALARMA PROGRAMADA", MalliColors.Navy)
        MedicationAlarmReceiver.KIND_TIMER -> Triple("⏱️", "TIEMPO CUMPLIDO", MalliColors.Teal)
        MedicationAlarmReceiver.KIND_REMINDER -> Triple("📌", "RECORDATORIO", MalliColors.Navy)
        else -> Triple("💊", "HORA DE TU MEDICINA", MalliColors.Teal)
    }

    val primaryButtonText = when (alert.kind) {
        MedicationAlarmReceiver.KIND_MEDICATION -> "✅ YA ME LA TOMÉ"
        else -> "✅ ENTENDIDO (CERRAR AVISO)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MalliColors.ScreenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.5.dp, accentColor),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Estado del sonido / sensor de levantamiento
                Surface(
                    color = if (isRinging) MalliColors.WarnBg else MalliColors.SafeBg,
                    border = BorderStroke(1.5.dp, if (isRinging) MalliColors.WarnBorder else MalliColors.SafeBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isRinging) {
                            "🔔 Sonando… Levanta el teléfono para apagar el sonido y escuchar qué es."
                        } else if (liftedByMotion) {
                            "✋ Teléfono levantado: sonido silenciado. Este mensaje se queda en tu pantalla."
                        } else {
                            "🔇 Sonido silenciado. Este mensaje se queda fijo en pantalla hasta que toques abajo."
                        },
                        fontSize = (15f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRinging) MalliColors.WarnInk else MalliColors.SafeInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Text(icon, fontSize = 54.sp)

                Text(
                    text = badgeLabel,
                    fontSize = (16f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )

                if (alert.timeLabel.isNotBlank()) {
                    Surface(
                        color = MalliColors.ScreenBg,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "🕒 Hora: ${alert.timeLabel}",
                            fontSize = (18f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = MalliColors.Navy,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                Text(
                    text = alert.title,
                    fontSize = (26f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Ink,
                    textAlign = TextAlign.Center
                )

                if (alert.subtitle.isNotBlank()) {
                    Text(
                        text = alert.subtitle,
                        fontSize = (18f * fontBump).sp,
                        color = MalliColors.InkMuted,
                        textAlign = TextAlign.Center
                    )
                }

                if (isRinging) {
                    Button(
                        onClick = { silenceAndAnnounce(byLift = false) },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                    ) {
                        Text(
                            "🔇 Silenciar sonido y escuchar",
                            fontSize = (18f * fontBump).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSpeak(alert.spokenMessage) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, MalliColors.Navy),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text(
                            "🔊 Repetir en voz alta",
                            fontSize = (17f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = MalliColors.Navy
                        )
                    }
                }

                Button(
                    onClick = {
                        MalliRingtonePlayer.stop()
                        onConfirmDone()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp)
                ) {
                    Text(
                        primaryButtonText,
                        fontSize = (19f * fontBump).sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        MalliRingtonePlayer.stop()
                        onSnooze10Min()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(
                        "⏱️ Recuérdame otra vez en 10 minutos",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                }
            }
        }
    }
}
