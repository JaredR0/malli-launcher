package com.agetech.malli.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agetech.malli.security.SafeWebScanner
import com.agetech.malli.ui.theme.MalliColors
import java.io.ByteArrayInputStream

/**
 * Navegador "Buscar en Google" a PANTALLA COMPLETA (sin recortes ni doble scroll):
 * - Ocupa todo el alto disponible (weight(1f)) con viewport adaptable móvil real.
 * - Bloquea anuncios/popups en cada página vía SafeWebScanner.isAdRequest() y páginas falsas vía inspectUrl().
 * - Incluye botón "◀ Atrás", "🔑 Clave" y "🌐 Abrir en Chrome" si prefiere verlo fuera.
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
    val context = LocalContext.current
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Barra compacta superior para dejar máximo espacio al navegador (cero recortes)
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, MalliColors.Navy),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("← Inicio", fontWeight = FontWeight.Bold, color = MalliColors.Navy, fontSize = 14.sp)
            }
            OutlinedButton(
                onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("◀ Atrás", fontWeight = FontWeight.Bold, color = MalliColors.Navy, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { showSavePassDialog = true },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("🔑 Clave", fontWeight = FontWeight.Bold, color = MalliColors.Navy, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            FilledTonalButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("🌐", fontSize = 16.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar en Google…") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { navigateSafely(query) },
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text("🔎", fontSize = 18.sp)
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
                        "🛑 MALLI bloqueó una página peligrosa",
                        fontSize = (16f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.DangerInk
                    )
                    Text(blockedReason ?: "", fontSize = (14f * fontBump).sp, color = MalliColors.Ink)
                    Button(
                        onClick = {
                            blockedReason = null
                            activeUrl = "https://www.google.com"
                            webViewRef?.loadUrl(activeUrl)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                    ) {
                        Text("Regresar a Google seguro", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // WebView a PANTALLA COMPLETA (sin altura fija recortada, con bloqueo real de scripts de anuncios)
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (SafeWebScanner.isAdRequest(reqUrl)) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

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
