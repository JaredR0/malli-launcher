package com.agetech.malli.security

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.agetech.malli.system.MalliOverlayService

/**
 * Capa 2: Servicio de Accesibilidad local con tres ayudas directas:
 * 1. Auto-salta anuncios en YouTube apenas termina el contador ("Omitir" / "Saltar anuncio" / "Skip").
 * 2. Agranda videos de YouTube a pantalla completa acostada (tocando el botón oficial o con el gesto
 *    nativo de deslizar hacia arriba sobre el reproductor, funcionando en todas las versiones de YouTube).
 * 3. Protege contra publicación accidental en Historias / Estados de WhatsApp, Facebook e Instagram.
 *
 * Privacidad: procesa únicamente etiquetas de pantalla en memoria volátil y jamás almacena textos.
 */
class MalliGuardianAccessibilityService : AccessibilityService() {

    companion object {
        private const val YOUTUBE_PKG = "com.google.android.youtube"

        @Volatile
        var instance: MalliGuardianAccessibilityService? = null

        @Volatile
        var suppressStoryPromptUntilMs: Long = 0L

        @Volatile
        var currentForegroundPackage: String = ""

        fun navigateBackSafely() {
            instance?.performGlobalAction(GLOBAL_ACTION_BACK)
        }

        /**
         * Determina si un texto/descripción corresponde a un botón de saltar anuncio YA disponible
         * (descarta los contadores con números como "Omitir en 4", "Saltar en 3 s", "5").
         */
        fun isReadySkipAdLabel(rawLabel: String): Boolean {
            val clean = rawLabel.lowercase().trim()
            if (clean.isBlank()) return false
            if (clean.any { it.isDigit() }) return false
            if (clean.contains("en ") || clean.contains("in ")) return false
            val valid = listOf("saltar anuncio", "omitir anuncio", "saltar anuncios", "omitir anuncios", "saltar", "omitir", "skip ad", "skip ads", "skip")
            return valid.any { clean == it || clean.startsWith("$it ") }
        }

        /**
         * Activa o sale de pantalla completa en YouTube.
         * 1. Intenta tocar el botón oficial en la ventana real de YouTube.
         * 2. Si los controles están ocultos, toca suavemente el reproductor y vuelve a intentar.
         * 3. Si YouTube renombró el botón en su versión más reciente, ejecuta el gesto nativo de
         *    YouTube (deslizar hacia arriba sobre el video para agrandar / abajo para minimizar).
         */
        fun toggleYouTubeFullscreen(expand: Boolean = true): Boolean {
            val svc = instance ?: return false
            if (svc.tryClickFullscreenNode(expand)) return true

            svc.dispatchGentlePlayerTap()
            val handler = Handler(Looper.getMainLooper())
            handler.postDelayed({
                val clicked = svc.tryClickFullscreenNode(expand)
                if (!clicked) {
                    svc.dispatchYouTubeFullscreenSwipe(expand)
                }
            }, 340L)
            return true
        }

        /**
         * Si YouTube quedó flotando como ventanita pequeña (Picture-in-Picture) al salir,
         * la cierra automáticamente arrastrándola hacia abajo o tocando su botón de cerrar.
         */
        fun dismissYouTubePipIfPresent() {
            instance?.closeSmallYouTubePipWindow()
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastYouTubeSkipClickMs: Long = 0L
    private var youtubePollingActive = false

    private val storyTriggers = listOf(
        "mi estado",
        "anadir a mi estado",
        "añadir a mi estado",
        "crear historia",
        "tu historia",
        "compartir en tu historia",
        "publicar historia"
    )

    private val youtubeAdPollRunnable = object : Runnable {
        override fun run() {
            if (currentForegroundPackage != YOUTUBE_PKG) {
                youtubePollingActive = false
                return
            }
            val now = System.currentTimeMillis()
            if (now - lastYouTubeSkipClickMs > 1500L) {
                if (tryClickYouTubeSkipAd()) {
                    lastYouTubeSkipClickMs = now
                }
            }
            mainHandler.postDelayed(this, 850L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        // Ignorar eventos de nuestra propia isla superior para no perder el paquete real en primer plano
        if (pkg != packageName) {
            currentForegroundPackage = pkg
        }

        val now = System.currentTimeMillis()

        // 1. Auto-saltar anuncios en YouTube (tanto por evento como por vigilancia cada 850 ms mientras esté abierto)
        if (currentForegroundPackage == YOUTUBE_PKG) {
            if (!youtubePollingActive) {
                youtubePollingActive = true
                mainHandler.removeCallbacks(youtubeAdPollRunnable)
                mainHandler.postDelayed(youtubeAdPollRunnable, 600L)
            }
            if (now - lastYouTubeSkipClickMs > 1500L && tryClickYouTubeSkipAd()) {
                lastYouTubeSkipClickMs = now
                return
            }
        }

        if (now < suppressStoryPromptUntilMs) return

        val textJoined = buildString {
            event.text?.forEach { append(it.toString()).append(' ') }
            event.contentDescription?.let { append(it.toString()).append(' ') }
        }.lowercase()

        if (storyTriggers.any { textJoined.contains(it) }) {
            val appFriendly = when (pkg) {
                "com.whatsapp" -> "WhatsApp"
                "com.facebook.katana", "com.facebook.orca" -> "Facebook"
                "com.instagram.android" -> "Instagram"
                else -> "esta aplicación"
            }
            val overlayIntent = Intent(this, MalliOverlayService::class.java).apply {
                action = MalliOverlayService.ACTION_SHOW_STORY_GUARD
                putExtra(MalliOverlayService.EXTRA_APP_NAME, appFriendly)
            }
            startService(overlayIntent)
        }
    }

    /** Obtiene la ventana raíz real de YouTube ignorando la isla superpuesta de MALLI. */
    private fun findYouTubeRoot(): AccessibilityNodeInfo? {
        try {
            val active = rootInActiveWindow
            if (active?.packageName?.toString() == YOUTUBE_PKG) return active
            windows?.forEach { w ->
                val r = w.root
                if (r?.packageName?.toString() == YOUTUBE_PKG) return r
            }
        } catch (_: Exception) {
        }
        return rootInActiveWindow
    }

    private fun tryClickYouTubeSkipAd(): Boolean {
        val root = findYouTubeRoot() ?: return false
        return try {
            val skipIds = listOf(
                "$YOUTUBE_PKG:id/skip_ad_button",
                "$YOUTUBE_PKG:id/skip_ad_button_container",
                "$YOUTUBE_PKG:id/skip_ad_button_text",
                "$YOUTUBE_PKG:id/modern_skip_ad_text"
            )
            for (viewId in skipIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
                val target = nodes?.firstOrNull { node ->
                    node.isVisibleToUser && (
                        isReadySkipAdLabel(node.text?.toString().orEmpty()) ||
                            isReadySkipAdLabel(node.contentDescription?.toString().orEmpty()) ||
                            (node.text.isNullOrBlank() && node.isClickable)
                        )
                }
                if (target != null && clickOrTapNode(target)) {
                    return true
                }
            }

            val byText = findSkipAdNode(root)
            if (byText != null && byText.isVisibleToUser && clickOrTapNode(byText)) {
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun findSkipAdNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val txt = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        if (isReadySkipAdLabel(txt) || isReadySkipAdLabel(desc)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findSkipAdNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun tryClickFullscreenNode(expand: Boolean): Boolean {
        val root = findYouTubeRoot() ?: return false
        return try {
            val idCandidates = listOf(
                "$YOUTUBE_PKG:id/fullscreen_button",
                "$YOUTUBE_PKG:id/player_control_fullscreen_button"
            )
            for (viewId in idCandidates) {
                val byId = root.findAccessibilityNodeInfosByViewId(viewId)
                val direct = byId?.firstOrNull { it.isVisibleToUser }
                if (direct != null && clickOrTapNode(direct)) {
                    return true
                }
            }

            val targetPhrases = if (expand) {
                listOf("entrar en pantalla completa", "pantalla completa", "enter full screen", "full screen", "maximizar")
            } else {
                listOf("salir de pantalla completa", "exit full screen", "minimizar", "pantalla completa")
            }
            val match = findClickableByDescription(root, targetPhrases)
            if (match != null && clickOrTapNode(match)) {
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun clickOrTapNode(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        while (cur != null) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            cur = cur.parent
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && rect.centerX() > 0 && rect.centerY() > 0) {
            dispatchTapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
            return true
        }
        return false
    }

    private fun findClickableByDescription(node: AccessibilityNodeInfo?, phrases: List<String>): AccessibilityNodeInfo? {
        if (node == null) return null
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val txt = node.text?.toString()?.lowercase().orEmpty()
        if (phrases.any { desc.contains(it) || txt.contains(it) }) {
            if (node.isClickable) return node
            var parent = node.parent
            while (parent != null) {
                if (parent.isClickable) return parent
                parent = parent.parent
            }
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findClickableByDescription(node.getChild(i), phrases)
            if (found != null) return found
        }
        return null
    }

    private fun dispatchTapAt(x: Float, y: Float) {
        try {
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        } catch (_: Exception) {
        }
    }

    private fun dispatchGentlePlayerTap() {
        val dm = resources.displayMetrics
        val isLandscape = dm.widthPixels > dm.heightPixels
        val tapX = dm.widthPixels * 0.50f
        val tapY = if (isLandscape) dm.heightPixels * 0.50f else dm.heightPixels * 0.22f
        dispatchTapAt(tapX, tapY)
    }

    /** Gesto nativo oficial de YouTube: deslizar hacia arriba sobre el reproductor entra a pantalla completa acostada. */
    private fun dispatchYouTubeFullscreenSwipe(expand: Boolean) {
        try {
            val dm = resources.displayMetrics
            val x = dm.widthPixels * 0.50f
            val startY = if (expand) dm.heightPixels * 0.27f else dm.heightPixels * 0.20f
            val endY = if (expand) dm.heightPixels * 0.08f else dm.heightPixels * 0.55f
            val path = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 220L)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        } catch (_: Exception) {
        }
    }

    /** Cierra cualquier ventanita flotante pequeña (PiP) de YouTube que quede encima del launcher. */
    private fun closeSmallYouTubePipWindow() {
        try {
            val dm = resources.displayMetrics
            val pipWin = windows?.firstOrNull { w ->
                val r = w.root ?: return@firstOrNull false
                if (r.packageName?.toString() != YOUTUBE_PKG) return@firstOrNull false
                val rect = Rect()
                w.getBoundsInScreen(rect)
                rect.width() in 100 until (dm.widthPixels * 0.72).toInt()
            } ?: return

            val pipRect = Rect()
            pipWin.getBoundsInScreen(pipRect)
            val root = pipWin.root
            val closeBtn = findClickableByDescription(root, listOf("cerrar", "close", "descartar", "dismiss"))
            if (closeBtn != null && clickOrTapNode(closeBtn)) {
                return
            }

            // Arrastrar suavemente la ventanita PiP hacia el borde inferior para cerrarla de golpe
            val startX = pipRect.centerX().toFloat()
            val startY = pipRect.centerY().toFloat()
            val endX = dm.widthPixels * 0.50f
            val endY = dm.heightPixels * 0.96f
            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        } catch (_: Exception) {
        }
    }

    override fun onInterrupt() {
        youtubePollingActive = false
        mainHandler.removeCallbacks(youtubeAdPollRunnable)
    }

    override fun onDestroy() {
        youtubePollingActive = false
        mainHandler.removeCallbacks(youtubeAdPollRunnable)
        instance = null
        super.onDestroy()
    }
}
