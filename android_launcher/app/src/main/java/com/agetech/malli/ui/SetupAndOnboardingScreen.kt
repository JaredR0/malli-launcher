package com.agetech.malli.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors

/**
 * Inicio Rápido guiado en 2 etapas estrictas (para que nunca se salten los permisos):
 * - Etapa 1: Solicita todos los permisos esenciales una sola vez ANTES de cambiar el launcher.
 * - Etapa 2: Activar botón flotante "Volver a MALLI" (opcional + atajo Xiaomi/Redmi),
 *            poner MALLI como pantalla de inicio (ROLE_HOME) y entrar directo a MALLI.
 */
@Composable
fun QuickStartWelcomeScreen(
    permissionsStepDone: Boolean,
    corePermissionsReady: Boolean,
    isHomeDefault: Boolean,
    overlayGranted: Boolean,
    onRequestCorePermissions: () -> Unit,
    onSkipPermissionsToLauncherStep: () -> Unit,
    onSetAsHomeLauncher: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onStartUsingMalliNow: () -> Unit,
    onOpenAdvancedFamilySettings: () -> Unit
) {
    val context = LocalContext.current
    val showLauncherStep = permissionsStepDone || corePermissionsReady

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MalliColors.ScreenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MalliColors.CardBg),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MalliColors.Navy,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("M", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Surface(
                    color = if (showLauncherStep) MalliColors.SafeBg else Color(0xFFEDF3FA),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (!showLauncherStep) "Paso 1 de 2 · Permisos (una sola vez)" else "Paso 2 de 2 · Pantalla de inicio",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showLauncherStep) MalliColors.SafeInk else MalliColors.Navy,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = if (!showLauncherStep) "Hola, bienvenido a MALLI" else "¡Muy bien! Último paso",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center
                )

                if (!showLauncherStep) {
                    Text(
                        text = "Primero vamos a aceptar los permisos una sola vez (llamadas directas, contactos reales, voz, cámara y ubicación) para que no vuelva a interrumpirte después.",
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        color = MalliColors.InkMuted
                    )
                    Text(
                        text = "Tus fotos, contactos y WhatsApp siguen intactos.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MalliColors.Teal
                    )

                    Button(
                        onClick = onRequestCorePermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                    ) {
                        Text(
                            text = "📱 Dar permisos ahora (1 sola vez)",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    TextButton(
                        onClick = onSkipPermissionsToLauncherStep,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Continuar al paso de pantalla de inicio →",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MalliColors.InkMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(
                        text = if (corePermissionsReady) {
                            "✅ Permisos listos. Ahora pon MALLI como pantalla de inicio y ya puedes empezar."
                        } else {
                            "Ahora pon MALLI como pantalla de inicio. Si faltó algún permiso puedes darlo arriba o después."
                        },
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        color = MalliColors.InkMuted
                    )

                    if (!corePermissionsReady) {
                        OutlinedButton(
                            onClick = onRequestCorePermissions,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, MalliColors.Border),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                        ) {
                            Text(
                                text = "📱 Completar permisos pendientes",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MalliColors.Navy,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Paso 2A: Botón flotante encima de WhatsApp / Messenger / YouTube
                    OutlinedButton(
                        onClick = onRequestOverlayPermission,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, if (overlayGranted) MalliColors.Teal else MalliColors.Navy),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text(
                            text = if (overlayGranted) {
                                "✅ Botón 'Volver a MALLI' activo sobre WhatsApp/YouTube"
                            } else {
                                "🪟 Activar botón 'Volver a MALLI' sobre WhatsApp/YouTube"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (overlayGranted) MalliColors.Teal else MalliColors.Navy,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isXiaomiDevice() && overlayGranted) {
                        TextButton(
                            onClick = { openXiaomiBackgroundPopupPermission(context) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "📱 Xiaomi/Redmi: activar 'Ventanas emergentes en segundo plano'",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MalliColors.Navy,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Paso 2B: Establecer MALLI como pantalla de inicio (1 toque)
                    OutlinedButton(
                        onClick = onSetAsHomeLauncher,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, if (isHomeDefault) MalliColors.Teal else MalliColors.Navy),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    ) {
                        Text(
                            text = if (isHomeDefault) {
                                "✅ MALLI ya es tu pantalla de inicio"
                            } else {
                                "🏠 Poner MALLI como pantalla de inicio"
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isHomeDefault) MalliColors.Teal else MalliColors.Navy,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Entrar a MALLI
                    Button(
                        onClick = onStartUsingMalliNow,
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    ) {
                        Text(
                            text = "✅ Empezar a usar MALLI ahora",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    TextButton(
                        onClick = onOpenAdvancedFamilySettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚙️ Opciones avanzadas para familiares (opcional)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MalliColors.InkMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

fun openExitMalliLauncherChooser(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (_: Exception) {
        }
    }
}

fun isXiaomiDevice(): Boolean {
    val m = Build.MANUFACTURER.orEmpty().lowercase()
    val b = Build.BRAND.orEmpty().lowercase()
    return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ||
        b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")
}

fun openXiaomiBackgroundPopupPermission(context: Context) {
    val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
        setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        putExtra("extra_pkgname", context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(miuiIntent)
        return
    } catch (_: Exception) {
    }
    try {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    } catch (_: Exception) {
    }
}

fun isHomeRoleHeld(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        rm != null && rm.isRoleHeld(RoleManager.ROLE_HOME)
    } else {
        false
    }
}

fun buildHomeRoleIntent(context: Context): Intent {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            return rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
        }
    }
    return Intent(Settings.ACTION_HOME_SETTINGS)
}

fun isDialerRoleHeld(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER)
    } else {
        false
    }
}

fun buildDialerRoleIntent(context: Context): Intent? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            rm.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else null
    } else null
}

fun buildVpnPrepareIntent(context: Context): Intent? = VpnService.prepare(context)
