package com.agetech.malli.security

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.agetech.malli.system.MalliOverlayService

/**
 * Capa 2: Servicio de Accesibilidad local con dos funciones protectoras y de ayuda:
 * 1. Detecta si el adulto mayor está a punto de subir una foto a Historias / Estados en WhatsApp,
 *    Facebook o Instagram y despliega confirmación protectora.
 * 2. Integración dentro de YouTube: permite agrandar el video a pantalla completa (acostado)
 *    con 1 toque o diciendo "Malli agranda la imagen", despertando controles si estaban ocultos.
 *
 * Privacidad: procesa únicamente etiquetas de pantalla en memoria volátil y jamás almacena textos.
 */
class MalliGuardianAccessibilityService : AccessibilityService() {

    companion object {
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
         * Intenta activar (o salir de) pantalla completa en YouTube automáticamente.
         * Si los controles del reproductor están ocultos, toca suavemente el video para mostrarlos
         * y 360 ms después presiona el botón oficial de pantalla completa.
         */
        fun toggleYouTubeFullscreen(expand: Boolean = true): Boolean {
            val svc = instance ?: return false
            if (svc.tryClickFullscreenNode(expand)) return true

            // Despertar controles del reproductor de YouTube con un toque suave y reintentar
            svc.dispatchGentlePlayerTap()
            Handler(Looper.getMainLooper()).postDelayed({
                svc.tryClickFullscreenNode(expand)
            }, 380L)
            return true
        }
    }

    private val storyTriggers = listOf(
        "mi estado",
        "anadir a mi estado",
        "añadir a mi estado",
        "crear historia",
        "tu historia",
        "compartir en tu historia",
        "publicar historia"
    )

    private var lastYouTubeSkipClickMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        currentForegroundPackage = pkg

        val now = System.currentTimeMillis()

        // 1. Auto-saltar anuncios en YouTube apenas aparezca el botón "Saltar anuncio" / "Skip"
        if (pkg == "com.google.android.youtube" && now - lastYouTubeSkipClickMs > 1800L) {
            if (tryClickYouTubeSkipAd()) {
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

    private fun tryClickYouTubeSkipAd(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val skipIds = listOf(
                "com.google.android.youtube:id/skip_ad_button",
                "com.google.android.youtube:id/skip_ad_button_container",
                "com.google.android.youtube:id/modern_skip_ad_text"
            )
            for (viewId in skipIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
                val target = nodes?.firstOrNull { it.isVisibleToUser }
                if (target != null) {
                    val clickable = if (target.isClickable) target else target.parent
                    if (clickable != null && clickable.isClickable) {
                        clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        return true
                    }
                }
            }
            val phrases = listOf("saltar anuncio", "omitir anuncio", "saltar", "skip ad", "skip ads")
            val byText = findClickableByDescription(root, phrases)
            if (byText != null && byText.isVisibleToUser) {
                byText.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun tryClickFullscreenNode(expand: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            // 1. Buscar por ID oficial del botón de pantalla completa de YouTube
            val byId = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/fullscreen_button")
            val direct = byId?.firstOrNull { it.isClickable }
            if (direct != null) {
                direct.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return true
            }

            // 2. Respaldo por descripción accesible en español e inglés
            val targetPhrases = if (expand) {
                listOf("entrar en pantalla completa", "pantalla completa", "enter full screen", "full screen")
            } else {
                listOf("salir de pantalla completa", "exit full screen", "minimizar", "pantalla completa")
            }
            val match = findClickableByDescription(root, targetPhrases)
            if (match != null) {
                match.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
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
        }
        for (i in 0 until node.childCount) {
            val found = findClickableByDescription(node.getChild(i), phrases)
            if (found != null) return found
        }
        return null
    }

    private fun dispatchGentlePlayerTap() {
        try {
            val dm = resources.displayMetrics
            val isLandscape = dm.widthPixels > dm.heightPixels
            val tapX = dm.widthPixels * 0.50f
            val tapY = if (isLandscape) dm.heightPixels * 0.50f else dm.heightPixels * 0.22f
            val path = Path().apply { moveTo(tapX, tapY) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        } catch (_: Exception) {
        }
    }

    override fun onInterrupt() {
        // Sin estado persistente que limpiar
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
