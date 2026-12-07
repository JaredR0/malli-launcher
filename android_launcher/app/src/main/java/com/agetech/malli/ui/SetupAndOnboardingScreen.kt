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
 * Inicio Rápido en 3 pasos claros (sin menús confusos de Configuración):
 * - Paso 1: Permisos esenciales en un solo flujo (Llamadas directas, Contactos reales, Voz y Fotos).
 * - Paso 2: Poner MALLI como pantalla de inicio (1 toque) + botón flotante "Volver a MALLI" encima de WhatsApp/YouTube.
 * - Paso 3: Entrar directo a usar MALLI.
 */
@Composable
fun QuickStartWelcomeScreen(
    corePermissionsReady: Boolean,
    isHomeDefault: Boolean,
    overlayGranted: Boolean,
    onRequestCorePermissions: () -> Unit,
    onSetAsHomeLauncher: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onStartUsingMalliNow: () -> Unit,
    onOpenAdvancedFamilySettings: () -> Unit
) {
    val context = LocalContext.current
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
                Text(
                    text = "Hola, bienvenido a MALLI",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tu teléfono ahora es más claro y fácil de usar. Tus fotos, contactos y WhatsApp siguen intactos.",
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    color = MalliColors.InkMuted
                )

                // Paso 1: Permisos esenciales en 1 flujo para que llamar, contactos, voz y fotos funcionen de inmediato
                OutlinedButton(
                    onClick = onRequestCorePermissions,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (corePermissionsReady) MalliColors.Teal else MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(
                        text = if (corePermissionsReady) {
                            "✅ 1. Permisos listos (Llamadas, Contactos, Voz)"
                        } else {
                            "📱 1. Dar permisos (Llamadas, Contactos y Voz)"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (corePermissionsReady) MalliColors.Teal else MalliColors.Navy,
                        textAlign = TextAlign.Center
                    )
                }

                // Paso 2: 1 solo toque nativo para pantalla de inicio
                OutlinedButton(
                    onClick = onSetAsHomeLauncher,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (isHomeDefault) MalliColors.Teal else MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(
                        text = if (isHomeDefault) {
                            "✅ 2. MALLI ya es tu pantalla de inicio"
                        } else {
                            "🏠 2. Poner MALLI como pantalla de inicio"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isHomeDefault) MalliColors.Teal else MalliColors.Navy,
                        textAlign = TextAlign.Center
                    )
                }

                // Opcional recomendado: Botón "Volver a MALLI" encima de WhatsApp, Messenger y YouTube
                OutlinedButton(
                    onClick = onRequestOverlayPermission,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (overlayGranted) MalliColors.Teal else MalliColors.Border),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Text(
                        text = if (overlayGranted) {
                            "✅ Botón 'Volver a MALLI' activo sobre otras apps"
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
                            "📱 En Xiaomi/Redmi: activar 'Ventanas emergentes en segundo plano'",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MalliColors.Navy,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Paso 3: Entrar directo a MALLI sin barreras
                Button(
                    onClick = onStartUsingMalliNow,
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                ) {
                    Text(
                        text = "✅ 3. Empezar a usar MALLI ahora",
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
