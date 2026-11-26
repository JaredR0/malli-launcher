package com.agetech.malli.system

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.agetech.malli.MainLauncherActivity
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.PilotTelemetryExporter
import com.agetech.malli.security.MalliGuardianAccessibilityService

/**
 * Capa 2 ("Por arriba" de apps externas como WhatsApp, Facebook, YouTube):
 * 1. Píldora flotante discreta "🏠 Volver a MALLI" para que jamás se pierda dentro de otra app.
 * 2. Ventana superpuesta de confirmación antes de subir una foto a Historias / Estados.
 */
class MalliOverlayService : Service() {

    companion object {
        const val ACTION_SHOW_HOME_PILL = "com.agetech.malli.SHOW_PILL"
        const val ACTION_HIDE_HOME_PILL = "com.agetech.malli.HIDE_PILL"
        const val ACTION_SHOW_STORY_GUARD = "com.agetech.malli.SHOW_STORY_GUARD"
        const val EXTRA_APP_NAME = "extra_app_name"
        private const val NOTIFICATION_ID = 1002
    }

    private var windowManager: WindowManager? = null
    private var pillView: View? = null
    private var storyGuardView: View? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely()
        if (!Settings.canDrawOverlays(this)) return START_NOT_STICKY

        when (intent?.action) {
            ACTION_HIDE_HOME_PILL -> removePill()
            ACTION_SHOW_STORY_GUARD -> {
                val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "esta aplicación"
                showStoryGuardOverlay(appName)
            }
            else -> showFloatingHomePill()
        }
        return START_STICKY
    }

    private fun startForegroundSafely() {
        val notification: Notification = NotificationCompat.Builder(this, MalliApp.CHANNEL_SHIELD)
            .setSmallIcon(R.drawable.ic_malli_launcher)
            .setContentTitle("Botón de ayuda MALLI activo")
            .setContentText("Te acompaña para regresar al inicio cuando quieras.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showFloatingHomePill() {
        if (pillView != null) return
        val btn = Button(this).apply {
            text = "🏠 Volver a MALLI"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isAllCaps = false
            setPadding(28, 16, 28, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1B365D"))
                cornerRadius = 48f
                setStroke(3, Color.WHITE)
            }
            setOnClickListener {
                val homeIntent = Intent(this@MalliOverlayService, MainLauncherActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(homeIntent)
                removePill()
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 140
        }

        try {
            windowManager?.addView(btn, params)
            pillView = btn
        } catch (_: Exception) {
        }
    }

    private fun showStoryGuardOverlay(appName: String) {
        removeStoryGuard()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 44, 44, 44)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FBF4E4"))
                cornerRadius = 36f
                setStroke(6, Color.parseColor("#9E2226"))
            }
        }

        val title = TextView(this).apply {
            text = "✋ Espera un momento"
            setTextColor(Color.parseColor("#7F1D1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
        }

        val desc = TextView(this).apply {
            text = "Estás a punto de subir una foto a Historias / Estados de $appName donde la verán TODOS tus contactos y familiares. ¿Seguro que quieres publicarla?"
            setTextColor(Color.parseColor("#102033"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, 20, 0, 28)
            gravity = Gravity.CENTER
        }

        val btnCancel = Button(this).apply {
            text = "❌ No, me equivoqué (Cancelar)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            isAllCaps = false
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D6352"))
                cornerRadius = 24f
            }
            setOnClickListener {
                PilotTelemetryExporter(EncryptedVaultRepository(applicationContext))
                    .increment("accidental_stories_prevented")
                removeStoryGuard()
                MalliGuardianAccessibilityService.navigateBackSafely()
            }
        }

        val btnConfirm = Button(this).apply {
            text = "✅ Sí, estoy seguro, publicarla"
            setTextColor(Color.parseColor("#1B365D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            isAllCaps = false
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 24f
                setStroke(3, Color.parseColor("#1B365D"))
            }
            setOnClickListener {
                MalliGuardianAccessibilityService.suppressStoryPromptUntilMs =
                    System.currentTimeMillis() + 30_000L
                removeStoryGuard()
            }
        }

        container.addView(title)
        container.addView(desc)
        container.addView(btnCancel)
        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 20) }
        container.addView(spacer)
        container.addView(btnConfirm)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            dimAmount = 0.65f
            gravity = Gravity.CENTER
        }

        try {
            windowManager?.addView(container, params)
            storyGuardView = container
        } catch (_: Exception) {
        }
    }

    private fun removePill() {
        pillView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        pillView = null
    }

    private fun removeStoryGuard() {
        storyGuardView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        storyGuardView = null
    }

    override fun onDestroy() {
        removePill()
        removeStoryGuard()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
