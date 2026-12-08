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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.Executors

/**
 * App compañera "Buscar MALLI" (para el teléfono del Hijo / Familiar).
 * 3 canales gratuitos / sin datos para localizar al adulto mayor:
 * 1. GRATIS por Wi-Fi / Internet (0 saldo SMS, cifrado AES-256-GCM con el código secreto de 6 dígitos).
 * 2. GRATIS SIN INTERNET ni saldo en el teléfono del padre: acceso directo a la Red Bluetooth comunitaria
 *    de Android (Google Encontrar mi dispositivo, que usa otros Android cercanos en la calle).
 * 3. Respaldo SMS celular tradicional (cuando sí hay saldo/plan SMS en zonas sin Wi-Fi).
 */
class BuscarMalliActivity : ComponentActivity() {

    companion object {
        private const val ACTION_SMS_SENT = "com.agetech.buscarmalli.SMS_SENT_RESULT"
    }

    private lateinit var store: BuscarMalliStore
    private val cloudExecutor = Executors.newSingleThreadExecutor()
    private val waitingForReply = mutableStateOf(false)
    private var lastRequestSentMs: Long = 0L

    private val smsPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val sendOk = results[Manifest.permission.SEND_SMS] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (sendOk) {
            BuscarMalliStore.publishStatus("✅ Permisos SMS activos.")
        } else {
            BuscarMalliStore.publishStatus("Puedes usar 'Localizar gratis por Wi-Fi' o 'Red Bluetooth de Google' sin permisos SMS.")
        }
    }

    private val smsSentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val detail = when (resultCode) {
                Activity.RESULT_OK -> {
                    "📡 SMS enviado por la red celular. Esperando respuesta GPS de ${store.parentName} (10 a 30 s)..."
                }
                SmsManager.RESULT_ERROR_NO_SERVICE -> {
                    waitingForReply.value = false
                    "❌ Sin señal celular para enviar SMS. Usa el botón verde gratis por Wi-Fi o la Red Bluetooth de Google."
                }
                SmsManager.RESULT_ERROR_RADIO_OFF -> {
                    waitingForReply.value = false
                    "❌ Modo avión activado."
                }
                else -> {
                    waitingForReply.value = false
                    "❌ Sin saldo SMS o envío bloqueado (código $resultCode). Usa el botón verde gratis por Wi-Fi (sin saldo) o la Red Bluetooth de Google."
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

    /** Canal 1: 100% GRATIS por Wi-Fi / Internet (0 saldo SMS, solo requiere el código de 6 dígitos). */
    private fun locateFreeViaCloud(code: String) {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (cleanCode.length < 4) {
            BuscarMalliStore.publishStatus("⚠️ Escribe primero el código secreto de 6 dígitos que aparece en MALLI → M (2 s) → 1234 → Buscar MALLI.")
            return
        }
        waitingForReply.value = true
        BuscarMalliStore.publishStatus("🌐 Buscando ubicación gratis y cifrada (sin saldo SMS)...")

        cloudExecutor.execute {
            val pingOk = FreeCloudLocatorClient.sendFreePing(cleanCode)
            if (!pingOk) {
                runOnUiThread {
                    waitingForReply.value = false
                    BuscarMalliStore.publishStatus("⚠️ Este teléfono no tiene Wi-Fi ni internet en este momento para consultar gratis.")
                }
                return@execute
            }

            var shownInitial = false
            val requestStartSec = System.currentTimeMillis() / 1000L
            for (attempt in 0..4) {
                if (attempt > 0) {
                    try { Thread.sleep(3500L) } catch (_: Exception) { break }
                }
                val res = FreeCloudLocatorClient.fetchLatestLocation(cleanCode)
                if (res.networkError) continue
                if (res.fix != null) {
                    val isFresh = res.serverTimestampSec >= requestStartSec - 25L
                    runOnUiThread {
                        store.recordLocationFix(res.fix)
                        if (isFresh) {
                            waitingForReply.value = false
                        } else if (!shownInitial) {
                            BuscarMalliStore.publishStatus(
                                "📍 Última ubicación registrada (${res.fix.timeLabel}, Batería ${res.fix.batteryPercent}%). Esperando actualización en vivo..."
                            )
                        }
                    }
                    shownInitial = true
                    if (isFresh) return@execute
                } else if (res.noFix != null && attempt >= 3) {
                    runOnUiThread {
                        waitingForReply.value = false
                        BuscarMalliStore.publishStatus(
                            "⚠️ El teléfono respondió a las ${res.noFix.timeLabel} (Batería ${res.noFix.batteryPercent}%), pero aún no tenía señal GPS. Pide encender GPS o abre la Red Bluetooth de Google."
                        )
                    }
                    return@execute
                }
            }

            runOnUiThread {
                waitingForReply.value = false
                if (!shownInitial) {
                    BuscarMalliStore.publishStatus(
                        "ℹ️ No hay una ubicación Wi-Fi reciente en las últimas 24 h. Si tu familiar salió sin datos ni saldo, toca el botón azul 'Red Bluetooth Sin Internet de Google' abajo."
                    )
                }
            }
        }
    }

    /** Canal 2: 100% GRATIS cuando el teléfono del adulto mayor está en la calle SIN internet y SIN saldo. */
    private fun openGoogleOfflineBluetoothNetwork() {
        val fmdApp = packageManager.getLaunchIntentForPackage("com.google.android.apps.adm")
        if (fmdApp != null) {
            fmdApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(fmdApp)
                return
            } catch (_: Exception) {
            }
        }
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/android/find/"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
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
            BuscarMalliStore.publishStatus("⚠️ Para el respaldo SMS necesitas guardar el número de teléfono y el código secreto en 'Vincular'.")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestSmsPermissions()
            BuscarMalliStore.publishStatus("⚠️ Acepta permisos SMS y vuelve a intentar (requiere saldo SMS).")
            return
        }
        try {
            val smsManager = resolveSmsManager()
            if (smsManager == null) {
                BuscarMalliStore.publishStatus("⚠️ Servicio SMS no disponible en este teléfono.")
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
            BuscarMalliStore.publishStatus("📤 Enviando SMS a $cleanPhone (requiere saldo SMS)...")
        } catch (e: Exception) {
            waitingForReply.value = false
            BuscarMalliStore.publishStatus("⚠️ No se pudo enviar SMS (${e.localizedMessage ?: "sin saldo/permiso"}). Usa los botones gratuitos de arriba.")
        }
    }

    private fun scanInboxForRecentReply(sinceMs: Long, silentIfNone: Boolean): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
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
                            "⚠️ El teléfono respondió a las ${noFix.timeLabel} (Batería ${noFix.batteryPercent}%), pero sin señal GPS."
                        )
                        return true
                    }
                }
            }
        } catch (_: Exception) {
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
        var showPairing by remember { mutableStateOf(pairingCode.isBlank()) }

        // Respaldo de bandeja SMS si el usuario usó el botón SMS
        LaunchedEffect(lastRequestSentMs) {
            if (lastRequestSentMs == 0L) return@LaunchedEffect
            val start = lastRequestSentMs
            repeat(15) {
                delay(4_000L)
                if (!waitingForReply.value) return@LaunchedEffect
                if (scanInboxForRecentReply(sinceMs = start - 5_000L, silentIfNone = true)) {
                    return@LaunchedEffect
                }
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
                                "Localizador familiar 100% GRATIS (sin saldo SMS) por Wi-Fi cifrado + Red Bluetooth Sin Internet de Google.",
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

                    // Botón 1 (PRINCIPAL): 100% GRATIS sin saldo SMS
                    Button(
                        onClick = { locateFreeViaCloud(pairingCode) },
                        colors = ButtonDefaults.buttonColors(containerColor = teal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                    ) {
                        Text(
                            "📍 Localizar a $parentName (Gratis / sin saldo)",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Botón 2: SIN INTERNET NI SALDO en el teléfono del adulto mayor (Red Bluetooth comunitaria de Android)
                    Button(
                        onClick = { openGoogleOfflineBluetoothNetwork() },
                        colors = ButtonDefaults.buttonColors(containerColor = navy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) {
                        Text(
                            "🔵 Localizar SIN INTERNET ni saldo (Red Bluetooth Google)",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showPairing = !showPairing },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (showPairing) "Ocultar código" else "⚙️ Código / Vincular", fontWeight = FontWeight.Bold, color = navy)
                        }
                        OutlinedButton(
                            onClick = { sendLocateRequestSms(parentPhone, pairingCode) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("📡 Respaldo SMS", fontWeight = FontWeight.Bold, color = navy)
                        }
                    }

                    // Tarjeta de vinculación (solo requiere el código de 6 dígitos para funcionar gratis)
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
                                    "En el teléfono de tu familiar abre MALLI → mantén presionada la 'M' arriba → clave 1234 → 'Buscar MALLI' y copia aquí el código de 6 dígitos.",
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
                                    value = pairingCode,
                                    onValueChange = { if (it.length <= 10) pairingCode = it.filter(Char::isLetterOrDigit) },
                                    label = { Text("Código secreto de 6 dígitos de MALLI (obligatorio)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = parentPhone,
                                    onValueChange = { parentPhone = it },
                                    label = { Text("Teléfono de tu familiar (opcional, solo para llamar o SMS)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        store.parentName = parentName.trim().ifBlank { "Mi Familiar" }
                                        store.parentPhone = parentPhone.trim()
                                        store.pairingCode = pairingCode.trim().uppercase(Locale.US)
                                        showPairing = false
                                        BuscarMalliStore.publishStatus("✅ Código guardado. Toca el botón verde 'Localizar (Gratis / sin saldo)'.")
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
                                    if (parentPhone.isNotBlank()) {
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
