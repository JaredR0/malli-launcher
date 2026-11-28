package com.agetech.buscarmalli

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

/**
 * App compañera "Buscar MALLI" (para el teléfono del Hijo / Familiar).
 * Permite localizar el teléfono con MALLI 1.0 AUNQUE el adulto mayor NO tenga datos móviles ni Wi-Fi,
 * usando GPS por satélite + señal telefónica SMS tradicional.
 */
class BuscarMalliActivity : ComponentActivity() {

    private lateinit var store: BuscarMalliStore

    private val smsPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        BuscarMalliStore.publishStatus("Permisos de señal SMS listos. Ya puedes presionar 'Localizar ahora'.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = BuscarMalliStore(this)
        setContent {
            BuscarMalliScreen()
        }
    }

    @Suppress("DEPRECATION")
    private fun sendLocateRequestSms(phone: String, code: String) {
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
        if (cleanPhone.length < 7 || code.isBlank()) {
            BuscarMalliStore.publishStatus("⚠️ Escribe el teléfono de tu familiar y el código secreto que aparece en MALLI → Ajustes de Familia.")
            return
        }
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            } ?: return
            val cmd = BuscarMalliProtocol.buildRequestSms(code)
            smsManager.sendTextMessage(cleanPhone, null, cmd, null, null)
            BuscarMalliStore.publishStatus("📡 Solicitud enviada sin datos (vía SMS). Esperando respuesta GPS del teléfono de ${store.parentName} (10 a 20 s)...")
        } catch (_: Exception) {
            BuscarMalliStore.publishStatus("⚠️ Falta el permiso de SMS. Toca 'Activar permisos SMS' arriba y vuelve a intentar.")
        }
    }

    private fun openGoogleMaps(lat: Double, lon: Double) {
        val latS = String.format(Locale.US, "%.6f", lat)
        val lonS = String.format(Locale.US, "%.6f", lon)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$latS,$lonS"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun dialParent(phone: String) {
        val clean = phone.replace(Regex("[^0-9+]"), "")
        if (clean.isBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun BuscarMalliScreen() {
        val navy = Color(0xFF1B365D)
        val teal = Color(0xFF1D6352)
        val screenBg = Color(0xFFF5F7FA)
        val border = Color(0xFFD5DFEA)

        val history by BuscarMalliStore.historyFlow.collectAsState()
        val statusMsg by BuscarMalliStore.statusMessageFlow.collectAsState()
        val latest = history.firstOrNull()

        var parentName by remember { mutableStateOf(store.parentName) }
        var parentPhone by remember { mutableStateOf(store.parentPhone) }
        var pairingCode by remember { mutableStateOf(store.pairingCode) }
        var showPairing by remember { mutableStateOf(parentPhone.isBlank() || pairingCode.isBlank()) }

        val currentDensity = LocalDensity.current
        val normalizedDensity = Density(currentDensity.density, currentDensity.fontScale.coerceIn(1.0f, 1.18f))

        CompositionLocalProvider(LocalDensity provides normalizedDensity) {
            MaterialTheme {
                Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(screenBg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Encabezado
                Card(
                    colors = CardDefaults.cardColors(containerColor = navy),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📍 Buscar MALLI", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Localizador familiar SIN INTERNET en el teléfono del adulto mayor (GPS por satélite + SMS).",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 14.sp
                        )
                    }
                }

                // Estado actual
                Surface(
                    color = Color(0xFFEBF6F1),
                    border = BorderStroke(1.5.dp, Color(0xFF8BC7AE)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMsg,
                        color = Color(0xFF134D3B),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Botón gigante principal para localizar
                Button(
                    onClick = { sendLocateRequestSms(parentPhone, pairingCode) },
                    colors = ButtonDefaults.buttonColors(containerColor = teal),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                ) {
                    Text("📍 Localizar a $parentName ahora (Sin datos)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            smsPermLauncher.launch(
                                arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("🔐 Permisos SMS", fontWeight = FontWeight.Bold, color = navy)
                    }
                    OutlinedButton(
                        onClick = { showPairing = !showPairing },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(if (showPairing) "Ocultar datos" else "⚙️ Vincular", fontWeight = FontWeight.Bold, color = navy)
                    }
                }

                // Tarjeta de vinculación con el teléfono MALLI del padre/madre
                if (showPairing) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.5.dp, border),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Vincular con el teléfono MALLI de tu familiar", fontWeight = FontWeight.Bold, color = navy, fontSize = 17.sp)
                            Text(
                                "En el teléfono de tu familiar abre MALLI → mantén presionada la 'M' arriba → Ajustes de Familia (1234) → 'Buscar MALLI' para ver el código de 6 dígitos.",
                                fontSize = 13.sp,
                                color = Color(0xFF46586E)
                            )
                            OutlinedTextField(
                                value = parentName,
                                onValueChange = { parentName = it },
                                label = { Text("Nombre (ej. Papá / Mamá)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = parentPhone,
                                onValueChange = { parentPhone = it },
                                label = { Text("Número de teléfono de tu familiar") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = pairingCode,
                                onValueChange = { if (it.length <= 10) pairingCode = it.filter(Char::isLetterOrDigit) },
                                label = { Text("Código secreto de 6 dígitos de MALLI") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    store.parentName = parentName.trim().ifBlank { "Mi Familiar" }
                                    store.parentPhone = parentPhone.trim()
                                    store.pairingCode = pairingCode.trim().uppercase(Locale.US)
                                    showPairing = false
                                    BuscarMalliStore.publishStatus("✅ Teléfono de ${store.parentName} vinculado correctamente.")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = navy),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            ) {
                                Text("Guardar vinculación", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Mapa en vivo + última ubicación exacta recibida
                if (latest != null) {
                    val mapUrl = remember(latest.latitude, latest.longitude) {
                        BuscarMalliProtocol.buildOsmEmbedUrl(latest.latitude, latest.longitude)
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.5.dp, teal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "📌 Última ubicación de $parentName (${latest.timeLabel})",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = navy
                            )
                            Text(
                                "🔋 Batería: ${latest.batteryPercent}%   ·   🎯 Precisión: ±${latest.accuracyMeters} m",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = teal
                            )
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(270.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        webViewClient = WebViewClient()
                                        loadUrl(mapUrl)
                                    }
                                },
                                update = { wv ->
                                    if (wv.url != mapUrl) wv.loadUrl(mapUrl)
                                }
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { openGoogleMaps(latest.latitude, latest.longitude) },
                                    colors = ButtonDefaults.buttonColors(containerColor = navy),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.2f).heightIn(min = 52.dp)
                                ) {
                                    Text("🗺️ Ir en Google Maps", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { dialParent(parentPhone) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.9f).heightIn(min = 52.dp)
                                ) {
                                    Text("📞 Llamar", fontWeight = FontWeight.Bold, color = teal)
                                }
                            }
                        }
                    }
                }

                // Historial reciente
                if (history.size > 1) {
                    Text("Historial reciente", fontWeight = FontWeight.Bold, color = navy, fontSize = 17.sp)
                    history.drop(1).take(5).forEach { fix ->
                        OutlinedButton(
                            onClick = { openGoogleMaps(fix.latitude, fix.longitude) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "🕒 ${fix.timeLabel} · ${"%.5f".format(Locale.US, fix.latitude)}, ${"%.5f".format(Locale.US, fix.longitude)} · 🔋 ${fix.batteryPercent}%",
                                color = navy,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
