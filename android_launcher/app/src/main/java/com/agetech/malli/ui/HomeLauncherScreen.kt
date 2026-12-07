package com.agetech.malli.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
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

        // Cuadrícula de Aplicaciones Grandes con íconos reales del teléfono (WhatsApp, Messenger, YouTube, Google, etc.)
        if (page == 1) {
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Llamar / Teléfono",
                        fallbackIcon = Icons.Filled.Call,
                        badgeBg = Color(0xFF16A34A),
                        badgeFg = Color.White,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.google.android.dialer",
                            "com.samsung.android.dialer",
                            "com.android.contacts",
                            "com.miui.contacts"
                        )
                    ) {
                        onNavigate("calls")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "WhatsApp",
                        fallbackIcon = Icons.Filled.Call,
                        badgeBg = Color(0xFF25D366),
                        badgeFg = Color.White,
                        fontBump = fontBump,
                        candidatePackages = listOf("com.whatsapp", "com.whatsapp.w4b")
                    ) {
                        onNavigate("whatsapp_bridge")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Messenger",
                        fallbackIcon = Icons.Filled.Bolt,
                        badgeBg = Color(0xFF0084FF),
                        badgeFg = Color.White,
                        fontBump = fontBump,
                        candidatePackages = listOf("com.facebook.orca", "com.facebook.mlite")
                    ) {
                        onNavigate("messenger_bridge")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "Tomar Foto",
                        fallbackIcon = Icons.Filled.PhotoCamera,
                        badgeBg = MalliColors.BadgeCamBg,
                        badgeFg = MalliColors.BadgeCamFg,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.android.camera",
                            "com.sec.android.app.camera",
                            "com.google.android.GoogleCamera"
                        )
                    ) {
                        onNavigate("camera")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Ver Fotos",
                        fallbackIcon = Icons.Filled.PhotoLibrary,
                        badgeBg = MalliColors.BadgePhotoBg,
                        badgeFg = MalliColors.BadgePhotoFg,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.miui.gallery",
                            "com.sec.android.gallery3d",
                            "com.google.android.apps.photos"
                        )
                    ) {
                        onNavigate("photos")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "YouTube",
                        fallbackIcon = Icons.Filled.PlayArrow,
                        badgeBg = Color(0xFFFF0000),
                        badgeFg = Color.White,
                        fontBump = fontBump,
                        candidatePackages = listOf("com.google.android.youtube")
                    ) {
                        onNavigate("music")
                    }
                }
            )
        } else {
            // Página 2: Tarjeta ancha de Ubicación + 8 herramientas ordenadas con íconos reales
            Card(
                onClick = { onNavigate("location") },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 74.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RealAppIconBadge(
                        candidatePackages = listOf("com.google.android.apps.maps"),
                        fallbackIcon = Icons.Filled.LocationOn,
                        badgeBg = MalliColors.BadgeLocBg,
                        badgeFg = MalliColors.BadgeLocFg,
                        size = 50.dp
                    )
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
                    MalliAppTile(
                        label = "Mi Doctor",
                        fallbackIcon = Icons.Filled.MedicalServices,
                        badgeBg = MalliColors.BadgeDocBg,
                        badgeFg = MalliColors.BadgeDocFg,
                        fontBump = fontBump
                    ) {
                        onNavigate("doctor")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "Calendario y Alarmas",
                        fallbackIcon = Icons.Filled.CalendarMonth,
                        badgeBg = MalliColors.BadgeCalBg,
                        badgeFg = MalliColors.BadgeCalFg,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.google.android.calendar",
                            "com.xiaomi.calendar",
                            "com.samsung.android.calendar"
                        )
                    ) {
                        onNavigate("calendar")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Google",
                        fallbackIcon = Icons.Filled.Search,
                        badgeBg = Color(0xFF4285F4),
                        badgeFg = Color.White,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.google.android.googlequicksearchbox",
                            "com.android.chrome"
                        )
                    ) {
                        onNavigate("google")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "Contraseñas",
                        fallbackIcon = Icons.Filled.Key,
                        badgeBg = MalliColors.BadgePassBg,
                        badgeFg = MalliColors.BadgePassFg,
                        fontBump = fontBump
                    ) {
                        onNavigate("passwords")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Bocina o Audífonos",
                        fallbackIcon = Icons.Filled.Speaker,
                        badgeBg = MalliColors.BadgeSpkBg,
                        badgeFg = MalliColors.BadgeSpkFg,
                        fontBump = fontBump
                    ) {
                        onNavigate("speaker")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "Lupa con Luz",
                        fallbackIcon = Icons.Filled.ZoomIn,
                        badgeBg = MalliColors.BadgeMagBg,
                        badgeFg = MalliColors.BadgeMagFg,
                        fontBump = fontBump
                    ) {
                        onNavigate("magnifier")
                    }
                }
            )
            TileRow(
                left = {
                    MalliAppTile(
                        label = "Aplicaciones",
                        fallbackIcon = Icons.Filled.Apps,
                        badgeBg = MalliColors.BadgeAppsBg,
                        badgeFg = MalliColors.BadgeAppsFg,
                        fontBump = fontBump,
                        candidatePackages = listOf("com.android.vending")
                    ) {
                        onNavigate("appstore")
                    }
                },
                right = {
                    MalliAppTile(
                        label = "Mensajes SMS",
                        fallbackIcon = Icons.Filled.Sms,
                        badgeBg = MalliColors.BadgeSmsBg,
                        badgeFg = MalliColors.BadgeSmsFg,
                        fontBump = fontBump,
                        candidatePackages = listOf(
                            "com.google.android.apps.messaging",
                            "com.android.mms",
                            "com.samsung.android.messaging"
                        ),
                        fallbackCategory = Intent.CATEGORY_APP_MESSAGING
                    ) {
                        onNavigate("sms_bridge")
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
    fallbackIcon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    fontBump: Float,
    candidatePackages: List<String> = emptyList(),
    fallbackCategory: String? = null,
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
            .heightIn(min = 118.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RealAppIconBadge(
                candidatePackages = candidatePackages,
                fallbackCategory = fallbackCategory,
                fallbackIcon = fallbackIcon,
                badgeBg = badgeBg,
                badgeFg = badgeFg,
                size = 56.dp
            )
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

/**
 * Carga y dibuja el ícono oficial real instalado en el teléfono (WhatsApp, Messenger, YouTube, Google, etc.)
 * con respaldo nítido de marca si esa aplicación aún no está instalada.
 */
@Composable
internal fun RealAppIconBadge(
    candidatePackages: List<String>,
    fallbackIcon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    size: Dp = 54.dp,
    fallbackCategory: String? = null
) {
    val context = LocalContext.current
    val realIconBitmap = remember(candidatePackages, fallbackCategory) {
        loadRealInstalledAppIcon(context, candidatePackages, fallbackCategory)
    }

    if (realIconBitmap != null) {
        Image(
            bitmap = realIconBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp))
        )
    } else {
        Surface(color = badgeBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(size)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(fallbackIcon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(size * 0.56f))
            }
        }
    }
}

private fun loadRealInstalledAppIcon(
    context: Context,
    candidatePackages: List<String>,
    fallbackCategory: String?
): ImageBitmap? {
    val pm = context.packageManager
    for (pkg in candidatePackages) {
        try {
            val drawable = pm.getApplicationIcon(pkg)
            return drawable.toBitmap(144, 144).asImageBitmap()
        } catch (_: Exception) {
        }
    }
    if (!fallbackCategory.isNullOrBlank()) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(fallbackCategory)
            val resolved = pm.resolveActivity(intent, 0)
            val drawable = resolved?.loadIcon(pm)
            if (drawable != null) {
                return drawable.toBitmap(144, 144).asImageBitmap()
            }
        } catch (_: Exception) {
        }
    }
    return null
}
