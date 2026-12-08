package com.agetech.malli.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.BuildConfig
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.data.PilotTelemetryExporter
import com.agetech.malli.security.DnsShieldVpnService
import com.agetech.malli.security.MalliGuardianAccessibilityService
import com.agetech.malli.system.FreeCloudLocatorSync
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import java.util.UUID

/**
 * Ajustes de Familia (protegido por Clave Familiar de 4 dígitos, por defecto 1234).
 * Incluye también las protecciones avanzadas opcionales para no abrumar al abrir la app por primera vez.
 */
@Composable
fun FamilySettingsScreen(
    fontBump: Float,
    repo: EncryptedVaultRepository,
    contacts: List<FamilyContact>,
    onSettingsChanged: () -> Unit,
    onContactsChanged: (List<FamilyContact>) -> Unit,
    onRequestBasicPermissions: () -> Unit,
    onRequestHomeRole: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onRequestVpnShield: () -> Unit,
    onExitMalliToNormalPhone: () -> Unit,
    onRestartWelcomeFlow: () -> Unit,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var ownNumber by remember { mutableStateOf(repo.myOwnPhoneNumber) }
    var homeAddress by remember { mutableStateOf(repo.homeAddressLabel) }
    var portalUrl by remember { mutableStateOf(repo.portalBaseUrl) }
    var fontXl by remember { mutableStateOf(repo.fontScaleXl) }
    var themeMode by remember { mutableStateOf(repo.themeMode) }
    var sosSim by remember { mutableStateOf(repo.sosSimulationMode) }
    var wakeWordEnabled by remember { mutableStateOf(repo.wakeWordEnabled) }
    var voiceRate by remember { mutableFloatStateOf(repo.voiceRate) }
    var selectedRingtone by remember { mutableStateOf(repo.selectedRingtoneId) }
    var locatorEnabled by remember { mutableStateOf(repo.caregiverLocatorEnabled) }
    var caregiverPhone by remember { mutableStateOf(repo.caregiverAuthorizedPhone) }
    var locatorCode by remember { mutableStateOf(repo.caregiverLocatorCode) }

    var newContactName by remember { mutableStateOf("") }
    var newContactRole by remember { mutableStateOf("Familia") }
    var newContactPhone by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("⚙️ Ajustes de Familia", fontBump, onBack, onHelp)

        if (!unlocked) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Zona protegida para familiares o cuidadores",
                        fontSize = (18f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                    Text(
                        "Escribe la clave familiar de 4 dígitos (clave inicial: 1234).",
                        fontSize = (15f * fontBump).sp,
                        color = MalliColors.InkMuted
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4) pinInput = it.filter(Char::isDigit) },
                        label = { Text("Clave familiar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(pinError!!, color = MalliColors.DangerInk, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            if (pinInput == repo.familyPin) {
                                unlocked = true
                                pinError = null
                            } else {
                                pinError = "Clave incorrecta."
                                pinInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text("Entrar a Ajustes de Familia", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            // Datos básicos del adulto mayor
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Datos personales y casa", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    OutlinedTextField(value = ownNumber, onValueChange = { ownNumber = it }, label = { Text("Número propio de este teléfono") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = homeAddress, onValueChange = { homeAddress = it }, label = { Text("Dirección de Casa (para botón Regresar a Casa)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = portalUrl, onValueChange = { portalUrl = it }, label = { Text("Dirección de Portal Médico (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            repo.myOwnPhoneNumber = ownNumber.trim()
                            repo.homeAddressLabel = homeAddress.trim()
                            repo.portalBaseUrl = portalUrl.trim().ifBlank { "https://jaredr0.github.io/malli-launcher/receta" }
                            onSettingsChanged()
                            onSpeak("Datos guardados.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("Guardar datos personales", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Accesibilidad y voz
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lectura, Contraste y Voz", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Letra Extra Grande", fontSize = 16.sp)
                        Switch(checked = fontXl, onCheckedChange = {
                            fontXl = it
                            repo.fontScaleXl = it
                            onSettingsChanged()
                        })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("👂 Escucha automática sin tocar el botón (opcional)", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = wakeWordEnabled, onCheckedChange = {
                            wakeWordEnabled = it
                            repo.wakeWordEnabled = it
                            onSettingsChanged()
                        })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Modo Práctica en botón AYUDA (no llama a emergencias)", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = sosSim, onCheckedChange = {
                            sosSim = it
                            repo.sosSimulationMode = it
                            onSettingsChanged()
                        })
                    }
                    Text("Estilo de pantalla:", fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("default" to "Claro", "high-contrast" to "Alto Contraste", "night" to "Noche").forEach { (id, lbl) ->
                            FilterChip(
                                selected = themeMode == id,
                                onClick = {
                                    themeMode = id
                                    repo.themeMode = id
                                    onSettingsChanged()
                                },
                                label = { Text(lbl) }
                            )
                        }
                    }
                    Text("Velocidad de voz de MALLI: ${"%.2f".format(voiceRate)}x")
                    Slider(
                        value = voiceRate,
                        onValueChange = {
                            voiceRate = it
                            repo.voiceRate = it
                            onSettingsChanged()
                        },
                        valueRange = 0.7f..1.1f
                    )
                }
            }

            // 3 Timbres musicales integrados (offline dentro de MALLI)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔔 Sonido del timbre de llamadas (3 tonos integrados)", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    Text(
                        "Suena automáticamente al entrar una llamada junto con la voz de MALLI que anuncia quién llama.",
                        fontSize = 13.sp,
                        color = MalliColors.InkMuted
                    )
                    MalliRingtonePlayer.RINGTONE_OPTIONS.forEach { opt ->
                        val active = selectedRingtone == opt.id
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) MalliColors.SafeBg else MalliColors.ScreenBg
                            ),
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) MalliColors.Teal else MalliColors.Border),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(opt.label, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                                Text(opt.description, fontSize = 13.sp, color = MalliColors.InkMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { MalliRingtonePlayer.previewOnce(context, opt.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("▶️ Probar sonido", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                                    }
                                    Button(
                                        onClick = {
                                            selectedRingtone = opt.id
                                            repo.selectedRingtoneId = opt.id
                                            onSettingsChanged()
                                            MalliRingtonePlayer.previewOnce(context, opt.id)
                                            onSpeak("Timbre cambiado.")
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (active) MalliColors.Teal else MalliColors.Navy
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (active) "✅ Activo" else "Elegir", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Agregar contacto familiar
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar contacto familiar", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    OutlinedTextField(value = newContactName, onValueChange = { newContactName = it }, label = { Text("Nombre (ej. Nieta Sofía)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newContactRole, onValueChange = { newContactRole = it }, label = { Text("Parentesco") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newContactPhone, onValueChange = { newContactPhone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (newContactName.isNotBlank() && newContactPhone.isNotBlank()) {
                                val updated = contacts + FamilyContact(
                                    id = UUID.randomUUID().toString(),
                                    name = newContactName.trim(),
                                    role = newContactRole.trim().ifBlank { "Familia" },
                                    phone = newContactPhone.trim()
                                )
                                repo.saveContacts(updated)
                                onContactsChanged(updated)
                                newContactName = ""
                                newContactPhone = ""
                                onSpeak("Contacto familiar agregado.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("+ Guardar contacto familiar", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Protección contra extravío: Buscar MALLI (funciona sin internet vía GPS + SMS)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.SafeBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("📍 Buscar MALLI (Localizar sin internet)", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    Text(
                        "Si tu familiar sale sin datos móviles ni Wi-Fi, el hijo autorizado puede consultar su ubicación por satélite GPS usando la app 'Buscar MALLI' (vía señal celular SMS), sin interrumpir ni asustar al adulto mayor.",
                        fontSize = 13.sp,
                        color = MalliColors.InkMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Permitir localización familiar autorizada", modifier = Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = locatorEnabled, onCheckedChange = {
                            locatorEnabled = it
                            repo.caregiverLocatorEnabled = it
                            onSettingsChanged()
                        })
                    }
                    OutlinedTextField(
                        value = caregiverPhone,
                        onValueChange = { caregiverPhone = it },
                        label = { Text("Teléfono del hijo/familiar autorizado (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = locatorCode,
                        onValueChange = { if (it.length <= 10) locatorCode = it.filter { ch -> ch.isLetterOrDigit() } },
                        label = { Text("Código secreto para vincular 'Buscar MALLI'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                repo.caregiverAuthorizedPhone = caregiverPhone.trim()
                                repo.caregiverLocatorCode = locatorCode.trim().ifBlank { "123456" }
                                onSettingsChanged()
                                onSpeak("Datos de Buscar MALLI guardados.")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Guardar", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("codigo_malli", locatorCode))
                                onSpeak("Código copiado.")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("📋 Copiar código", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                        }
                    }

                    // Diagnóstico en vivo para verificar que SMS y GPS estén listos en este teléfono
                    val smsOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
                    val locOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val gpsOn = try {
                        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                        lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
                    } catch (_: Exception) {
                        false
                    }
                    Surface(
                        color = if (smsOk && locOk && gpsOn) MalliColors.SafeBg else MalliColors.WarnBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Estado en este teléfono: SMS ${if (smsOk) "✅" else "❌"} · Permiso GPS ${if (locOk) "✅" else "❌"} · GPS encendido ${if (gpsOn) "✅" else "❌"}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (smsOk && locOk && gpsOn) MalliColors.SafeInk else MalliColors.WarnInk
                            )
                            Text(
                                "Último registro: ${repo.lastLocatorDebugStatus}",
                                fontSize = 12.sp,
                                color = MalliColors.InkMuted
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            FreeCloudLocatorSync.syncIfEnabled(context, forceNow = true) {
                                onSettingsChanged()
                            }
                            onSpeak("Actualizando ubicación cifrada por Wi-Fi.")
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📡 Enviar ubicación ahora (Gratis Wi-Fi / sin saldo)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MalliColors.Teal)
                    }
                    OutlinedButton(
                        onClick = {
                            val fmd = Intent("com.google.android.gms.settings.ADM_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(fmd)
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } catch (_: Exception) {}
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔵 Activar Red Sin Internet Bluetooth (Encontrar mi dispositivo)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val bgLocOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (!bgLocOk) {
                            OutlinedButton(
                                onClick = {
                                    try {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {}
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("📍 Permitir ubicación 'Todo el tiempo' (para localizar con pantalla apagada)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            }
                        }
                    }
                }
            }

            // Protecciones avanzadas opcionales (con estado en vivo — no molestan al abrir la app)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val homeOk = isHomeRoleHeld(context)
                val dialerOk = isDialerRoleHeld(context)
                val vpnOk = DnsShieldVpnService.isRunning.get()
                val overlayOk = Settings.canDrawOverlays(context)
                val accOk = MalliGuardianAccessibilityService.instance != null
                val writeOk = Settings.System.canWrite(context)

                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🛡️ Protecciones avanzadas (Opcional)", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    Text(
                        "Activa solo lo que necesites una única vez. Los botones de arriba abren directo el permiso con 1 toque.",
                        fontSize = 13.sp,
                        color = MalliColors.InkMuted
                    )
                    OutlinedButton(
                        onClick = onRequestBasicPermissions,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("📱 Permisos básicos (Llamadas, SMS, Cámara, Ubicación)", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = onRequestHomeRole,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (homeOk) "✅ Pantalla de inicio MALLI activa" else "🏠 Poner MALLI como pantalla de inicio", fontWeight = FontWeight.Bold, color = if (homeOk) MalliColors.Teal else MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = onRequestDialerRole,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (dialerOk) "✅ Llamadas en 1 toque activas" else "📞 Activar llamadas en 1 toque y Altavoz", fontWeight = FontWeight.Bold, color = if (dialerOk) MalliColors.Teal else MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = onRequestVpnShield,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (vpnOk) "✅ Escudo silencioso de anuncios activo" else "🛡️ Encender escudo silencioso de anuncios", fontWeight = FontWeight.Bold, color = if (vpnOk) MalliColors.Teal else MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {}
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (overlayOk) "✅ Botón 'Volver a MALLI' activo sobre WhatsApp/YouTube" else "🪟 Activar botón 'Volver a MALLI' sobre WhatsApp/YouTube", fontWeight = FontWeight.Bold, color = if (overlayOk) MalliColors.Teal else MalliColors.Navy)
                    }
                    if (isXiaomiDevice()) {
                        OutlinedButton(
                            onClick = { openXiaomiBackgroundPopupPermission(context) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("📱 Xiaomi/Redmi: Permitir ventanas en segundo plano", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) {}
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (accOk) "✅ YouTube pantalla completa y saltar anuncios activo" else "⛶ Agrandar YouTube por voz y saltar anuncios", fontWeight = FontWeight.Bold, color = if (accOk) MalliColors.Teal else MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {}
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (writeOk) "✅ Brillo por voz y pantalla 90 s activos" else "☀️ Brillo por voz y pantalla 90 segundos", fontWeight = FontWeight.Bold, color = if (writeOk) MalliColors.Teal else MalliColors.Navy)
                    }
                }
            }

            // Mantenimiento, actualización OTA y piloto
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mantenimiento y Actualizaciones", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    Button(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.OTA_APK_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        Text("🔄 Buscar actualización de MALLI", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { PilotTelemetryExporter(repo).shareTelemetryReport(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("📊 Exportar métricas anónimas (Estudio Piloto)", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = onRestartWelcomeFlow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("🔁 Volver a mostrar bienvenida y permisos", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                    Button(
                        onClick = onExitMalliToNormalPhone,
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text("🚪 Salir de MALLI (Volver al teléfono normal)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
