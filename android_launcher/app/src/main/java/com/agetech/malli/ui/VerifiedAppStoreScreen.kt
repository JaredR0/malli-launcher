package com.agetech.malli.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Cajón limpio de "Aplicaciones" (sin apps sugeridas de terceros):
 * - Buscador seguro en tienda oficial que filtra limpiadores/antivirus falsos y casinos.
 * - Lista real de las aplicaciones instaladas con 2 botones del mismo tamaño exacto:
 *   1) Agregar / Quitar de la pantalla principal (crea nuevas páginas automáticamente).
 *   2) Desinstalar de forma segura.
 */
@Composable
fun VerifiedAppStoreScreen(
    fontBump: Float,
    pinnedPackages: Set<String>,
    refreshTick: Int,
    onLaunchExternalPackage: (packageName: String, friendlyName: String) -> Unit,
    onTogglePinToHome: (packageName: String, friendlyName: String, pinned: Boolean) -> Unit,
    onUninstallPackage: (packageName: String, friendlyName: String) -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var blockedWarning by remember { mutableStateOf<String?>(null) }
    var appToUninstall by remember { mutableStateOf<Pair<String, String>?>(null) }

    val installedUserApps = remember(refreshTick) { loadInstalledSafeApps(context) }
    val scamKeywords = listOf("limpiador", "antivirus", "booster", "acelerador", "premio", "gana dinero", "casino", "prestamo")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("Aplicaciones", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MalliColors.Border),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = {
                        search = it
                        blockedWarning = null
                    },
                    label = { Text("Buscar una aplicación en tienda oficial") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val low = search.lowercase().trim()
                        if (low.isBlank()) return@Button
                        if (scamKeywords.any { low.contains(it) }) {
                            blockedWarning = "MALLI bloqueó esta búsqueda porque suele esconder aplicaciones falsas con muchos anuncios."
                            onSpeak(blockedWarning!!)
                        } else {
                            blockedWarning = null
                            openPlayStoreSearch(context, search.trim())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buscar en tienda oficial", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (blockedWarning != null) {
                    Text(blockedWarning!!, color = MalliColors.DangerInk, fontSize = (14f * fontBump).sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (installedUserApps.isNotEmpty()) {
            Text(
                "Mis aplicaciones",
                fontSize = (17.5f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Navy
            )
            installedUserApps.forEach { (label, pkg) ->
                val isPinned = pkg in pinnedPackages
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MalliColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLaunchExternalPackage(pkg, label) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RealAppIconBadge(
                                candidatePackages = listOf(pkg),
                                fallbackIcon = Icons.Rounded.Apps,
                                badgeBg = MalliColors.BadgeAppsBg,
                                badgeFg = MalliColors.BadgeAppsFg,
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    label,
                                    fontSize = (16f * fontBump).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isPinned) {
                                    Text(
                                        "En tu pantalla",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MalliColors.SafeInk,
                                        maxLines = 1
                                    )
                                }
                            }
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MalliColors.InkMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Dos botones estrictamente uniformes: mismo ancho (weight 1f) y misma altura (46 dp)
                        val btnFontSp = (12.5f * fontBump).coerceAtMost(14.5f).sp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isPinned) {
                                OutlinedButton(
                                    onClick = { onTogglePinToHome(pkg, label, false) },
                                    border = BorderStroke(1.2.dp, MalliColors.WarnBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = MalliColors.WarnBg),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null, tint = MalliColors.WarnInk, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Quitar de página", fontSize = btnFontSp, fontWeight = FontWeight.Bold, color = MalliColors.WarnInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onTogglePinToHome(pkg, label, true) },
                                    border = BorderStroke(1.2.dp, MalliColors.Navy),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Agregar a página", fontSize = btnFontSp, fontWeight = FontWeight.Bold, color = MalliColors.Navy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = { appToUninstall = pkg to label },
                                border = BorderStroke(1.2.dp, MalliColors.DangerBorder),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = MalliColors.DangerBg),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MalliColors.Crimson, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Desinstalar", fontSize = btnFontSp, fontWeight = FontWeight.Bold, color = MalliColors.Crimson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingUninstall = appToUninstall
    if (pendingUninstall != null) {
        AlertDialog(
            onDismissRequest = { appToUninstall = null },
            title = { Text("¿Desinstalar aplicación?", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = {
                Text(
                    "Se abrirá la confirmación del teléfono para quitar ${pendingUninstall.second}.",
                    fontSize = (15f * fontBump).sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (pkg, lbl) = pendingUninstall
                        appToUninstall = null
                        onUninstallPackage(pkg, lbl)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Sí, desinstalar", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { appToUninstall = null },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Cancelar", fontWeight = FontWeight.Bold, color = MalliColors.Navy, maxLines = 1)
                }
            }
        )
    }
}

private fun openPlayStoreSearch(context: Context, query: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(query)}&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(query)}&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun loadInstalledSafeApps(context: Context): List<Pair<String, String>> {
    val hiddenPrefixes = listOf(
        "com.android.settings",
        "com.google.android.settings",
        "com.android.vending",
        context.packageName
    )
    return try {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        pm.queryIntentActivities(mainIntent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (hiddenPrefixes.any { pkg.startsWith(it) }) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isBlank()) null else (label to pkg)
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
            .take(60)
    } catch (_: Exception) {
        emptyList()
    }
}
