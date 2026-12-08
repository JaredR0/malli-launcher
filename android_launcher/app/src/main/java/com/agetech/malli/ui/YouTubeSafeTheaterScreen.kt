package com.agetech.malli.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agetech.malli.security.SafeWebScanner
import com.agetech.malli.ui.theme.MalliColors
import java.io.ByteArrayInputStream

object YouTubeAdBlocker {

    private val blockedUrlFragments = listOf(
        "/pagead/",
        "/ptracking",
        "/api/stats/ads",
        "/api/stats/atr",
        "/get_midroll_info",
        "/youtubei/v1/log_event",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "adservice.google.",
        "ad_break",
        "&adformat=",
        "?adformat="
    )

    fun isYouTubeAdRequest(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase()
        if (lower.isBlank()) return false
        // Nunca bloquear flujo real del video ni miniaturas ni interfaz base
        if (lower.contains("googlevideo.com") || lower.contains("ytimg.com") || lower.contains("ggpht.com")) {
            return false
        }
        if (blockedUrlFragments.any { lower.contains(it) }) return true
        return SafeWebScanner.isAdRequest(lower)
    }

    /**
     * Script ligero inyectado en m.youtube.com:
     * 1. Oculta tarjetas patrocinadas y banners de anuncios en el feed.
     * 2. Apenas aparece un anuncio de video (.ad-showing / .ad-interrupting), lo silencia,
     *    lo adelanta al final al instante (16x + currentTime = duration) y presiona cualquier
     *    botón de Saltar/Omitir; al empezar el video real, devuelve sonido y velocidad normal 1x.
     */
    const val AD_ELIMINATOR_JS = """
        (function() {
            if (window.__malliYtAdBlockerInstalled) return;
            window.__malliYtAdBlockerInstalled = true;

            var style = document.createElement('style');
            style.textContent = [
                'ytm-promoted-sparkles-web-renderer',
                'ytm-promoted-video-renderer',
                'ad-slot-renderer',
                'ytm-companion-ad-renderer',
                'ytm-statement-banner-renderer',
                '.ytp-ad-overlay-container',
                '.ytp-ad-message-container',
                '.ytp-ad-image-overlay',
                'ytm-mealbar-promo-renderer',
                'ytm-banner-promo-renderer'
            ].join(',') + ' { display: none !important; visibility: hidden !important; height: 0 !important; }';
            (document.head || document.documentElement).appendChild(style);

            function sweepAds() {
                try {
                    var skipSelectors = [
                        '.ytp-skip-ad-button',
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        '.ytp-ad-skip-button-slot button',
                        '.ytp-ad-skip-button-container button',
                        'button.ytp-skip-ad-button',
                        'button[aria-label*="Saltar"]',
                        'button[aria-label*="Omitir"]',
                        'button[aria-label*="Skip"]'
                    ];
                    for (var i = 0; i < skipSelectors.length; i++) {
                        var btn = document.querySelector(skipSelectors[i]);
                        if (btn && btn.offsetParent !== null) {
                            btn.click();
                        }
                    }

                    var player = document.querySelector('.html5-video-player');
                    var adOverlay = document.querySelector(
                        '.ytp-ad-player-overlay, .ytp-ad-player-overlay-layout, .ytp-ad-text, .ad-showing, .ad-interrupting, .ytm-ad-badge'
                    );
                    var isAd = (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) || !!adOverlay;
                    var video = document.querySelector('video.html5-main-video') || document.querySelector('video');

                    if (isAd && video) {
                        video.muted = true;
                        if (video.playbackRate < 16) video.playbackRate = 16;
                        if (isFinite(video.duration) && video.duration > 0.4 && video.currentTime < video.duration - 0.25) {
                            video.currentTime = video.duration - 0.1;
                        }
                        if (video.paused) { try { video.play(); } catch(e) {} }
                        window.__malliMutedAd = true;
                    } else if (!isAd && video && window.__malliMutedAd) {
                        video.muted = false;
                        video.playbackRate = 1;
                        window.__malliMutedAd = false;
                    }
                } catch (e) {}
            }

            sweepAds();
            setInterval(sweepAds, 250);
            try {
                new MutationObserver(sweepAds).observe(document.documentElement, { childList: true, subtree: true });
            } catch (e) {}
        })();
    """

