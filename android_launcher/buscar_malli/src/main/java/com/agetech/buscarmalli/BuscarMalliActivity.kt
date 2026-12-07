package com.agetech.buscarmalli

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * App compañera "Buscar MALLI" (para el teléfono del Hijo / Familiar).
 * Permite localizar el teléfono con MALLI 1.0 AUNQUE el adulto mayor NO tenga datos móviles ni Wi-Fi,
 * usando GPS por satélite + señal telefónica SMS tradicional.
 *
 * Incluye confirmación real de envío de la red celular (sentIntent), soporte Dual-SIM y lectura
 * automática de la bandeja de entrada SMS (READ_SMS) como respaldo en teléfonos Xiaomi/Samsung.
 */
class BuscarMalliActivity : ComponentActivity() {

    companion object {
        private const val ACTION_SMS_SENT = "com.agetech.buscarmalli.SMS_SENT_RESULT"
    }

    private lateinit var store: BuscarMalliStore
    private val waitingForReply = mutableStateOf(false)
    private var lastRequestSentMs: Long = 0L

    private val smsPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val sendOk = results[Manifest.permission.SEND_SMS] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (sendOk) {
            BuscarMalliStore.publishStatus("✅ Permisos SMS activos. Ya puedes tocar 'Localizar ahora'.")
        } else {
            BuscarMalliStore.publishStatus("⚠️ Debes aceptar los permisos de SMS para poder enviar y leer la ubicación.")
        }
    }

    private val smsSentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val detail = when (resultCode) {
                Activity.RESULT_OK -> {
                    "📡 SMS enviado por la red celular. Esperando respuesta GPS del teléfono de ${store.parentName} (10 a 30 s)..."
                }
                SmsManager.RESULT_ERROR_NO_SERVICE -> {
                    waitingForReply.value = false
                    "❌ Sin señal celular para enviar el SMS. Verifica tu señal e intenta de nuevo."
                }
                SmsManager.RESULT_ERROR_RADIO_OFF -> {
                    waitingForReply.value = false
                    "❌ El teléfono está en modo avión. Desactívalo para enviar el SMS."
                }
                else -> {
                    waitingForReply.value = false
                    "❌ La operadora no envió el SMS (código $resultCode). Revisa que tengas saldo/paquete de SMS o prueba 'Enviar por app de Mensajes'."
                }
            }
            BuscarMalliStore.publishStatus(detail)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = BuscarMalliStore(this)

        val filter = IntentFilter(ACTION_SMS_SENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(smsSentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(smsSentReceiver, filter)
        }

        setContent {
            BuscarMalliScreen()
        }
    }

    override fun onResume() {
        super.onResume()
        scanInboxForRecentReply(sinceMs = System.currentTimeMillis() - 10 * 60_000L, silentIfNone = true)
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(smsSentReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun hasAllSmsPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestSmsPermissions() {
        smsPermLauncher.launch(
            arrayOf(
                Manifest.permission.SEND_SMS,
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(): SmsManager? {
        return try {
            val subId = SmsManager.getDefaultSmsSubscriptionId()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = getSystemService(SmsManager::class.java)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && base != null) {
                    base.createForSubscriptionId(subId)
                } else {
                    base
                }
            } else {
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    SmsManager.getSmsManagerForSubscriptionId(subId)
                } else {
                    SmsManager.getDefault()
                }
            }
        } catch (_: Exception) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(SmsManager::class.java)
                } else {
                    SmsManager.getDefault()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun sendLocateRequestSms(phone: String, code: String) {
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
        if (cleanPhone.length < 7 || code.isBlank()) {
            BuscarMalliStore.publishStatus("⚠️ Escribe el teléfono de tu familiar y el código secreto que aparece en MALLI → Ajustes de Familia.")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestSmsPermissions()
            BuscarMalliStore.publishStatus("⚠️ Acepta los permisos de SMS primero y vuelve a tocar 'Localizar ahora'.")
            return
        }
        try {
            val smsManager = resolveSmsManager()
            if (smsManager == null) {
                BuscarMalliStore.publishStatus("⚠️ Este teléfono no tiene servicio SMS disponible.")
                return
            }
            val cmd = BuscarMalliProtocol.buildRequestSms(code)
            val sentIntent = PendingIntent.getBroadcast(
                this,
                401,
                Intent(ACTION_SMS_SENT).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            lastRequestSentMs = System.currentTimeMillis()
            waitingForReply.value = true
            smsManager.sendTextMessage(cleanPhone, null, cmd, sentIntent, null)
            BuscarMalliStore.publishStatus("📤 Enviando SMS de solicitud a $cleanPhone...")
        } catch (e: Exception) {
            waitingForReply.value = false
            BuscarMalliStore.publishStatus("⚠️ No se pudo enviar el SMS (${e.localizedMessage ?: "revisa permisos"}). Prueba 'Enviar por app de Mensajes'.")
        }
    }

    /** Alternativa infalible si el fabricante bloquea el envío SMS en segundo plano: abre la app de Mensajes pre-llenada. */
    private fun openSystemSmsFallback(phone: String, code: String) {
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
        if (cleanPhone.length < 7 || code.isBlank()) {
            BuscarMalliStore.publishStatus("⚠️ Guarda primero el teléfono y el código secreto de 6 dígitos.")
            return
        }
        val cmd = BuscarMalliProtocol.buildRequestSms(code)
        lastRequestSentMs = System.currentTimeMillis()
        waitingForReply.value = true
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanPhone")).apply {
            putExtra("sms_body", cmd)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
            BuscarMalliStore.publishStatus("💬 Toca Enviar en tu app de Mensajes y luego vuelve aquí para ver el mapa.")
        } catch (_: Exception) {
        }
    }

    /**
     * Escanea la bandeja de entrada SMS reciente por si Xiaomi/Samsung entregó el mensaje
     * directamente en Mensajes sin despertar el BroadcastReceiver.
     */
    private fun scanInboxForRecentReply(sinceMs: Long, silentIfNone: Boolean): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            if (!silentIfNone) {
                requestSmsPermissions()
            }
            return false
        }
        val expectedCode = store.pairingCode.trim()
        val lastKnownTs = store.loadHistory().firstOrNull()?.receivedAtMs ?: 0L
        val thresholdMs = maxOf(sinceMs, lastKnownTs + 1000L)
        try {
            contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(thresholdMs.toString()),
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val bodyCol = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndex(Telephony.Sms.DATE)
                while (cursor.moveToNext()) {
                    val body = if (bodyCol >= 0) cursor.getString(bodyCol).orEmpty() else ""
                    val msgDate = if (dateCol >= 0) cursor.getLong(dateCol) else System.currentTimeMillis()
                    val fix = BuscarMalliProtocol.parseLocationReply(body)
                    if (fix != null && (expectedCode.isBlank() || fix.code.equals(expectedCode, ignoreCase = true))) {
                        store.recordLocationFix(fix.copy(receivedAtMs = msgDate))
                        waitingForReply.value = false
                        return true
                    }
                    val noFix = BuscarMalliProtocol.parseNoFixReply(body)
                    if (noFix != null && (expectedCode.isBlank() || noFix.code.equals(expectedCode, ignoreCase = true))) {
                        waitingForReply.value = false
                        BuscarMalliStore.publishStatus(
                            "⚠️ El teléfono respondió a las ${noFix.timeLabel} (Batería ${noFix.batteryPercent}%), pero está en un lugar cerrado sin señal GPS. Intenta en 1 minuto."
                        )
                        return true
                    }
                }
            }
        } catch (_: Exception) {
        }
        if (!silentIfNone) {
            BuscarMalliStore.publishStatus("🔎 Aún no llega respuesta SMS de ${store.parentName}. Verifica en MALLI → Ajustes de Familia (1234) → Buscar MALLI el 'Último registro' y que el teléfono tenga saldo SMS y GPS encendido.")
        }
        return false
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
        val isWaiting by waitingForReply
        val latest = history.firstOrNull()

        var parentName by remember { mutableStateOf(store.parentName) }
        var parentPhone by remember { mutableStateOf(store.parentPhone) }
        var pairingCode by remember { mutableStateOf(store.pairingCode) }
        var showPairing by remember { mutableStateOf(parentPhone.isBlank() || pairingCode.isBlank()) }

        // Mientras esperamos respuesta, revisar la bandeja SMS cada 4 s durante 90 s (respaldo infalible en Xiaomi/Samsung)
        LaunchedEffect(isWaiting, lastRequestSentMs) {
            if (!isWaiting) return@LaunchedEffect
            val start = lastRequestSentMs
            repeat(22) {
                delay(4_000L)
                if (!waitingForReply.value) return@LaunchedEffect
                if (scanInboxForRecentReply(sinceMs = start - 5_000L, silentIfNone = true)) {
                    return@LaunchedEffect
                }
            }
            if (waitingForReply.value) {
                waitingForReply.value = false
                BuscarMalliStore.publishStatus(
                    "⏱️ Pasó 1 minuto sin respuesta. Verifica en el teléfono de $parentName (MALLI → M 2s → 1234 → Buscar MALLI): 1) Que tenga saldo/señal SMS, 2) Que el código sea exacto, 3) Que SMS y GPS estén en ✅."
                )
            }
        }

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
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = statusMsg,
                                color = Color(0xFF134D3B),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isWaiting) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = teal)
                            }
                        }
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
                                if (!hasAllSmsPermissions()) {
                                    requestSmsPermissions()
                                } else {
                                    scanInboxForRecentReply(sinceMs = System.currentTimeMillis() - 15 * 60_000L, silentIfNone = false)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(
                                if (hasAllSmsPermissions()) "🔄 Revisar SMS" else "🔐 Permisos SMS",
                                fontWeight = FontWeight.Bold,
                                color = navy
                            )
                        }
                        OutlinedButton(
                            onClick = { showPairing = !showPairing },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (showPairing) "Ocultar datos" else "⚙️ Vincular", fontWeight = FontWeight.Bold, color = navy)
                        }
                    }

                    OutlinedButton(
                        onClick = { openSystemSmsFallback(parentPhone, pairingCode) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                    ) {
                        Text("💬 Enviar solicitud usando app normal de Mensajes", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = navy)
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
