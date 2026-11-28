package com.agetech.malli.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.HabitLearner
import com.agetech.malli.ui.theme.MalliColors

/**
 * Pantalla Principal de MALLI 1.0 (100% responsiva para letras grandes del sistema, 2 páginas equilibradas).
 * - Protección silenciosa en segundo plano (sin avisos ni contadores arriba).
 * - Página 1: Llamar / Video, WhatsApp, Tomar Foto, Ver Fotos, YouTube Música, Mi Doctor
 * - Página 2: ¿Dónde estoy? (ancha) + Calendario, Buscar en Google, Contraseñas, Aplicaciones,
 *             Bocina o Audífonos, Lupa con Luz, Mensajes SMS, Messenger
 */
@Composable
fun HomeLauncherScreen(
    fontBump: Float,
    blockedCount: Int,
    brightnessPercent: Int,
    volumePercent: Int,
    speakerOn: Boolean,
    latestRecord: ClinicalRecord?,
    missedCaller: String?,
    habitSuggestion: HabitLearner.ProactiveSuggestion?,
    onAcceptHabit: (HabitLearner.ProactiveSuggestion) -> Unit,
    onDismissHabit: (String) -> Unit,
    onReturnMissedCall: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    var page by remember { mutableIntStateOf(1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Medidores claros (adaptativos para que nunca se corten)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MeterChip("☀️ $brightnessPercent%", Modifier.weight(1f).fillMaxHeight(), fontBump)
            MeterChip("🔊 $volumePercent%", Modifier.weight(1f).fillMaxHeight(), fontBump)
            MeterChip(if (speakerOn) "📢 Altavoz: SÍ" else "📢 Altavoz: No", Modifier.weight(1.2f).fillMaxHeight(), fontBump)
        }

        // Aviso de llamada perdida si existe
        if (!missedCaller.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MalliColors.WarnBg),
                border = BorderStroke(1.5.dp, MalliColors.WarnBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "📞 Tienes una llamada no contestada de $missedCaller",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.WarnInk
                    )
                    Button(
                        onClick = { onReturnMissedCall(missedCaller) },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Devolver llamada ahora", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // Sugerencia proactiva amable por hábitos (máx. 1 a la vez)
        if (habitSuggestion != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MalliColors.HabitBg),
                border = BorderStroke(1.5.dp, MalliColors.HabitBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        habitSuggestion.message,
                        fontSize = (15f * fontBump).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MalliColors.HabitInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onAcceptHabit(habitSuggestion) },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.2f).fillMaxHeight().heightIn(min = 46.dp)
                        ) {
                            Text("✅ Sí, por favor", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                        OutlinedButton(
                            onClick = { onDismissHabit(habitSuggestion.id) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.85f).fillMaxHeight().heightIn(min = 46.dp)
                        ) {
                            Text("Ahora no", color = MalliColors.Navy, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        // Próxima medicina validada
        if (latestRecord != null && latestRecord.medications.isNotEmpty()) {
            val med = latestRecord.medications.first()
            val intact = ClinicalRecord.verifyLocalSeal(latestRecord)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("💊 Próxima medicina", fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                        Surface(
                            color = if (latestRecord.syncStatus == "server_verified") MalliColors.SafeBg else MalliColors.WarnBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (!intact) "Revisar" else if (latestRecord.syncStatus == "server_verified") "Respaldada" else "En tu teléfono",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (latestRecord.syncStatus == "server_verified") MalliColors.SafeInk else MalliColors.WarnInk,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = if (intact) "${med.name} ${med.dose} — ${med.schedule24h.joinToString(" y ")}" else "Consulta tu receta con tu doctor",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                    Text(
                        text = "${med.instructions.ifBlank { "Indicación médica" }} · ${latestRecord.validatedBy.doctorName}",
                        fontSize = (14f * fontBump).sp,
                        color = MalliColors.InkMuted
                    )
                }
            }
        }

        // Cuadrícula de Aplicaciones Grandes (2 páginas, filas con altura intrínseca que nunca recortan texto)
        if (page == 1) {
            TileRow(
                left = {
                    MalliAppTile("Llamar / Video", Icons.Filled.Call, MalliColors.BadgeCallsBg, MalliColors.BadgeCallsFg, fontBump) {
                        onNavigate("calls")
                    }
                },
                right = {
                    MalliAppTile("WhatsApp", Icons.Filled.Chat, MalliColors.BadgeWaBg, MalliColors.BadgeWaFg, fontBump) {
                        onNavigate("whatsapp_bridge")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile("Tomar Foto", Icons.Filled.PhotoCamera, MalliColors.BadgeCamBg, MalliColors.BadgeCamFg, fontBump) {
                        onNavigate("camera")
                    }
                },
                right = {
                    MalliAppTile("Ver Fotos", Icons.Filled.PhotoLibrary, MalliColors.BadgePhotoBg, MalliColors.BadgePhotoFg, fontBump) {
                        onNavigate("photos")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile("YouTube Música", Icons.Filled.PlayCircle, MalliColors.BadgeYtBg, MalliColors.BadgeYtFg, fontBump) {
                        onNavigate("music")
                    }
                },
                right = {
                    MalliAppTile("Mi Doctor", Icons.Filled.MedicalServices, MalliColors.BadgeDocBg, MalliColors.BadgeDocFg, fontBump) {
                        onNavigate("doctor")
                    }
                }
            )
        } else {
            // Página 2: Tarjeta ancha de Ubicación + 8 cuadros simétricos
            Card(
                onClick = { onNavigate("location") },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = MalliColors.BadgeLocBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MalliColors.BadgeLocFg, modifier = Modifier.size(28.dp))
                        }
                    }
                    Text(
                        "¿Dónde estoy? / Regresar a Casa",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            TileRow(
                left = {
                    MalliAppTile("Calendario y Alarmas", Icons.Filled.CalendarMonth, MalliColors.BadgeCalBg, MalliColors.BadgeCalFg, fontBump) {
                        onNavigate("calendar")
                    }
                },
                right = {
                    MalliAppTile("Buscar en Google", Icons.Filled.Search, MalliColors.BadgeGoogleBg, MalliColors.BadgeGoogleFg, fontBump) {
                        onNavigate("google")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile("Contraseñas", Icons.Filled.Key, MalliColors.BadgePassBg, MalliColors.BadgePassFg, fontBump) {
                        onNavigate("passwords")
                    }
                },
                right = {
                    MalliAppTile("Aplicaciones", Icons.Filled.Apps, MalliColors.BadgeAppsBg, MalliColors.BadgeAppsFg, fontBump) {
                        onNavigate("appstore")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile("Bocina o Audífonos", Icons.Filled.Speaker, MalliColors.BadgeSpkBg, MalliColors.BadgeSpkFg, fontBump) {
                        onNavigate("speaker")
                    }
                },
                right = {
                    MalliAppTile("Lupa con Luz", Icons.Filled.ZoomIn, MalliColors.BadgeMagBg, MalliColors.BadgeMagFg, fontBump) {
                        onNavigate("magnifier")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile("Mensajes SMS", Icons.Filled.Sms, MalliColors.BadgeSmsBg, MalliColors.BadgeSmsFg, fontBump) {
                        onNavigate("sms_bridge")
                    }
                },
                right = {
                    MalliAppTile("Messenger", Icons.Filled.Forum, MalliColors.BadgeMsgrBg, MalliColors.BadgeMsgrFg, fontBump) {
                        onNavigate("messenger_bridge")
                    }
                }
            )
        }

        // Botón grande explícito para alternar Página 1 / Página 2
        FilledTonalButton(
            onClick = { page = if (page == 1) 2 else 1 },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) {
            Text(
                text = if (page == 1) "➡️ Ver más herramientas (Página 2 de 2)" else "⬅️ Volver a las principales (Página 1 de 2)",
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Navy,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MeterChip(text: String, modifier: Modifier, fontBump: Float) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MalliColors.Border),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
            Text(
                text = text,
                fontSize = (12.5f * fontBump).sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TileRow(left: @Composable RowScope.() -> Unit, right: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        left()
        right()
    }
}

@Composable
private fun RowScope.MalliAppTile(
    label: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    fontBump: Float,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MalliColors.Border),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .heightIn(min = 112.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(color = badgeBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(46.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                fontSize = (15.5f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = (19f * fontBump).sp,
                maxLines = 3
            )
        }
    }
}
