package com.agetech.malli.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
 * Estado 1 (Solo al instalar por primera vez — lo completa el familiar/instalador en 2 min):
 * Abre los interruptores oficiales de Android una única vez para que el adulto mayor jamás los vea.
 */
@Composable
fun FamilyInitialSetupScreen(
    onRequestRuntimePermissions: () -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onFinishSetupForSenior: () -> Unit
) {
    val ctx = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MalliColors.ScreenBg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Configuración Inicial (Para Familiar / Instalador)",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MalliColors.Navy
        )
        Text(
            text = "Activa estos accesos una sola vez antes de entregarle el teléfono a tu familiar. Después, la persona mayor solo verá una pantalla amable de 1 toque.",
            fontSize = 15.sp,
            color = MalliColors.InkMuted
        )

        SetupStepCard(
            title = "1. Permisos básicos (Llamadas, SMS, Fotos, Cámara, Voz, Ubicación)",
            note = "Para que 'Buscar MALLI' funcione sin internet incluso con pantalla apagada, elige 'Permitir todo el tiempo' en Ubicación.",
            buttonText = "Conceder permisos básicos",
            onClick = onRequestRuntimePermissions
        )
        SetupStepCard(
            title = "2. Poner MALLI como pantalla de inicio predeterminada",
            buttonText = "Elegir MALLI como Inicio",
            onClick = { openSafeIntent(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
        )
        SetupStepCard(
            title = "3. Activar llamadas en 1 toque y Altavoz real",
            buttonText = "Elegir MALLI como Teléfono",
            onClick = onRequestDialerRole
        )
        SetupStepCard(
            title = "4. Activar escudo local contra anuncios y engaños",
            buttonText = "Encender protección de red",
            onClick = onRequestVpnPermission
        )
        SetupStepCard(
            title = "5. Botón flotante 'Volver a MALLI' sobre WhatsApp/YouTube",
            buttonText = "Permitir mostrar sobre otras apps",
            onClick = {
                openSafeIntent(
                    ctx,
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")
                    )
                )
            }
        )
        SetupStepCard(
            title = "6. Filtro de mensajes, pantalla completa en YouTube y protector de Historias",
            buttonText = "Abrir Notificaciones y Accesibilidad",
            note = "En Android 13+ (ej. Galaxy A51), si dice 'Ajuste restringido': entra a Info de la App MALLI → menú ⋮ arriba → Permitir ajustes restringidos.",
            onClick = { openSafeIntent(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            secondaryButtonText = "Abrir Accesibilidad MALLI",
            onSecondaryClick = { openSafeIntent(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )
        SetupStepCard(
            title = "7. Control de brillo por voz y pantalla encendida 90 s",
            buttonText = "Permitir ajustar brillo",
            onClick = {
                openSafeIntent(
                    ctx,
                    Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:${ctx.packageName}")
                    )
                )
            }
        )

        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = onFinishSetupForSenior,
            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            Text(
                "Listo: pasar a la pantalla del Adulto Mayor →",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SetupStepCard(
    title: String,
    buttonText: String,
    note: String? = null,
    onClick: () -> Unit,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MalliColors.CardBg),
        border = BorderStroke(1.dp, MalliColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MalliColors.Ink)
            if (note != null) {
                Text(note, fontSize = 13.sp, color = MalliColors.WarnInk)
            }
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(buttonText, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            }
            if (secondaryButtonText != null && onSecondaryClick != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(secondaryButtonText, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                }
            }
        }
    }
}

/**
 * Estado 2 (Lo ÚNICO que ve la persona mayor la primera vez: 1 solo toque y jamás vuelve a pedir permisos).
 */
@Composable
fun SeniorWelcomeOnceScreen(
    onActivateOnce: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MalliColors.ScreenBg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MalliColors.CardBg),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(20.dp),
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
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("M", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Text(
                    "Hola, soy MALLI",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
                Text(
                    "Solo toca el botón verde una sola vez para empezar a cuidarte y ayudarte con tu teléfono.",
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    color = MalliColors.Ink
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🛡️ Te protejo de anuncios falsos y mensajes de engaño.", fontSize = 16.sp)
                    Text("🗣️ Cuando necesites algo, solo dime 'Malli'.", fontSize = 16.sp)
                    Text("💊 Te recuerdo tus medicinas, tus citas y tus fotos.", fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onActivateOnce,
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Text(
                        "✅ Sí, activar MALLI una sola vez",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "No volveré a molestarte pidiendo permisos.",
                    fontSize = 14.sp,
                    color = MalliColors.InkMuted
                )
            }
        }
    }
}

private fun openSafeIntent(context: Context, intent: Intent) {
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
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
