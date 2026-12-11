package com.agetech.malli.system

import android.app.ActivityManager
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.agetech.malli.MainLauncherActivity
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.PilotTelemetryExporter
import com.agetech.malli.security.MalliGuardianAccessibilityService

/**
 * Capa 2 ("Por arriba" de apps externas como YouTube, WhatsApp, Facebook):
 * 1. Barra flotante discreta y normalizada: "🏠 Volver a MALLI" (+ "⛶ Grande" y "🎙️ Malli" en YouTube).
 * 2. SUPERPOSICIÓN DE LLAMADA ENTRANTE A PANTALLA COMPLETA:
 *    Incluso si el adulto mayor está viendo un video en YouTube acostado (pantalla completa horizontal)
 *    en un teléfono de gama media/baja, evita la mini-notificación trabada de Android y muestra
 *    SIEMPRE la misma pantalla grande y conocida de MALLI para contestar con 1 toque.
 * 3. Ventana superpuesta de confirmación antes de subir una foto a Historias / Estados.
 */
class MalliOverlayService : Service() {

    companion object {
        const val ACTION_SHOW_HOME_PILL = "com.agetech.malli.SHOW_PILL"
        const val ACTION_HIDE_HOME_PILL = "com.agetech.malli.HIDE_PILL"
        const val ACTION_SHOW_STORY_GUARD = "com.agetech.malli.SHOW_STORY_GUARD"
        const val ACTION_SHOW_INCOMING_CALL_OVERLAY = "com.agetech.malli.SHOW_INCOMING_CALL"
        const val ACTION_HIDE_INCOMING_CALL_OVERLAY = "com.agetech.malli.HIDE_INCOMING_CALL"

        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_IS_YOUTUBE = "extra_is_youtube"
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_CALLER_NAME = "extra_caller_name"
        const val EXTRA_CALLER_KNOWN = "extra_caller_known"

        private const val NOTIFICATION_ID = 1002
    }

    private var windowManager: WindowManager? = null
    private var pillView: View? = null
    private var storyGuardView: View? = null
    private var incomingCallView: View? = null
    private var activeExternalPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_HIDE_HOME_PILL -> {
                removePill()
                stopServiceIfIdle()
                return START_NOT_STICKY
            }
            ACTION_SHOW_STORY_GUARD -> {
                startForegroundSafely()
                val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "esta aplicación"
                showStoryGuardOverlay(appName)
            }
            ACTION_SHOW_INCOMING_CALL_OVERLAY -> {
                startForegroundSafely()
                val caller = intent.getStringExtra(EXTRA_CALLER_NAME) ?: "Llamada entrante"
                val known = intent.getBooleanExtra(EXTRA_CALLER_KNOWN, false)
                showIncomingCallFullscreenOverlay(caller, known)
            }
            ACTION_HIDE_INCOMING_CALL_OVERLAY -> {
                removeIncomingCallOverlay()
                stopServiceIfIdle()
                return START_NOT_STICKY
            }
            else -> {
                startForegroundSafely()
                val isYouTube = intent?.getBooleanExtra(EXTRA_IS_YOUTUBE, false) == true
                activeExternalPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE)
                showFloatingHomePill(isYouTube)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafely() {
        val notification: Notification = NotificationCompat.Builder(this, MalliApp.CHANNEL_SHIELD)
            .setSmallIcon(R.drawable.ic_malli_launcher)
            .setContentTitle("MALLI activo")
            .setContentText("Botón de regreso y aviso grande de llamadas activos.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Pausa el video/audio externo (YouTube) ANTES de volver a MALLI para impedir que YouTube
     * cree la ventanita flotante pequeña (Picture-in-Picture) que confunde al adulto mayor.
     */
    private fun pauseExternalMediaAndReturnHome(fromYouTube: Boolean) {
        val am = getSystemService(AUDIO_SERVICE) as? AudioManager
        var focusRequest: AudioFocusRequest? = null
        try {
            val now = SystemClock.uptimeMillis()
            am?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
            am?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && am != null) {
                focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener { }
                    .build()
                am.requestAudioFocus(focusRequest)
            }
        } catch (_: Exception) {
        }

        removePill()
        val pkgToReset = activeExternalPackage
        activeExternalPackage = null
        val delayMs = if (fromYouTube) 170L else 0L
        mainHandler.postDelayed({
            val homeIntent = Intent(this@MalliOverlayService, MainLauncherActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            try {
                startActivity(homeIntent)
            } catch (_: Exception) {
            }

            // Cerrar la app externa en segundo plano para que al volver a abrirla inicie siempre desde su inicio
            // (respetando si hay una llamada activa en curso).
            if (!pkgToReset.isNullOrBlank() && pkgToReset != packageName) {
                mainHandler.postDelayed({
                    try {
                        val mode = am?.mode ?: AudioManager.MODE_NORMAL
                        val inLiveCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                        if (!inLiveCall) {
                            val actMgr = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
                            actMgr?.killBackgroundProcesses(pkgToReset)
                        }
                    } catch (_: Exception) {
                    }
                    stopServiceIfIdle()
                }, 320L)
            }

            if (fromYouTube) {
                mainHandler.postDelayed({
                    MalliGuardianAccessibilityService.dismissYouTubePipIfPresent()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                        try {
                            am?.abandonAudioFocusRequest(focusRequest)
                        } catch (_: Exception) {
                        }
                    }
                    stopServiceIfIdle()
                }, 420L)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                    try {
                        am?.abandonAudioFocusRequest(focusRequest)
                    } catch (_: Exception) {
                    }
                }
                if (pkgToReset.isNullOrBlank()) {
                    stopServiceIfIdle()
                }
            }
        }, delayMs)
    }

