package com.agetech.malli.security

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.agetech.malli.system.MalliOverlayService

/**
 * Capa 2: Servicio de Accesibilidad local que detecta si el adulto mayor está a punto
 * de subir una foto a Historias / Estados en WhatsApp, Facebook o Instagram y despliega
 * la confirmación protectora de MALLI por encima antes de publicar.
 *
 * Privacidad: procesa únicamente etiquetas de pantalla en memoria volátil y jamás almacena textos.
 */
class MalliGuardianAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MalliGuardianAccessibilityService? = null

        @Volatile
        var suppressStoryPromptUntilMs: Long = 0L

        fun navigateBackSafely() {
            instance?.performGlobalAction(GLOBAL_ACTION_BACK)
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val now = System.currentTimeMillis()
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

    override fun onInterrupt() {
        // Sin estado persistente que limpiar
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
