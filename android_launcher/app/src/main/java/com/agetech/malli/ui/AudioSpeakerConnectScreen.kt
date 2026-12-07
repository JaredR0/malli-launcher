package com.agetech.malli.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * App integrada "Conectar tu Bocina o Audífonos" 100% dentro de MALLI (sin sacar al usuario a Ajustes).
 * - Busca aparatos cercanos reales (BluetoothAdapter.startDiscovery + BroadcastReceiver ACTION_FOUND).
 * - Muestra primero tus bocinas/audífonos guardados y luego los aparatos cercanos detectados.
 * - Enlaza / conecta directamente en 1 toque dentro de MALLI.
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
    val adapter = remember { (context.getSystemService(BluetoothManager::class.java))?.adapter }

    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var nearbyDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Enciende tu bocina o tus audífonos y toca 'Buscar aparatos cerca de mí'.") }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun loadPairedList() {
        if (adapter == null || !hasScanPermission()) return
        try {
            val allPaired = adapter.bondedDevices?.toList().orEmpty()
            val audioFirst = allPaired.sortedByDescending { dev ->
                dev.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            }
            pairedDevices = audioFirst
        } catch (_: Exception) {
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        loadPairedList()
        try {
            if (adapter?.isEnabled == true && hasScanPermission()) {
                adapter.cancelDiscovery()
                adapter.startDiscovery()
                isScanning = true
                statusMessage = "🔎 Buscando tu bocina o audífonos cerca de ti… espera unos segundos."
            }
        } catch (_: Exception) {
        }
    }

    fun startInAppScan() {
        if (adapter == null) {
            statusMessage = "Este teléfono no cuenta con conexión inalámbrica de sonido."
            return
        }
        if (!adapter.isEnabled) {
            statusMessage = "Permite encender la conexión de sonido para buscar tu bocina o audífonos."
            try {
                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } catch (_: Exception) {
            }
            return
        }
        loadPairedList()
        nearbyDevices = emptyList()
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            val started = adapter.startDiscovery()
            isScanning = started
            statusMessage = if (started) {
                "🔎 Buscando bocinas y audífonos encendidos cerca de ti…"
            } else {
                "Toca tu aparato abajo para conectarlo."
            }
        } catch (_: Exception) {
            isScanning = false
            statusMessage = "Toca 'Permitir buscar bocinas' para empezar."
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasScanPermission()) {
            startInAppScan()
        } else {
            statusMessage = "Necesito tu permiso para buscar bocinas y audífonos cercanos."
        }
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val name = try { dev.name } catch (_: Exception) { null }
                        if (name.isNullOrBlank()) return
                        val addr = dev.address ?: return
                        if (nearbyDevices.none { it.address == addr } && pairedDevices.none { it.address == addr }) {
                            nearbyDevices = nearbyDevices + dev
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        isScanning = false
                        statusMessage = if (nearbyDevices.isNotEmpty() || pairedDevices.isNotEmpty()) {
                            "Listo. Toca el nombre de tu bocina o audífonos abajo para conectarlos:"
                        } else {
                            "No encontré bocinas nuevas cerca. Verifica que tu bocina esté encendida y vuelve a buscar."
                        }
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                        if (state == BluetoothDevice.BOND_BONDED) {
                            loadPairedList()
                            statusMessage = "✅ ¡Listo! Tu aparato quedó conectado y guardado."
                            onSpeak("Listo, tu bocina o audífonos quedaron conectados.")
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        if (hasScanPermission()) {
            startInAppScan()
        } else {
            val req = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            btPermLauncher.launch(req)
        }

        onDispose {
            try {
                adapter?.cancelDiscovery()
            } catch (_: Exception) {
            }
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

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
                if (isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Button(
                    onClick = {
                        if (hasScanPermission()) {
                            startInAppScan()
                            onSpeak("Buscando bocinas y audífonos encendidos cerca de ti.")
                        } else {
                            val req = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                            btPermLauncher.launch(req)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                ) {
                    Text(
                        if (isScanning) "🔎 Buscando aparatos…" else "🔎 Buscar bocina o audífonos cerca de mí",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (pairedDevices.isNotEmpty()) {
            Text("Tus aparatos guardados", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            pairedDevices.forEach { dev ->
                SpeakerDeviceCard(
                    device = dev,
                    isPaired = true,
                    fontBump = fontBump,
                    onConnect = {
                        try {
                            adapter?.cancelDiscovery()
                            dev.createBond()
                            val n = dev.name ?: "tu bocina"
                            statusMessage = "🔊 Conectando con $n… Asegúrate de que esté encendida."
                            onSpeak("Conectando con $n.")
                        } catch (_: Exception) {
                        }
                    }
                )
            }
        }

        if (nearbyDevices.isNotEmpty()) {
            Text("Aparatos encendidos encontrados ahora", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Teal)
            nearbyDevices.forEach { dev ->
                SpeakerDeviceCard(
                    device = dev,
                    isPaired = false,
                    fontBump = fontBump,
                    onConnect = {
                        try {
                            adapter?.cancelDiscovery()
                            dev.createBond()
                            val n = dev.name ?: "aparato nuevo"
                            statusMessage = "🔗 Enlazando con $n… acepta el aviso si aparece en pantalla."
                            onSpeak("Enlazando con $n.")
                        } catch (_: Exception) {
                        }
                    }
                )
            }
        }

        TextButton(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("¿No aparece? Abrir lista avanzada del teléfono", color = MalliColors.InkMuted, fontSize = 14.sp)
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun SpeakerDeviceCard(
    device: BluetoothDevice,
    isPaired: Boolean,
    fontBump: Float,
    onConnect: () -> Unit
) {
    val name = try { device.name ?: "Aparato de sonido" } catch (_: Exception) { "Aparato de sonido" }
    val isAudio = try {
        device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
    } catch (_: Exception) {
        false
    }
    val emoji = if (isAudio) "🔊" else "🎧"

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, if (isPaired) MalliColors.SafeBorder else MalliColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$emoji $name", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            Text(
                if (isPaired) "Guardado en tu teléfono" else "Detectado cerca ahora",
                fontSize = (14f * fontBump).sp,
                color = MalliColors.InkMuted
            )
            Button(
                onClick = onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Text(if (isPaired) "✅ Conectar ahora" else "🔗 Enlazar y conectar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
