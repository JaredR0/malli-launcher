package com.agetech.malli.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
 * Pantalla Principal ESTÁTICA y 100% RESPONSIVA (CERO scroll):
 * - Inspirada en patrones de alta confianza (LazyWeb: Capital One, Amex, NYT Hub, me+).
 * - Sin barras de brillo/sonido/altavoz que quitan espacio.
 * - Todas las filas usan weight(1f) para ajustarse automáticamente a cualquier tamaño de pantalla.
 * - Botón limpio "Otra página" / "Página principal" sin exceso de texto.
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
    pinnedApps: List<Pair<String, String>>,
    onAcceptHabit: (HabitLearner.ProactiveSuggestion) -> Unit,
    onDismissHabit: (String) -> Unit,
    onReturnMissedCall: (String) -> Unit,
    onLaunchExternalPackage: (packageName: String, friendlyName: String) -> Unit,
    onNavigate: (String) -> Unit
) {
    val extraPages = remember(pinnedApps) { pinnedApps.chunked(6) }
    val totalPages = 2 + extraPages.size
    var page by remember { mutableIntStateOf(1) }
    if (page > totalPages) page = totalPages

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Aviso compacto de llamada perdida (solo si existe)
        if (!missedCaller.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MalliColors.WarnBg),
                border = BorderStroke(1.dp, MalliColors.WarnBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.PhoneMissed, contentDescription = null, tint = MalliColors.WarnInk, modifier = Modifier.size(20.dp))
                    Text(
                        "Llamada perdida: $missedCaller",
                        fontSize = (14f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.WarnInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onReturnMissedCall(missedCaller) },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Text("Llamar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Sugerencia puntual de hábitos (máx. 1 a la vez, se oculta 24h al tocar "Ahora no")
        if (habitSuggestion != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MalliColors.HabitBg),
                border = BorderStroke(1.dp, MalliColors.HabitBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        habitSuggestion.message,
                        fontSize = (14f * fontBump).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MalliColors.HabitInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onAcceptHabit(habitSuggestion) },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Text("Sí, por favor", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onDismissHabit(habitSuggestion.id) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MalliColors.HabitBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Text("Ahora no", fontSize = 13.5.sp, color = MalliColors.Navy, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Próxima medicina validada (solo si el médico cargó receta real)
        if (latestRecord != null && latestRecord.medications.isNotEmpty() && page == 1) {
            val med = latestRecord.medications.first()
            val intact = ClinicalRecord.verifyLocalSeal(latestRecord)
            Card(
                onClick = { onNavigate("doctor") },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MalliColors.Border),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(color = MalliColors.BadgeDocBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(36.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Medication, contentDescription = null, tint = MalliColors.BadgeDocFg, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (intact) "${med.name} ${med.dose}" else "Ver mi receta",
                            fontSize = (15f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = MalliColors.Navy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Horario: ${med.schedule24h.joinToString(" y ")}",
                            fontSize = (13f * fontBump).sp,
                            color = MalliColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Cuadrícula ESTÁTICA adaptable (weight(1f) en cada fila -> encaja 100% sin scroll)
        if (page == 1) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Teléfono",
                            fallbackIcon = Icons.Rounded.Call,
                            badgeBg = Color(0xFF16A34A),
                            badgeFg = Color.White,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf(
                                "com.google.android.dialer",
                                "com.samsung.android.dialer",
                                "com.android.contacts",
                                "com.miui.contacts"
                            )
                        ) { onNavigate("calls") }
                    },
                    right = {
                        MalliAppTile(
                            label = "WhatsApp",
                            fallbackIcon = Icons.Rounded.Chat,
                            badgeBg = Color(0xFF25D366),
                            badgeFg = Color.White,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf("com.whatsapp", "com.whatsapp.w4b")
                        ) { onNavigate("whatsapp_bridge") }
                    }
                )
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Messenger",
                            fallbackIcon = Icons.Rounded.Bolt,
                            badgeBg = Color(0xFF0084FF),
                            badgeFg = Color.White,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf("com.facebook.orca", "com.facebook.mlite")
                        ) { onNavigate("messenger_bridge") }
                    },
                    right = {
                        MalliAppTile(
                            label = "Cámara",
                            fallbackIcon = Icons.Rounded.PhotoCamera,
                            badgeBg = MalliColors.BadgeCamBg,
                            badgeFg = MalliColors.BadgeCamFg,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf(
                                "com.android.camera",
                                "com.sec.android.app.camera",
                                "com.google.android.GoogleCamera"
                            )
                        ) { onNavigate("camera") }
                    }
                )
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Fotos",
                            fallbackIcon = Icons.Rounded.PhotoLibrary,
                            badgeBg = MalliColors.BadgePhotoBg,
                            badgeFg = MalliColors.BadgePhotoFg,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf(
                                "com.miui.gallery",
                                "com.sec.android.gallery3d",
                                "com.google.android.apps.photos"
                            )
                        ) { onNavigate("photos") }
                    },
                    right = {
                        MalliAppTile(
                            label = "YouTube",
                            fallbackIcon = Icons.Rounded.PlayArrow,
                            badgeBg = Color(0xFFFF0000),
                            badgeFg = Color.White,
                            fontBump = fontBump,
                            iconSize = 54.dp,
                            candidatePackages = listOf("com.google.android.youtube")
                        ) { onNavigate("music") }
                    }
                )
            }
        } else if (page == 2) {
            // Página 2 ESTÁTICA: tarjeta compacta de ubicación + 4 filas de 2 herramientas (0 scroll)
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    onClick = { onNavigate("location") },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MalliColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RealAppIconBadge(
                            candidatePackages = listOf("com.google.android.apps.maps"),
                            fallbackIcon = Icons.Rounded.LocationOn,
                            badgeBg = MalliColors.BadgeLocBg,
                            badgeFg = MalliColors.BadgeLocFg,
                            size = 38.dp
                        )
                        Text(
                            "¿Dónde estoy?",
                            fontSize = (16f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MalliColors.InkMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Mi Doctor",
                            fallbackIcon = Icons.Rounded.MedicalServices,
                            badgeBg = MalliColors.BadgeDocBg,
                            badgeFg = MalliColors.BadgeDocFg,
                            fontBump = fontBump,
                            iconSize = 42.dp
                        ) { onNavigate("doctor") }
                    },
                    right = {
                        MalliAppTile(
                            label = "Calendario",
                            fallbackIcon = Icons.Rounded.CalendarMonth,
                            badgeBg = MalliColors.BadgeCalBg,
                            badgeFg = MalliColors.BadgeCalFg,
                            fontBump = fontBump,
                            iconSize = 42.dp,
                            candidatePackages = listOf(
                                "com.google.android.calendar",
                                "com.xiaomi.calendar",
                                "com.samsung.android.calendar"
                            )
                        ) { onNavigate("calendar") }
                    }
                )
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Google",
                            fallbackIcon = Icons.Rounded.Search,
                            badgeBg = Color(0xFF4285F4),
                            badgeFg = Color.White,
                            fontBump = fontBump,
                            iconSize = 42.dp,
                            candidatePackages = listOf(
                                "com.google.android.googlequicksearchbox",
                                "com.android.chrome"
                            )
                        ) { onNavigate("google") }
                    },
                    right = {
                        MalliAppTile(
                            label = "Contraseñas",
                            fallbackIcon = Icons.Rounded.Lock,
                            badgeBg = MalliColors.BadgePassBg,
                            badgeFg = MalliColors.BadgePassFg,
                            fontBump = fontBump,
                            iconSize = 42.dp
                        ) { onNavigate("passwords") }
                    }
                )
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Bocina",
                            fallbackIcon = Icons.Rounded.Headphones,
                            badgeBg = MalliColors.BadgeSpkBg,
                            badgeFg = MalliColors.BadgeSpkFg,
                            fontBump = fontBump,
                            iconSize = 42.dp
                        ) { onNavigate("speaker") }
                    },
                    right = {
                        MalliAppTile(
                            label = "Lupa",
                            fallbackIcon = Icons.Rounded.ZoomIn,
                            badgeBg = MalliColors.BadgeMagBg,
                            badgeFg = MalliColors.BadgeMagFg,
                            fontBump = fontBump,
                            iconSize = 42.dp
                        ) { onNavigate("magnifier") }
                    }
                )
                StaticTileRow(
                    modifier = Modifier.weight(1f),
                    left = {
                        MalliAppTile(
                            label = "Aplicaciones",
                            fallbackIcon = Icons.Rounded.GridView,
                            badgeBg = MalliColors.BadgeAppsBg,
                            badgeFg = MalliColors.BadgeAppsFg,
                            fontBump = fontBump,
                            iconSize = 42.dp,
                            candidatePackages = listOf("com.android.vending")
                        ) { onNavigate("appstore") }
                    },
                    right = {
                        MalliAppTile(
                            label = "Mensajes",
                            fallbackIcon = Icons.Rounded.Sms,
                            badgeBg = MalliColors.BadgeSmsBg,
                            badgeFg = MalliColors.BadgeSmsFg,
                            fontBump = fontBump,
                            iconSize = 42.dp,
                            candidatePackages = listOf(
                                "com.google.android.apps.messaging",
                                "com.android.mms",
                                "com.samsung.android.messaging"
                            ),
                            fallbackCategory = Intent.CATEGORY_APP_MESSAGING
                        ) { onNavigate("sms_bridge") }
                    }
                )
            }
        } else {
            // Páginas 3, 4, ... creadas automáticamente con las apps agregadas desde "Aplicaciones"
            // Siempre 3 filas x 2 columnas con espacios reservados para mantener idéntico tamaño en todos los botones
            val pageApps = extraPages.getOrNull(page - 3).orEmpty()
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (rowIdx in 0 until 3) {
                    val leftApp = pageApps.getOrNull(rowIdx * 2)
                    val rightApp = pageApps.getOrNull(rowIdx * 2 + 1)
                    StaticTileRow(
                        modifier = Modifier.weight(1f),
                        left = {
                            if (leftApp != null) {
                                MalliAppTile(
                                    label = leftApp.second,
                                    fallbackIcon = Icons.Rounded.Apps,
                                    badgeBg = MalliColors.BadgeAppsBg,
                                    badgeFg = MalliColors.BadgeAppsFg,
                                    fontBump = fontBump,
                                    iconSize = 54.dp,
                                    candidatePackages = listOf(leftApp.first)
                                ) { onLaunchExternalPackage(leftApp.first, leftApp.second) }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        },
                        right = {
                            if (rightApp != null) {
                                MalliAppTile(
                                    label = rightApp.second,
                                    fallbackIcon = Icons.Rounded.Apps,
                                    badgeBg = MalliColors.BadgeAppsBg,
                                    badgeFg = MalliColors.BadgeAppsFg,
                                    fontBump = fontBump,
                                    iconSize = 54.dp,
                                    candidatePackages = listOf(rightApp.first)
                                ) { onLaunchExternalPackage(rightApp.first, rightApp.second) }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    )
                }
            }
        }

        // Navegación inferior de páginas con botones estrictamente uniformes
        if (totalPages == 2) {
            FilledTonalButton(
                onClick = { page = if (page == 1) 2 else 1 },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFEAF1F8)),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (page == 2) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (page == 1) "Otra página" else "Página principal",
                    fontSize = (15.5f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (page == 1) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(19.dp))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { page = if (page > 1) page - 1 else totalPages },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFEAF1F8)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (page == 1) "Última" else "Anterior",
                        fontSize = (14.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = { page = if (page < totalPages) page + 1 else 1 },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFEAF1F8)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(
                        text = if (page == totalPages) "Inicio" else "Otra página",
                        fontSize = (14.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun StaticTileRow(
    modifier: Modifier = Modifier,
    left: @Composable RowScope.() -> Unit,
    right: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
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
    iconSize: Dp = 50.dp,
    candidatePackages: List<String> = emptyList(),
    fallbackCategory: String? = null,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MalliColors.Border),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RealAppIconBadge(
                candidatePackages = candidatePackages,
                fallbackCategory = fallbackCategory,
                fallbackIcon = fallbackIcon,
                badgeBg = badgeBg,
                badgeFg = badgeFg,
                size = iconSize
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Carga y dibuja el ícono oficial real instalado en el teléfono (WhatsApp, Messenger, YouTube, Google, etc.)
 * con respaldo nítido vectorial de alta confianza para módulos nativos de MALLI.
 */
@Composable
internal fun RealAppIconBadge(
    candidatePackages: List<String>,
    fallbackIcon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    size: Dp = 52.dp,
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
        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.14f)),
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(fallbackIcon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(size * 0.56f))
            }
        }
    }
}

