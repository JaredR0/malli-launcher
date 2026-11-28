package com.agetech.malli.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * App "Conectar tu Bocina o Audífonos" (CERO jerga técnica 'Bluetooth' en la pantalla).
 * Filtra únicamente aparatos de sonido (AUDIO_VIDEO) y guía la conexión en un solo toque.
 */
@SuppressLint("MissingPermission")
@Composable
fun AudioSpeakerConnectScreen(
    fontBump: Float,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var audioDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var statusMessage by remember { mutableStateOf("Enciende tu bocina o tus audífonos. MALLI los está buscando cerca de ti...") }

    fun refreshAudioDevices() {
        try {
            val bm = context.getSystemService(BluetoothManager::class.java)
            val adapter = bm?.adapter
            if (adapter == null || !adapter.isEnabled) {
                statusMessage = "Toca el botón de abajo para encender la conexión de sonido y buscar tu bocina o audífonos."
                audioDevices = emptyList()
                return
            }
            val pairedAudio = adapter.bondedDevices
                ?.filter { dev ->
                    dev.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
                }
                ?.toList()
                ?: emptyList()
            audioDevices = pairedAudio
            statusMessage = if (pairedAudio.isNotEmpty()) {
                "Toca tu bocina o audífonos abajo para conectarlos:"
            } else {
                "Enciende tu bocina o audífonos y toca 'Buscar un aparato nuevo' para enlazarlo por primera vez."
            }
        } catch (_: Exception) {
            statusMessage = "Toca 'Buscar un aparato nuevo' para conectar tu bocina o tus audífonos."
        }
    }

    LaunchedEffect(Unit) { refreshAudioDevices() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🔊 Conectar Bocina o Audífonos", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(statusMessage, fontSize = (16f * fontBump).sp, color = MalliColors.Ink)

                audioDevices.forEach { dev ->
                    val friendlyName = try { dev.name ?: "Aparato de sonido" } catch (_: Exception) { "Aparato de sonido" }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MalliColors.ScreenBg),
                        border = BorderStroke(1.dp, MalliColors.Border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("🔊 $friendlyName", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            Button(
                                onClick = {
                                    try {
                                        dev.createBond()
                                        onSpeak("Conectando con $friendlyName. Asegúrate de que esté encendido.")
                                    } catch (_: Exception) {
                                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            ) {
                                Text("✅ Conectar aquí", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSpeak("Abriendo la lista para buscar tu bocina o tus audífonos nuevos.")
                        try {
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text("🔎 Buscar bocina o audífonos nuevos", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { refreshAudioDevices() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Text("🔄 Volver a revisar", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                }
            }
        }
    }
}