    const val TOGGLE_FULLSCREEN_JS = """
        (function() {
            var fsBtn = document.querySelector(
                '.fullscreen-icon, button.fullscreen-icon, .ytp-fullscreen-button, button[aria-label*="Pantalla completa"], button[aria-label*="pantalla completa"], button[aria-label*="Full screen"], button[aria-label*="full screen"]'
            );
            if (fsBtn) { fsBtn.click(); return; }
            var video = document.querySelector('video');
            if (video && video.requestFullscreen) {
                video.requestFullscreen().catch(function(){});
            } else if (video && video.webkitEnterFullscreen) {
                try { video.webkitEnterFullscreen(); } catch(e) {}
            }
        })();
    """
}

/**
 * Reproductor integrado de YouTube SIN ANUNCIOS dentro de MALLI:
 * - Bloquea anuncios de feed/banner y salta/adelanta anuncios de video automáticamente en ~0.2 s
 *   sin depender de VPN ni de Accesibilidad restringida de Xiaomi/Samsung.
 * - Soporta pantalla completa horizontal real (botón grande "⛶ Agrandar" o el ícono del video).
 * - Botón grande "⬅️ VOLVER" siempre accesible que detiene el video limpiamente sin dejar ventanitas flotantes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSafeTheaterScreen(
    fontBump: Float,
    initialQuery: String,
    onOpenExternalYouTubeApp: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val startUrl = remember(initialQuery) {
        if (initialQuery.isNotBlank()) {
            "https://m.youtube.com/results?search_query=${Uri.encode(initialQuery.trim())}"
        } else {
            "https://m.youtube.com"
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var manualLandscape by remember { mutableStateOf(false) }

    val isFullscreen = customFullscreenView != null || manualLandscape

    fun exitFullscreenOnly() {
        manualLandscape = false
        try {
            customViewCallback?.onCustomViewHidden()
        } catch (_: Exception) {
        }
        customFullscreenView = null
        customViewCallback = null
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    fun exitYouTubeCompletely() {
        exitFullscreenOnly()
        try {
            webViewRef?.onPause()
            webViewRef?.loadUrl("about:blank")
        } catch (_: Exception) {
        }
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            try {
                webViewRef?.onPause()
                webViewRef?.destroy()
            } catch (_: Exception) {
            }
            webViewRef = null
        }
    }

    BackHandler {
        when {
            isFullscreen -> exitFullscreenOnly()
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> exitYouTubeCompletely()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Barra superior limpia, siempre debajo de la cámara: VOLVER grande + Agrandar video
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MalliColors.Navy)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { exitYouTubeCompletely() },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text(
                        "⬅️ VOLVER",
                        fontSize = (15f * fontBump).sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!isFullscreen) {
                    OutlinedButton(
                        onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text("◀", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = {
                        if (isFullscreen) {
                            exitFullscreenOnly()
                        } else {
                            manualLandscape = true
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            webViewRef?.evaluateJavascript(YouTubeAdBlocker.TOGGLE_FULLSCREEN_JS, null)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF254A7C)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                ) {
                    Text(
                        if (isFullscreen) "↙️ Normal" else "⛶ Agrandar",
                        fontSize = (14.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (!isFullscreen) {
                    TextButton(
                        onClick = {
                            exitFullscreenOnly()
                            try { webViewRef?.onPause() } catch (_: Exception) {}
                            onOpenExternalYouTubeApp()
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text("↗️ App", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Contenido de YouTube (o vista nativa de pantalla completa)
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(AndroidColor.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    customFullscreenView = view
                                    customViewCallback = callback
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customViewCallback = null
                                    manualLandscape = false
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    if (YouTubeAdBlocker.isYouTubeAdRequest(reqUrl)) {
                                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    view?.evaluateJavascript(YouTubeAdBlocker.AD_ELIMINATOR_JS, null)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val next = request?.url?.toString().orEmpty()
                                    // Mantener todos los enlaces de YouTube dentro del reproductor sin anuncios
                                    if (next.startsWith("http://") || next.startsWith("https://")) {
                                        return false
                                    }
                                    return true
                                }
                            }

                            loadUrl(startUrl)
                            webViewRef = this
                        }
                    }
                )

                val fsView = customFullscreenView
                if (fsView != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                setBackgroundColor(AndroidColor.BLACK)
                                (fsView.parent as? ViewGroup)?.removeView(fsView)
                                addView(
                                    fsView,
                                    FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