    /**
     * Pestaña fija "⬅️ Volver" pegada limpiamente al borde IZQUIERDO justo DEBAJO de la barra
     * superior de las aplicaciones (y = 72 dp), sin tapar jamás los botones de arriba (Atrás,
     * Llamada, Videollamada, Menú) y con apariencia integrada al borde en vez de burbuja flotante.
     */
    private fun showFloatingHomePill(isYouTube: Boolean) {
        removePill()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = dp(72)
        }

        val r = dp(18).toFloat()
        val pillContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(14), dp(8))
            minimumHeight = dp(40)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61B365D"))
                // Plano al borde izquierdo, redondeado solo a la derecha (pestaña integrada al borde)
                cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#55FFFFFF"))
            }
            elevation = dp(4).toFloat()
        }

        val labelVolver = TextView(this).apply {
            text = "⬅️ Volver"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }
        pillContainer.addView(labelVolver)

        var downRawX = 0f
        var downRawY = 0f
        var startY = 0
        var dragged = false
        val touchSlop = dp(10)

        pillContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (kotlin.math.abs(dy) > touchSlop || kotlin.math.abs(dx) > touchSlop) {
                        dragged = true
                        // Desliza verticalmente sobre el borde izquierdo sin despegarse del borde
                        params.y = (startY + dy).coerceAtLeast(dp(64))
                        try {
                            windowManager?.updateViewLayout(pillContainer, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        pauseExternalMediaAndReturnHome(fromYouTube = isYouTube)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(pillContainer, params)
            pillView = pillContainer
        } catch (_: Exception) {
        }
    }

    /**
     * Ventana de llamada entrante superpuesta a pantalla completa (funciona incluso encima de YouTube
     * en horizontal pantalla completa). Mantiene exactamente los mismos colores y botones de MALLI.
     */
    private fun showIncomingCallFullscreenOverlay(callerName: String, isKnownFamily: Boolean) {
        removeIncomingCallOverlay()

        val root = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#EB102033"))
        }

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(42, 42, 42, 42)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(44, 40, 44, 40)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isKnownFamily) "#EBF6F1" else "#FBF4E4"))
                cornerRadius = 40f
                setStroke(8, Color.parseColor(if (isKnownFamily) "#1D6352" else "#D9A74A"))
            }
        }

        val badge = TextView(this).apply {
            text = if (isKnownFamily) "📞 LLAMADA DE TU FAMILIA" else "⚠️ NÚMERO DESCONOCIDO"
            setTextColor(Color.parseColor(if (isKnownFamily) "#134D3B" else "#6E420B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val title = TextView(this).apply {
            text = "Te llama $callerName"
            setTextColor(Color.parseColor("#102033"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 16, 0, 12)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = if (isKnownFamily) {
                "Toca el botón verde grande para contestar en altavoz."
            } else {
                "Ten cuidado: nunca des códigos ni contraseñas por llamada."
            }
            setTextColor(Color.parseColor(if (isKnownFamily) "#46586E" else "#6E420B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, 0, 0, 24)
            gravity = Gravity.CENTER
        }

        val btnAnswer = Button(this).apply {
            text = "🟢 CONTESTAR (Toca aquí)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setPadding(24, 30, 24, 30)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D6352"))
                cornerRadius = 28f
            }
            setOnClickListener {
                removeIncomingCallOverlay()
                MalliInCallService.answerIncomingCall(withSpeaker = true)
                val uiIntent = Intent(this@MalliOverlayService, MainLauncherActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("open_live_call", true)
                }
                startActivity(uiIntent)
            }
        }

        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 20) }

        val btnReject = Button(this).apply {
            text = "🔴 NO CONTESTAR"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setPadding(24, 26, 24, 26)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#9E2226"))
                cornerRadius = 28f
            }
            setOnClickListener {
                removeIncomingCallOverlay()
                MalliInCallService.rejectOrHangUp()
            }
        }

        card.addView(badge)
        card.addView(title)
        card.addView(subtitle)
        card.addView(btnAnswer)
        card.addView(spacer)
        card.addView(btnReject)
        wrapper.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(wrapper)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager?.addView(root, params)
            incomingCallView = root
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

    private fun removeIncomingCallOverlay() {
        incomingCallView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        incomingCallView = null
    }

    private fun removeStoryGuard() {
        storyGuardView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        storyGuardView = null
    }

    /** Detiene el servicio en primer plano en cuanto no queda ninguna ventana flotante visible (ahorro de batería). */
    private fun stopServiceIfIdle() {
        if (pillView == null && storyGuardView == null && incomingCallView == null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
            } catch (_: Exception) {
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        removePill()
        removeIncomingCallOverlay()
        removeStoryGuard()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
