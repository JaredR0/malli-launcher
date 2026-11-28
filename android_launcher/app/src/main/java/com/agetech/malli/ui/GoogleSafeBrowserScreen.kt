package com.agetech.malli.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agetech.malli.security.SafeWebScanner
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Navegador "Buscar en Google" con escudo preventivo en tiempo real (SafeWebScanner).
 * - Revisa cada página antes de entrar y detiene páginas falsas o descargas peligrosas.
 * - Permite guardar una contraseña del sitio actual directamente en la Bóveda de Contraseñas.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleSafeBrowserScreen(
    fontBump: Float,
    initialQuery: String,
    onBlockedSite: (String) -> Unit,
    onQuickSavePassword: (service: String, username: String, password: String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    var activeUrl by remember {
        mutableStateOf(
            if (initialQuery.isNotBlank()) {
                "https://www.google.com/search?q=${Uri.encode(initialQuery)}"
            } else {
                "https://www.google.com"
            }
        )
    }
    var blockedReason by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showSavePassDialog by remember { mutableStateOf(false) }

    fun navigateSafely(rawInput: String) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank()) return
        val candidateUrl = if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
            cleaned
        } else if (cleaned.contains(".") && !cleaned.contains(" ")) {
            "https://$cleaned"
        } else {
            "https://www.google.com/search?q=${Uri.encode(cleaned)}"
        }

        val verdict = SafeWebScanner.inspectUrl(candidateUrl)
        if (!verdict.allowed) {
            blockedReason = verdict.reason
            onBlockedSite(verdict.reason)
        } else {
            blockedReason = null
            activeUrl = candidateUrl
            webViewRef?.loadUrl(candidateUrl)
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            query = initialQuery
            navigateSafely(initialQuery)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🔎 Buscar en Google (Seguro)", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("¿Qué deseas buscar hoy?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { navigateSafely(query) },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.2f).heightIn(min = 52.dp)
                    ) {
                        Text("🔎 Buscar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showSavePassDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text("🔑 Guardar clave", fontSize = (14f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                }
            }
        }

        if (blockedReason != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MalliColors.DangerBg),
                border = BorderStroke(2.dp, MalliColors.DangerBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "🛑 MALLI te protegió de una página peligrosa",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.DangerInk
                    )
                    Text(blockedReason ?: "", fontSize = (15f * fontBump).sp, color = MalliColors.Ink)
                    Button(
                        onClick = {
                            blockedReason = null
                            activeUrl = "https://www.google.com"
                            webViewRef?.loadUrl(activeUrl)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Regresar a Google seguro", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Surface(
            color = MalliColors.SafeBg,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MalliColors.SafeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "🛡️ MALLI revisa cada enlace antes de abrirlo para evitar engaños.",
                fontSize = (13f * fontBump).sp,
                fontWeight = FontWeight.SemiBold,
                color = MalliColors.SafeInk,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(430.dp)
                    .clip(RoundedCornerShape(14.dp)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString() ?: return false
                                val verdict = SafeWebScanner.inspectUrl(nextUrl)
                                if (!verdict.allowed) {
                                    blockedReason = verdict.reason
                                    onBlockedSite(verdict.reason)
                                    return true
                                }
                                blockedReason = null
                                activeUrl = nextUrl
                                return false
                            }
                        }
                        loadUrl(activeUrl)
                        webViewRef = this
                    }
                }
            )
        }
    }

    if (showSavePassDialog) {
        var svc by remember { mutableStateOf(query.ifBlank { "Página de internet" }) }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePassDialog = false },
            title = { Text("🔑 Guardar contraseña en tu bóveda", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = svc, onValueChange = { svc = it }, label = { Text("Nombre de la página") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Tu correo o usuario") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Tu contraseña") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (svc.isNotBlank() && pass.isNotBlank()) {
                            onQuickSavePassword(svc.trim(), user.trim(), pass.trim())
                            showSavePassDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar con seguridad", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePassDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
