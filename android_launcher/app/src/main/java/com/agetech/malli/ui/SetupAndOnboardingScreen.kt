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
 * Inicio Rápido en 2 toques (Cero menús confusos de Configuración de Android al arrancar).
 * - Paso 1: 1 toque nativo (RoleManager.ROLE_HOME) para poner MALLI como pantalla de inicio.
 * - Paso 2: 1 toque para entrar directo a MALLI (los demás permisos se piden solo al usarse o
 *   se activan opcionalmente en Ajustes de Familia con clave 1234).
 */
@Composable
fun QuickStartWelcomeScreen(
    isHomeDefault: Boolean,
    onSetAsHomeLauncher: () -> Unit,
    onStartUsingMalliNow: () -> Unit,
    onOpenAdvancedFamilySettings: () -> Unit
) {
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = MalliColors.Navy,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("M", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Text(
                    text = "Hola, bienvenido a MALLI",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tu teléfono ahora es más claro y fácil de usar. Tus fotos, WhatsApp y sesiones siguen intactas.",
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    color = MalliColors.InkMuted
                )

                // Paso 1: 1 solo toque nativo dentro de la app (sin perderse en Ajustes de Samsung)
                OutlinedButton(
                    onClick = onSetAsHomeLauncher,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (isHomeDefault) MalliColors.Teal else MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                ) {
                    Text(
                        text = if (isHomeDefault) {
                            "✅ 1. MALLI ya es tu pantalla de inicio"
                        } else {
                            "🏠 1. Poner MALLI como pantalla de inicio"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isHomeDefault) MalliColors.Teal else MalliColors.Navy,
                        textAlign = TextAlign.Center
                    )
                }

                // Paso 2: Entrar directo a MALLI sin barreras
                Button(
                    onClick = onStartUsingMalliNow,
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                ) {
                    Text(
                        text = "✅ 2. Empezar a usar MALLI ahora",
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