private val appIconMemoryCache = LinkedHashMap<String, ImageBitmap>(32, 0.75f, true)

private fun loadRealInstalledAppIcon(
    context: Context,
    candidatePackages: List<String>,
    fallbackCategory: String?
): ImageBitmap? {
    val cacheKey = candidatePackages.joinToString("|") + "#" + (fallbackCategory ?: "")
    synchronized(appIconMemoryCache) {
        appIconMemoryCache[cacheKey]?.let { return it }
    }
    val pm = context.packageManager
    for (pkg in candidatePackages) {
        try {
            val drawable = pm.getApplicationIcon(pkg)
            val bmp = drawable.toBitmap(144, 144).asImageBitmap()
            synchronized(appIconMemoryCache) {
                if (appIconMemoryCache.size > 60) appIconMemoryCache.clear()
                appIconMemoryCache[cacheKey] = bmp
            }
            return bmp
        } catch (_: Exception) {
        }
    }
    if (!fallbackCategory.isNullOrBlank()) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(fallbackCategory)
            val resolved = pm.resolveActivity(intent, 0)
            val drawable = resolved?.loadIcon(pm)
            if (drawable != null) {
                val bmp = drawable.toBitmap(144, 144).asImageBitmap()
                synchronized(appIconMemoryCache) {
                    appIconMemoryCache[cacheKey] = bmp
                }
                return bmp
            }
        } catch (_: Exception) {
        }
    }
    return null
}
