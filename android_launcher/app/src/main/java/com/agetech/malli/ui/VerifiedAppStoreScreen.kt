package com.agetech.malli.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Tienda de Aplicaciones Verificadas + "Mis otras aplicaciones" (cajón seguro).
 * - Solo recomienda apps útiles verificadas desde tienda oficial (market://).
 * - Filtra y bloquea búsquedas de falsos limpiadores, antivirus engañosos o juegos de premios falsos.
 * - Muestra otras apps instaladas por el usuario (ej. su banco o Uber) excluyendo Ajustes del sistema.
 */
@Composable
fun VerifiedAppStoreScreen(
    fontBump: Float,
    onLaunchExternalPackage: (packageName: String, friendlyName: String) -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var blockedWarning by remember { mutableStateOf<String?>(null) }

    val curated = remember {
        listOf(
            Triple("WhatsApp", "com.whatsapp", "Mensajes y videollamadas con tu familia"),
            Triple("YouTube", "com.google.android.youtube", "Música, boleros, recetas y videos"),
            Triple("Facebook", "com.facebook.katana", "Ver fotos y noticias de amigos"),
            Triple("Biblia / Lecturas", "com.sirma.mobile.bible.android", "Lecturas y reflexiones diarias"),
            Triple("Ajedrez y Dominó", "com.chess", "Juegos tranquilos para ejercitar la mente"),
            Triple("Uber", "com.ubercab", "Pedir un auto seguro a tu puerta")
        )
    }

    val installedUserApps = remember { loadInstalledSafeApps(context) }

    val scamKeywords = listOf("limpiador", "antivirus", "booster", "acelerador", "premio", "gana dinero", "casino", "prestamo")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🧩 Aplicaciones Seguras", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = {
                        search = it
                        blockedWarning = null
                    },
                    label = { Text("Buscar una aplicación segura") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val low = search.lowercase().trim()
                        if (low.isBlank()) return@Button
                        if (scamKeywords.any { low.contains(it) }) {
                            blockedWarning = "MALLI bloqueó esta búsqueda porque suele esconder aplicaciones falsas que llenan el teléfono de anuncios."
                            onSpeak(blockedWarning!!)
                        } else {
                            blockedWarning = null
                            openPlayStoreSearch(context, search.trim())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                ) {
                    Text("🔎 Buscar en tienda oficial", fontWeight = FontWeight.Bold)
                }
                if (blockedWarning != null) {
                    Text(blockedWarning!!, color = MalliColors.DangerInk, fontSize = (14f * fontBump).sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("Recomendadas y verificadas", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)

        curated.forEach { (name, pkg, desc) ->
            val installed = isAppInstalled(context, pkg)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RealAppIconBadge(
                            candidatePackages = listOf(pkg),
                            fallbackIcon = Icons.Filled.Apps,
                            badgeBg = MalliColors.BadgeAppsBg,
                            badgeFg = MalliColors.BadgeAppsFg,
                            size = 46.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            Text(desc, fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                        }
                    }
                    Button(
                        onClick = {
                            if (installed) {
                                onLaunchExternalPackage(pkg, name)
                            } else {
                                openPlayStorePackage(context, pkg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (installed) MalliColors.Teal else MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text(if (installed) "✅ Abrir $name" else "⬇️ Instalar $name (Oficial)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (installedUserApps.isNotEmpty()) {
            Text("Mis otras aplicaciones en este teléfono", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            installedUserApps.forEach { (label, pkg) ->
                Card(
                    onClick = { onLaunchExternalPackage(pkg, label) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MalliColors.Border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RealAppIconBadge(
                            candidatePackages = listOf(pkg),
                            fallbackIcon = Icons.Filled.Apps,
                            badgeBg = MalliColors.BadgeAppsBg,
                            badgeFg = MalliColors.BadgeAppsFg,
                            size = 44.dp
                        )
                        Text(
                            label,
                            fontSize = (16f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = MalliColors.Navy,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private fun isAppInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getLaunchIntentForPackage(packageName) != null
    } catch (_: Exception) {
        false
    }
}

private fun openPlayStorePackage(context: Context, packageName: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
            .take(30)
    } catch (_: Exception) {
        emptyList()
    }
}
