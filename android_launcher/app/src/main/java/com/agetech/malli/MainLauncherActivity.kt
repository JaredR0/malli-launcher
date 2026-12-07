package com.agetech.malli

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.agetech.malli.data.CalendarEventItem
import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.data.HabitLearner
import com.agetech.malli.data.PasswordVaultItem
import com.agetech.malli.data.PersonalAlarmItem
import com.agetech.malli.data.PilotTelemetryExporter
import com.agetech.malli.security.DnsShieldVpnService
import com.agetech.malli.security.MalliGuardianAccessibilityService
import com.agetech.malli.system.MalliInCallService
import com.agetech.malli.system.MalliOverlayService
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.system.MalliWakeWordController
import com.agetech.malli.system.MedicationAlarmReceiver
import com.agetech.malli.system.NetworkHealthMonitor
import com.agetech.malli.system.RingtoneGuardian
import com.agetech.malli.system.VoiceCommandProcessor
import com.agetech.malli.ui.AudioSpeakerConnectScreen
import com.agetech.malli.ui.CalendarSimpleScreen
import com.agetech.malli.ui.CallsAndInCallScreen
import com.agetech.malli.ui.DoctorModuleScreen
import com.agetech.malli.ui.FamilySettingsScreen
import com.agetech.malli.ui.GoogleSafeBrowserScreen
import com.agetech.malli.ui.HomeLauncherScreen
import com.agetech.malli.ui.LocationHelpScreen
import com.agetech.malli.ui.MagnifierScreen
import com.agetech.malli.ui.PasswordVaultScreen
import com.agetech.malli.ui.PersistentAlertPayload
import com.agetech.malli.ui.PersistentAlertScreen
import com.agetech.malli.ui.PhotosGalleryScreen
import com.agetech.malli.ui.QuickStartWelcomeScreen
import com.agetech.malli.ui.SimpleCameraScreen
import com.agetech.malli.ui.SosEmergencyScreen
import com.agetech.malli.ui.VerifiedAppStoreScreen
import com.agetech.malli.ui.buildDialerRoleIntent
import com.agetech.malli.ui.buildHomeRoleIntent
import com.agetech.malli.ui.buildVpnPrepareIntent
import com.agetech.malli.ui.isHomeRoleHeld
import com.agetech.malli.ui.isXiaomiDevice
import com.agetech.malli.ui.openExitMalliLauncherChooser
import com.agetech.malli.ui.openXiaomiBackgroundPopupPermission
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import com.agetech.malli.ui.theme.MalliTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Actividad Principal del Launcher Personal MALLI 1.0 (HOME + Launcher + Puente Seguro).
 * Orquesta:
 * - Flujo de 2 estados: Configuración Inicial (Familiar) -> Bienvenida de 1 toque (Adulto Mayor) -> Inicio.
 * - Barra superior con reloj claro, momento del día, botón interactivo Wi-Fi y acceso secreto 'M' a Ajustes de Familia.
 * - Escudo local (DnsShieldVpnService), Guardián de timbre, Voz TTS y Reconocimiento "Malli".
 * - Ventanas puente seguras para WhatsApp, Messenger, SMS y YouTube Música + píldora flotante "Volver a MALLI".
 */
class MainLauncherActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private lateinit var repo: EncryptedVaultRepository
    private lateinit var habits: HabitLearner
    private lateinit var telemetry: PilotTelemetryExporter
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wakeWordController: MalliWakeWordController? = null
    private var pendingCallAfterPerm: Triple<String, String, Boolean>? = null
    private var pendingImportContactsAfterPerm = false
    private var overlayPromptShownThisSession = false

    private val currentRouteState = mutableStateOf("home")
    private val activePersistentAlert = mutableStateOf<PersistentAlertPayload?>(null)
    private val pendingOverlayLaunchState = mutableStateOf<Pair<String, String>?>(null)
    private val voiceDialogOpen = mutableStateOf(false)
    private val voiceFeedbackText = mutableStateOf("Toca el botón azul para hablar o elige una opción rápida.")
    private val googleQueryState = mutableStateOf("")
    private val timerSecondsState = mutableIntStateOf(0)

    private val networkUiState = mutableStateOf(
        NetworkHealthMonitor.NetworkUiState(
            NetworkHealthMonitor.Status.WIFI_GOOD,
            "Wi-Fi activo",
            null
        )
    )
    private val brightnessState = mutableIntStateOf(80)
    private val volumeState = mutableIntStateOf(75)
    private val speakerState = mutableStateOf(false)
    private val flashlightState = mutableStateOf(false)

    private val contactsState = mutableStateOf<List<FamilyContact>>(emptyList())
    private val ownPhoneNumberState = mutableStateOf("")
    private val recordsState = mutableStateOf<List<ClinicalRecord>>(emptyList())
    private val eventsState = mutableStateOf<List<CalendarEventItem>>(emptyList())
    private val alarmsState = mutableStateOf<List<PersonalAlarmItem>>(emptyList())
    private val missedCallerState = mutableStateOf<String?>(null)
    private val themeModeState = mutableStateOf("default")
    private val fontXlState = mutableStateOf(false)
    private val selectedRingtoneState = mutableStateOf(MalliRingtonePlayer.TONE_CLASSIC_BELL)
    private val familySetupDoneState = mutableStateOf(false)
    private val seniorOnboardingDoneState = mutableStateOf(false)
    private val isHomeDefaultState = mutableStateOf(false)
    private val corePermissionsReadyState = mutableStateOf(false)
    private val permissionsStepDoneState = mutableStateOf(false)
    private val overlayGrantedState = mutableStateOf(false)
    private val refreshTick = mutableIntStateOf(0)

    private val runtimePermsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsStepDoneState.value = true
        if (results[Manifest.permission.READ_CONTACTS] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        ) {
            val synced = repo.syncRealDeviceContacts(this)
            contactsState.value = synced
            if (pendingImportContactsAfterPerm) {
                pendingImportContactsAfterPerm = false
                speak(if (synced.isNotEmpty()) "Listo, traje ${synced.size} contactos de tu teléfono." else "No encontré contactos guardados en el teléfono.")
            }
        }
        ownPhoneNumberState.value = repo.myOwnPhoneNumber
        refreshSystemSnapshot()

        // Ejecutar llamada directa pendiente apenas se concede CALL_PHONE
        val pending = pendingCallAfterPerm
        if (pending != null) {
            pendingCallAfterPerm = null
            placePhoneCall(pending.first, pending.second, pending.third, allowPermPrompt = false)
        }
        syncWakeWordState()
    }

    private val homeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isHomeDefaultState.value = isHomeRoleHeld(this)
    }

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startDnsShieldService()
        }
    }

    private val dialerRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // El usuario eligió o canceló el rol de Teléfono
    }

    private val speechRecognizerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                handleVoicePhrase(spoken)
            }
        }
        syncWakeWordState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Encender pantalla y mostrarse sobre bloqueo cuando entra una alarma, pastilla o llamada
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        repo = EncryptedVaultRepository(this)
        habits = HabitLearner(repo)
        telemetry = PilotTelemetryExporter(repo)
        tts = TextToSpeech(this, this)
        wakeWordController = MalliWakeWordController(this) { spoken ->
            runOnUiThread {
                val action = VoiceCommandProcessor.parse(spoken)
                if (action is VoiceCommandProcessor.CommandAction.WakeOnly) {
                    voiceDialogOpen.value = true
                    voiceFeedbackText.value = "Aquí estoy, te escucho. ¿Qué necesitas?"
                    speak("Aquí estoy, te escucho.")
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        launchVoiceRecognizer()
                    }, 650L)
                } else {
                    handleVoicePhrase(spoken)
                    syncWakeWordState()
                }
            }
        }

        loadStateFromVault()
        handleIncomingIntent(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentRouteState.value != "home") {
                    currentRouteState.value = "home"
                }
            }
        })

        setContent {
            MalliRootApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hideFloatingOverlayPill()
        if (RingtoneGuardian.ensureAudibleRingtone(this)) {
            telemetry.increment("accidental_mutes_prevented")
        }
        RingtoneGuardian.extendScreenTimeoutForSeniors(this)
        if (contactsState.value.isEmpty() &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        ) {
            repo.syncRealDeviceContacts(this)
        }
        loadStateFromVault()
        refreshSystemSnapshot()
        syncWakeWordState()
    }

    override fun onPause() {
        wakeWordController?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        wakeWordController?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun syncWakeWordState() {
        val shouldListen = seniorOnboardingDoneState.value &&
            repo.wakeWordEnabled &&
            !voiceDialogOpen.value &&
            currentRouteState.value != "sos" &&
            MalliInCallService.liveCall.value == null &&
            activePersistentAlert.value == null
        if (shouldListen) {
            wakeWordController?.start()
        } else {
            wakeWordController?.stop()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("es", "MX"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("es"))
            }
            tts?.setSpeechRate(repo.voiceRate)
            ttsReady = true
        }
    }

    private fun speak(text: String) {
        if (!ttsReady) return
        tts?.setSpeechRate(repo.voiceRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "malli_tts")
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("open_live_call", false)) {
            currentRouteState.value = "calls"
        }
        if (intent.getBooleanExtra("open_voice_assistant", false)) {
            voiceDialogOpen.value = true
            launchVoiceRecognizer()
        }
        if (intent.getBooleanExtra("open_persistent_alert", false) || intent.getBooleanExtra("open_med_reminder", false)) {
            val kind = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_ALERT_KIND)
                ?: MedicationAlarmReceiver.KIND_MEDICATION
            val title = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_ALERT_TITLE)
                ?: intent.getStringExtra(MedicationAlarmReceiver.EXTRA_MED_NAME)
                ?: "Tu medicina"
            val subtitle = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_ALERT_SUBTITLE)
                ?: intent.getStringExtra(MedicationAlarmReceiver.EXTRA_MED_INSTR)
                ?: ""
            val timeLabel = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_ALERT_TIME) ?: formatClockNow()
            val spoken = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_ALERT_SPOKEN)
                ?: "Es hora de $title. $subtitle"
            activePersistentAlert.value = PersistentAlertPayload(
                kind = kind,
                title = title,
                subtitle = subtitle,
                timeLabel = timeLabel,
                spokenMessage = spoken
            )
        }
    }

    private fun loadStateFromVault() {
        contactsState.value = repo.getContacts()
        ownPhoneNumberState.value = repo.myOwnPhoneNumber
        recordsState.value = repo.getClinicalRecords()
        eventsState.value = repo.getCalendarEvents()
        alarmsState.value = repo.getPersonalAlarms()
        missedCallerState.value = repo.lastMissedCaller
        themeModeState.value = repo.themeMode
        fontXlState.value = repo.fontScaleXl
        selectedRingtoneState.value = repo.selectedRingtoneId
        familySetupDoneState.value = repo.familySetupCompleted
        seniorOnboardingDoneState.value = repo.seniorOnboardingDone
        refreshTick.intValue += 1
    }

    private fun refreshSystemSnapshot() {
        networkUiState.value = NetworkHealthMonitor.evaluate(this)
        brightnessState.intValue = RingtoneGuardian.getBrightnessPercent(this)
        volumeState.intValue = RingtoneGuardian.getVolumePercent(this)
        isHomeDefaultState.value = isHomeRoleHeld(this)
        overlayGrantedState.value = Settings.canDrawOverlays(this)
        val hasCall = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val hasContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        corePermissionsReadyState.value = hasCall && hasContacts && hasMic
    }

    private fun requestOverlayPermissionScreen() {
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }

    private fun importDeviceContactsNow() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pendingImportContactsAfterPerm = true
            runtimePermsLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
        } else {
            val synced = repo.syncRealDeviceContacts(this)
            contactsState.value = synced
            speak(if (synced.isNotEmpty()) "Listo, cargué ${synced.size} contactos reales de tu teléfono." else "No encontré contactos guardados en el teléfono.")
        }
    }

    private fun requestHomeRoleOneTap() {
        try {
            homeRoleLauncher.launch(buildHomeRoleIntent(this))
        } catch (_: Exception) {
        }
    }

    private fun ensureFeaturePermission(permission: String) {
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            runtimePermsLauncher.launch(arrayOf(permission))
        }
    }

    private fun requestAllBasicPermissions() {
        val perms = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            perms.add(Manifest.permission.READ_PHONE_NUMBERS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        runtimePermsLauncher.launch(perms.toTypedArray())
    }

    private fun requestVpnShield() {
        val prepareIntent = buildVpnPrepareIntent(this)
        if (prepareIntent != null) {
            vpnPrepareLauncher.launch(prepareIntent)
        } else {
            startDnsShieldService()
        }
    }

    private fun startDnsShieldService() {
        try {
            val svc = Intent(this, DnsShieldVpnService::class.java)
            ContextCompat.startForegroundService(this, svc)
        } catch (_: Exception) {
        }
    }

    private fun requestDialerRole() {
        val roleIntent = buildDialerRoleIntent(this)
        if (roleIntent != null) {
            dialerRoleLauncher.launch(roleIntent)
        }
    }

    private fun showFloatingOverlayPill(isYouTube: Boolean = false) {
        if (!Settings.canDrawOverlays(this)) return
        try {
            val svc = Intent(this, MalliOverlayService::class.java).apply {
                action = MalliOverlayService.ACTION_SHOW_HOME_PILL
                putExtra(MalliOverlayService.EXTRA_IS_YOUTUBE, isYouTube)
            }
            ContextCompat.startForegroundService(this, svc)
        } catch (_: Exception) {
        }
    }

    private fun hideFloatingOverlayPill() {
        if (!Settings.canDrawOverlays(this)) return
        try {
            val svc = Intent(this, MalliOverlayService::class.java).apply {
                action = MalliOverlayService.ACTION_HIDE_HOME_PILL
            }
            startService(svc)
        } catch (_: Exception) {
        }
    }

    private fun launchExternalAppWithPill(packageName: String, friendlyName: String, skipOverlayPrompt: Boolean = false) {
        if (!skipOverlayPrompt && !Settings.canDrawOverlays(this) && !overlayPromptShownThisSession) {
            overlayPromptShownThisSession = true
            pendingOverlayLaunchState.value = packageName to friendlyName
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            showFloatingOverlayPill(isYouTube = packageName == "com.google.android.youtube")
            if (Settings.canDrawOverlays(this)) {
                speak("Abriendo $friendlyName. Cuando quieras volver, toca el botón verde arriba para regresar a MALLI.")
            } else {
                speak("Abriendo $friendlyName.")
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        } else {
            speak("$friendlyName no está instalado en este teléfono.")
        }
    }

    private fun placePhoneCall(
        phone: String,
        name: String,
        withSpeaker: Boolean,
        allowPermPrompt: Boolean = true
    ) {
        val clean = phone.replace(Regex("[^0-9+*#]"), "")
        if (clean.isBlank()) return
        val hasCallPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        if (!hasCallPerm && allowPermPrompt) {
            pendingCallAfterPerm = Triple(phone, name, withSpeaker)
            runtimePermsLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
            return
        }
        habits.recordCallTo(name)
        repo.lastMissedCaller = null
        missedCallerState.value = null
        if (withSpeaker) {
            speakerState.value = true
            RingtoneGuardian.setSpeakerphone(this, true)
        }
        speak("Llamando a $name.")
        val intent = Intent(
            if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:$clean")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openWhatsAppForContact(contact: FamilyContact) {
        val clean = contact.phone.replace(Regex("[^0-9+]"), "")
        showFloatingOverlayPill()
        speak("Abriendo WhatsApp con ${contact.name}.")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$clean"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            launchExternalAppWithPill("com.whatsapp", "WhatsApp")
        }
    }

    private fun openYouTubeSearch(query: String) {
        val q = query.trim().ifBlank { "Boleros clásicos" }
        habits.recordMusicPreference(q)
        showFloatingOverlayPill(isYouTube = true)
        speak("Buscando $q en YouTube. Si quieres ver el video más grande y acostado, toca Agrandar arriba o dime Malli agranda la imagen.")
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun launchVoiceRecognizer() {
        wakeWordController?.stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla despacio, te escucho...")
        }
        try {
            speechRecognizerLauncher.launch(intent)
        } catch (_: Exception) {
            voiceFeedbackText.value = "El micrófono por voz no está disponible aquí. Puedes escribir o tocar un botón rápido abajo."
        }
    }

    private fun handleVoicePhrase(rawPhrase: String) {
        val action = VoiceCommandProcessor.parse(rawPhrase)
        telemetry.increment("voice_commands_ok")
        when (action) {
            is VoiceCommandProcessor.CommandAction.WakeOnly -> {
                voiceFeedbackText.value = "Aquí estoy, te escucho. ¿En qué te ayudo?"
                speak("Aquí estoy, te escucho. ¿En qué te ayudo?")
            }
            is VoiceCommandProcessor.CommandAction.SpeakerAndMaxVolume -> {
                speakerState.value = true
                RingtoneGuardian.setSpeakerphone(this, true)
                volumeState.intValue = RingtoneGuardian.maximizeVolume(this)
                voiceFeedbackText.value = "Listo: encendí el altavoz y subí el volumen al máximo."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.SpeakerToggle -> {
                speakerState.value = action.enable
                RingtoneGuardian.setSpeakerphone(this, action.enable)
                voiceFeedbackText.value = if (action.enable) "Altavoz encendido." else "Altavoz apagado."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.HangUpCall -> {
                MalliInCallService.rejectOrHangUp()
                voiceFeedbackText.value = "Llamada terminada."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.BrightnessChange -> {
                brightnessState.intValue = RingtoneGuardian.adjustBrightness(this, action.increase)
                voiceFeedbackText.value = if (action.increase) "Subí el brillo de la pantalla." else "Bajé el brillo para descansar tu vista."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.VolumeChange -> {
                volumeState.intValue = RingtoneGuardian.adjustVolume(this, action.increase)
                voiceFeedbackText.value = if (action.increase) "Subí el volumen." else "Bajé el volumen."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.FlashlightToggle -> {
                flashlightState.value = RingtoneGuardian.setFlashlight(this, action.enable)
                voiceFeedbackText.value = if (action.enable) "Linterna encendida." else "Linterna apagada."
                speak(voiceFeedbackText.value)
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.OpenCamera -> {
                currentRouteState.value = "camera"
                voiceDialogOpen.value = false
                speak("Abriendo tu cámara para tomar fotos.")
            }
            is VoiceCommandProcessor.CommandAction.OpenPhotos -> {
                currentRouteState.value = "photos"
                voiceDialogOpen.value = false
                speak("Abriendo tus fotos.")
            }
            is VoiceCommandProcessor.CommandAction.OpenSpeakerConnect -> {
                currentRouteState.value = "speaker"
                voiceDialogOpen.value = false
                speak("Abriendo conexión de bocina o audífonos.")
            }
            is VoiceCommandProcessor.CommandAction.OpenWifiConnect -> {
                voiceDialogOpen.value = false
                speak("Abriendo la lista de redes de internet para que elijas el Wi-Fi.")
                NetworkHealthMonitor.openSafeInternetPanel(this)
            }
            is VoiceCommandProcessor.CommandAction.SearchYouTube -> {
                voiceDialogOpen.value = false
                openYouTubeSearch(action.query)
            }
            is VoiceCommandProcessor.CommandAction.ToggleYouTubeFullscreen -> {
                voiceDialogOpen.value = false
                val ytLaunch = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                if (ytLaunch != null) {
                    showFloatingOverlayPill(isYouTube = true)
                    ytLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    try { startActivity(ytLaunch) } catch (_: Exception) {}
                }
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val ok = MalliGuardianAccessibilityService.toggleYouTubeFullscreen(action.expand)
                    if (!ok) {
                        speak("Pide a tu familia activar Accesibilidad de MALLI para agrandar YouTube automáticamente.")
                    }
                }, 480L)
                speak(if (action.expand) "Agrandando el video en pantalla completa." else "Volviendo al tamaño normal.")
            }
            is VoiceCommandProcessor.CommandAction.SearchGoogle -> {
                googleQueryState.value = action.query
                currentRouteState.value = "google"
                voiceDialogOpen.value = false
                speak("Buscando en Google de forma segura.")
            }
            is VoiceCommandProcessor.CommandAction.OpenPasswords -> {
                currentRouteState.value = "passwords"
                voiceDialogOpen.value = false
                speak("Abriendo tus contraseñas guardadas.")
            }
            is VoiceCommandProcessor.CommandAction.OpenCalendar -> {
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
                speak("Abriendo tu calendario.")
            }
            is VoiceCommandProcessor.CommandAction.AddCalendarEvent -> {
                val ev = CalendarEventItem(UUID.randomUUID().toString(), action.dayGroup, "10:00", action.title, false)
                repo.addCalendarEvent(ev)
                eventsState.value = repo.getCalendarEvents()
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
                speak("Listo, anoté ${action.title} para ${action.dayGroup}.")
            }
            is VoiceCommandProcessor.CommandAction.StartKitchenTimer -> {
                timerSecondsState.intValue = action.minutes * 60
                MedicationAlarmReceiver.scheduleOneShotAlert(
                    context = this,
                    requestCode = 6100,
                    kind = MedicationAlarmReceiver.KIND_TIMER,
                    title = "Aviso de ${action.minutes} minutos",
                    subtitle = "Se cumplió el tiempo que pediste.",
                    timeLabel = formatClockNow(),
                    spokenMessage = "Se cumplió tu aviso de ${action.minutes} minutos.",
                    triggerAtMillis = System.currentTimeMillis() + action.minutes * 60_000L
                )
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
                speak("Temporizador encendido. Te avisaré en ${action.minutes} minutos. Cuando suene, solo levanta el teléfono para apagarlo y escuchar qué es.")
            }
            is VoiceCommandProcessor.CommandAction.SetAlarm -> {
                val timeStr = "%02d:%02d".format(action.hour24, action.minute)
                val alarm = PersonalAlarmItem(UUID.randomUUID().toString(), timeStr, action.label, true)
                repo.addPersonalAlarm(alarm)
                alarmsState.value = repo.getPersonalAlarms()
                MedicationAlarmReceiver.scheduleDailyOrNextTimeAlarm(
                    context = this,
                    requestCode = 5000 + alarmsState.value.size,
                    hour24 = action.hour24,
                    minute = action.minute,
                    label = action.label
                )
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
                speak("Listo, puse tu alarma para las $timeStr: ${action.label}. Cuando suene, solo levanta el teléfono para apagarla y escuchar qué es.")
            }
            is VoiceCommandProcessor.CommandAction.AddReminder -> {
                val ev = CalendarEventItem(UUID.randomUUID().toString(), action.dayGroup, formatClockNow(), action.title, false)
                repo.addCalendarEvent(ev)
                eventsState.value = repo.getCalendarEvents()
                if (action.minutesFromNow != null) {
                    MedicationAlarmReceiver.scheduleOneShotAlert(
                        context = this,
                        requestCode = 6200 + eventsState.value.size,
                        kind = MedicationAlarmReceiver.KIND_REMINDER,
                        title = action.title,
                        subtitle = "Recordatorio programado hace ${action.minutesFromNow} minutos",
                        timeLabel = formatClockNow(),
                        spokenMessage = "Recordatorio importante: ${action.title}.",
                        triggerAtMillis = System.currentTimeMillis() + action.minutesFromNow * 60_000L
                    )
                    speak("Listo, te recordaré ${action.title} en ${action.minutesFromNow} minutos.")
                } else {
                    speak("Listo, guardé tu recordatorio: ${action.title} para ${action.dayGroup}.")
                }
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
            }
            is VoiceCommandProcessor.CommandAction.OpenStopwatch -> {
                currentRouteState.value = "calendar"
                voiceDialogOpen.value = false
                speak("Abriendo tu cronómetro y alarmas.")
            }
            is VoiceCommandProcessor.CommandAction.CalculatorResult -> {
                voiceFeedbackText.value = "El resultado es ${action.result}."
                speak("El resultado es ${action.result}.")
            }
            is VoiceCommandProcessor.CommandAction.ReadOwnNumber -> {
                val num = repo.myOwnPhoneNumber
                val msg = if (num.isNotBlank()) {
                    "Tu número propio es: $num"
                } else {
                    "Tu chip no mostró el número automáticamente. Puedes anotarlo una sola vez en Llamar y Teléfono."
                }
                voiceFeedbackText.value = msg
                speak(msg)
            }
            is VoiceCommandProcessor.CommandAction.ReadNextMedication -> {
                val med = recordsState.value.firstOrNull()?.medications?.firstOrNull()
                val msg = if (med != null) {
                    "Tu medicina es ${med.name}, ${med.dose}, en horario ${med.schedule24h.joinToString(" y ")}. ${med.instructions}"
                } else {
                    "No hay medicinas cargadas todavía en Mi Doctor."
                }
                voiceFeedbackText.value = msg
                speak(msg)
            }
            is VoiceCommandProcessor.CommandAction.CallContact -> {
                val match = contactsState.value.firstOrNull {
                    action.queryName.isNotBlank() && it.name.lowercase().contains(action.queryName.lowercase())
                } ?: contactsState.value.firstOrNull()
                voiceDialogOpen.value = false
                if (match != null) {
                    if (action.isVideo) {
                        openWhatsAppForContact(match)
                    } else {
                        placePhoneCall(match.phone, match.name, action.speakerOn)
                    }
                } else {
                    currentRouteState.value = "calls"
                    speak("Elige a quién deseas llamar.")
                }
            }
            is VoiceCommandProcessor.CommandAction.OpenMagnifier -> {
                currentRouteState.value = "magnifier"
                voiceDialogOpen.value = false
                speak("Abriendo tu lupa con luz.")
            }
            is VoiceCommandProcessor.CommandAction.OpenLocation -> {
                currentRouteState.value = "location"
                voiceDialogOpen.value = false
                speak("Abriendo tu ubicación y botón para regresar a casa.")
            }
            is VoiceCommandProcessor.CommandAction.FontExtraLarge -> {
                repo.fontScaleXl = true
                fontXlState.value = true
                voiceDialogOpen.value = false
                speak("Listo, puse las letras más grandes para que leas con calma.")
            }
            is VoiceCommandProcessor.CommandAction.Unknown -> {
                voiceFeedbackText.value = "Escuché \"${action.original}\". Prueba decir: Sube el brillo, Toma una foto, Abre YouTube o Llama a mi familia."
                speak("No entendí esa indicación. Puedes probar diciendo: sube el brillo, toma una foto, o llama a tu familia.")
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun MalliRootApp() {
        val themeMode by themeModeState
        val fontXl by fontXlState
        val fontBump = if (fontXl) 1.18f else 1.0f
        val route by currentRouteState
        val liveCall by MalliInCallService.liveCall.collectAsState()
        val setupDone by familySetupDoneState
        val seniorDone by seniorOnboardingDoneState

        // Reloj vivo cada 15 segundos
        var clockText by remember { mutableStateOf(formatClockNow()) }
        var dayPeriod by remember { mutableStateOf(formatDayPeriod()) }
        var dateLabel by remember { mutableStateOf(formatShortDate()) }

        LaunchedEffect(Unit) {
            while (true) {
                clockText = formatClockNow()
                dayPeriod = formatDayPeriod()
                dateLabel = formatShortDate()
                networkUiState.value = NetworkHealthMonitor.evaluate(this@MainLauncherActivity)
                delay(15_000L)
            }
        }

        // Si entra una llamada real, mostrar pantalla de llamada inmediatamente y anunciar con voz quién llama
        LaunchedEffect(liveCall?.phoneNumber, liveCall?.state) {
            val call = liveCall
            if (call != null) {
                currentRouteState.value = "calls"
                if (call.state == Call.STATE_RINGING) {
                    val known = contactsState.value.firstOrNull {
                        call.phoneNumber.endsWith(it.phone.takeLast(7)) && it.phone.length >= 7
                    }
                    if (known != null) {
                        speak("Te está llamando ${known.name}. Solo toca el botón verde grande para contestar.")
                    } else {
                        speak("Atención, te llama un número desconocido. Ten cuidado y nunca des códigos ni contraseñas.")
                    }
                }
            }
        }

        MalliTheme(themeMode = themeMode) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (!seniorDone) {
                    QuickStartWelcomeScreen(
                        permissionsStepDone = permissionsStepDoneState.value,
                        corePermissionsReady = corePermissionsReadyState.value,
                        isHomeDefault = isHomeDefaultState.value,
                        overlayGranted = overlayGrantedState.value,
                        onRequestCorePermissions = { requestAllBasicPermissions() },
                        onSkipPermissionsToLauncherStep = { permissionsStepDoneState.value = true },
                        onSetAsHomeLauncher = { requestHomeRoleOneTap() },
                        onRequestOverlayPermission = { requestOverlayPermissionScreen() },
                        onStartUsingMalliNow = {
                            repo.familySetupCompleted = true
                            repo.seniorOnboardingDone = true
                            familySetupDoneState.value = true
                            seniorOnboardingDoneState.value = true
                            if (ContextCompat.checkSelfPermission(this@MainLauncherActivity, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                                contactsState.value = repo.syncRealDeviceContacts(this@MainLauncherActivity)
                            }
                            ownPhoneNumberState.value = repo.myOwnPhoneNumber
                            if (buildVpnPrepareIntent(this@MainLauncherActivity) == null) {
                                startDnsShieldService()
                            }
                            recordsState.value.firstOrNull()?.let {
                                MedicationAlarmReceiver.scheduleNextRecordAlarms(this@MainLauncherActivity, it)
                            }
                            syncWakeWordState()
                            speak("Hola, soy MALLI. Ya estoy listo para ayudarte con tu teléfono.")
                        },
                        onOpenAdvancedFamilySettings = {
                            repo.familySetupCompleted = true
                            repo.seniorOnboardingDone = true
                            familySetupDoneState.value = true
                            seniorOnboardingDoneState.value = true
                            currentRouteState.value = "family_settings"
                        }
                    )
                    return@Surface
                }

                val netState by networkUiState
                val latestRecord = recordsState.value.firstOrNull()
                val primaryContact = contactsState.value.firstOrNull()
                val blockedCount = DnsShieldVpnService.blockedRequestsCount.get() +
                    telemetry.getMetric("scam_messages_blocked") +
                    telemetry.getMetric("scam_websites_blocked")
                val habitSug = remember(refreshTick.intValue, contactsState.value, eventsState.value) {
                    habits.getTopSuggestion(contactsState.value, eventsState.value)
                }

                Scaffold(
                    topBar = {
                        if (route != "sos") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MalliColors.Navy)
                                    .statusBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Insignia M (mantener presionado 2 segundos -> Ajustes de Familia)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .combinedClickable(
                                                onClick = { currentRouteState.value = "home" },
                                                onLongClick = { currentRouteState.value = "family_settings" }
                                            )
                                    ) {
                                        Surface(
                                            color = Color.White.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("M", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "$clockText · $dayPeriod",
                                                color = Color.White,
                                                fontSize = (15f * fontBump).sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                dateLabel,
                                                color = Color.White.copy(alpha = 0.85f),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Botón interactivo Wi-Fi / Internet (para conectar en otra casa en 1 toque)
                                    FilledTonalButton(
                                        onClick = {
                                            speak("Abriendo tu lista de redes de internet para conectar el Wi-Fi.")
                                            NetworkHealthMonitor.openSafeInternetPanel(this@MainLauncherActivity)
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = if (netState.status == NetworkHealthMonitor.Status.WIFI_GOOD ||
                                                netState.status == NetworkHealthMonitor.Status.MOBILE_DATA
                                            ) Color(0xFF234A78) else MalliColors.WarnBg
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            "📶 ${netState.pillLabel}",
                                            color = if (netState.status == NetworkHealthMonitor.Status.WIFI_GOOD ||
                                                netState.status == NetworkHealthMonitor.Status.MOBILE_DATA
                                            ) Color.White else MalliColors.WarnInk,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (netState.advisorBanner != null) {
                                    Surface(
                                        onClick = { NetworkHealthMonitor.openSafeInternetPanel(this@MainLauncherActivity) },
                                        color = MalliColors.WarnBg,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "⚠️ ${netState.advisorBanner}",
                                            color = MalliColors.WarnInk,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (route != "sos") {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 8.dp,
                                border = BorderStroke(1.dp, MalliColors.Border)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            wakeWordController?.stop()
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                this@MainLauncherActivity,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!hasMic) {
                                                ensureFeaturePermission(Manifest.permission.RECORD_AUDIO)
                                                voiceDialogOpen.value = true
                                                voiceFeedbackText.value = "Acepta el permiso de micrófono para hablar con MALLI."
                                            } else {
                                                voiceDialogOpen.value = true
                                                voiceFeedbackText.value = "Te escucho... dime qué necesitas."
                                                launchVoiceRecognizer()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                                        modifier = Modifier.weight(1.3f).fillMaxHeight().heightIn(min = 56.dp)
                                    ) {
                                        Text(
                                            "🎙️ Di \"Malli\"",
                                            fontSize = (17f * fontBump).sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            telemetry.increment("sos_triggered")
                                            currentRouteState.value = "sos"
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                                        modifier = Modifier.weight(0.95f).fillMaxHeight().heightIn(min = 56.dp)
                                    ) {
                                        Text(
                                            "🆘 AYUDA",
                                            fontSize = (16f * fontBump).sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (route) {
                            "home" -> HomeLauncherScreen(
                                fontBump = fontBump,
                                blockedCount = blockedCount,
                                brightnessPercent = brightnessState.intValue,
                                volumePercent = volumeState.intValue,
                                speakerOn = speakerState.value,
                                latestRecord = latestRecord,
                                missedCaller = missedCallerState.value,
                                habitSuggestion = habitSug,
                                onAcceptHabit = { sug ->
                                    when (sug.actionType) {
                                        "call" -> {
                                            val c = contactsState.value.firstOrNull { it.name == sug.targetName }
                                            if (c != null) placePhoneCall(c.phone, c.name, false) else currentRouteState.value = "calls"
                                        }
                                        "calendar" -> currentRouteState.value = "calendar"
                                        "music" -> openYouTubeSearch(sug.targetName)
                                    }
                                },
                                onDismissHabit = { id ->
                                    habits.dismissSuggestion(id)
                                    refreshTick.intValue += 1
                                },
                                onReturnMissedCall = { number -> placePhoneCall(number, number, true) },
                                onNavigate = { next ->
                                    when (next) {
                                        "camera", "magnifier" -> ensureFeaturePermission(Manifest.permission.CAMERA)
                                        "photos" -> ensureFeaturePermission(
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                Manifest.permission.READ_MEDIA_IMAGES
                                            } else {
                                                Manifest.permission.READ_EXTERNAL_STORAGE
                                            }
                                        )
                                        "location" -> ensureFeaturePermission(Manifest.permission.ACCESS_FINE_LOCATION)
                                        "speaker" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            val btPerms = listOf(
                                                Manifest.permission.BLUETOOTH_CONNECT,
                                                Manifest.permission.BLUETOOTH_SCAN
                                            ).filter {
                                                ContextCompat.checkSelfPermission(this@MainLauncherActivity, it) != PackageManager.PERMISSION_GRANTED
                                            }
                                            if (btPerms.isNotEmpty()) {
                                                runtimePermsLauncher.launch(btPerms.toTypedArray())
                                            }
                                        }
                                    }
                                    currentRouteState.value = next
                                }
                            )

                            "calls" -> CallsAndInCallScreen(
                                fontBump = fontBump,
                                myOwnNumber = ownPhoneNumberState.value,
                                contacts = contactsState.value,
                                liveCall = liveCall,
                                selectedRingtoneId = selectedRingtoneState.value,
                                onSelectRingtone = { id ->
                                    repo.selectedRingtoneId = id
                                    selectedRingtoneState.value = id
                                    speak("Sonido del timbre guardado.")
                                },
                                onPreviewRingtone = { id ->
                                    MalliRingtonePlayer.previewOnce(this@MainLauncherActivity, id)
                                },
                                onImportDeviceContacts = { importDeviceContactsNow() },
                                onSaveOwnPhoneNumber = { num ->
                                    repo.myOwnPhoneNumber = num
                                    ownPhoneNumberState.value = num
                                    speak("Número guardado.")
                                },
                                onPlacePhoneCall = { p, n, spk -> placePhoneCall(p, n, spk) },
                                onPlaceWhatsAppVideo = { c -> openWhatsAppForContact(c) },
                                onSaveNewContact = { n, p ->
                                    val updated = contactsState.value + FamilyContact(UUID.randomUUID().toString(), n, "Guardado", p)
                                    repo.saveContacts(updated)
                                    contactsState.value = updated
                                    speak("Número guardado en tus contactos.")
                                },
                                onVolumeUp = { volumeState.intValue = RingtoneGuardian.adjustVolume(this@MainLauncherActivity, true) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Toca el botón verde Llamar junto a un familiar, o toca Marcar un número nuevo para usar el teclado.") }
                            )

                            "camera" -> SimpleCameraScreen(
                                fontBump = fontBump,
                                onPhotoSaved = { speak("Listo, tu foto quedó guardada en Ver Fotos.") },
                                onOpenPhotos = { currentRouteState.value = "photos" },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Apunta con tu teléfono y toca el botón verde grande que dice Tomar Foto Ahora.") }
                            )

                            "photos" -> PhotosGalleryScreen(
                                fontBump = fontBump,
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Desliza hacia abajo para ver tus fotos, pellizca para agrandarlas y toca Compartir para enviarlas a tu familia.") }
                            )

                            "speaker" -> AudioSpeakerConnectScreen(
                                fontBump = fontBump,
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Enciende tu bocina o tus audífonos y toca su nombre en la pantalla para conectarlos.") }
                            )

                            "google" -> GoogleSafeBrowserScreen(
                                fontBump = fontBump,
                                initialQuery = googleQueryState.value,
                                onBlockedSite = { reason ->
                                    telemetry.increment("scam_websites_blocked")
                                    speak(reason)
                                },
                                onQuickSavePassword = { svc, usr, pwd ->
                                    repo.addPassword(PasswordVaultItem(UUID.randomUUID().toString(), svc, usr, pwd))
                                    speak("Contraseña de $svc guardada con seguridad en tu bóveda.")
                                },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Escribe lo que quieres buscar y toca el botón Buscar. MALLI revisa que cada página sea segura.") }
                            )

                            "passwords" -> PasswordVaultScreen(
                                fontBump = fontBump,
                                repo = repo,
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Escribe tu número secreto de 4 cifras para consultar tus contraseñas guardadas.") }
                            )

                            "appstore" -> VerifiedAppStoreScreen(
                                fontBump = fontBump,
                                onLaunchExternalPackage = { pkg, lbl -> launchExternalAppWithPill(pkg, lbl) },
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Aquí encuentras aplicaciones seguras y verificadas, además de otras aplicaciones que ya tienes en este teléfono.") }
                            )

                            "calendar" -> CalendarSimpleScreen(
                                fontBump = fontBump,
                                events = eventsState.value,
                                alarms = alarmsState.value,
                                initialTimerSeconds = timerSecondsState.intValue,
                                onAddEvent = { ev ->
                                    repo.addCalendarEvent(ev)
                                    eventsState.value = repo.getCalendarEvents()
                                },
                                onAddAlarm = { h, m, lbl ->
                                    val timeStr = "%02d:%02d".format(h, m)
                                    repo.addPersonalAlarm(PersonalAlarmItem(UUID.randomUUID().toString(), timeStr, lbl, true))
                                    alarmsState.value = repo.getPersonalAlarms()
                                    MedicationAlarmReceiver.scheduleDailyOrNextTimeAlarm(
                                        context = this@MainLauncherActivity,
                                        requestCode = 5000 + alarmsState.value.size,
                                        hour24 = h,
                                        minute = m,
                                        label = lbl
                                    )
                                    speak("Alarma guardada para las $timeStr. Cuando suene, levanta el teléfono para apagarla y escuchar qué es.")
                                },
                                onStartTimedAlert = { mins, title ->
                                    MedicationAlarmReceiver.scheduleOneShotAlert(
                                        context = this@MainLauncherActivity,
                                        requestCode = 6100,
                                        kind = MedicationAlarmReceiver.KIND_TIMER,
                                        title = title,
                                        subtitle = "Temporizador de $mins minutos terminado",
                                        timeLabel = formatClockNow(),
                                        spokenMessage = "Se cumplió tu aviso de $mins minutos.",
                                        triggerAtMillis = System.currentTimeMillis() + mins * 60_000L
                                    )
                                },
                                onTriggerPersistentAlert = { payload ->
                                    activePersistentAlert.value = payload
                                },
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Aquí pones alarmas, temporizadores, cronómetro y recordatorios. Cuando suenen, solo levanta tu teléfono para silenciarlos y escuchar qué es.") }
                            )

                            "magnifier" -> MagnifierScreen(
                                fontBump = fontBump,
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Mueve la barra para hacer más grandes las letras y toca el botón de luz si está oscuro.") }
                            )

                            "location" -> LocationHelpScreen(
                                fontBump = fontBump,
                                homeAddress = repo.homeAddressLabel,
                                primaryContact = primaryContact,
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Toca el botón verde para ver el camino de regreso a tu casa, o el azul para enviar dónde estás a tu familia.") }
                            )

                            "doctor" -> DoctorModuleScreen(
                                fontBump = fontBump,
                                records = recordsState.value,
                                portalBaseUrl = repo.portalBaseUrl,
                                onSaveDoctorRecord = { rec ->
                                    val saved = repo.addDoctorClinicalRecord(rec)
                                    MedicationAlarmReceiver.scheduleNextRecordAlarms(this@MainLauncherActivity, saved)
                                    recordsState.value = repo.getClinicalRecords()
                                },
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Aquí puedes ver tus recetas y medicinas, o entregárselo a tu médico para que anote tu nueva receta.") }
                            )

                            "sos" -> SosEmergencyScreen(
                                fontBump = fontBump,
                                simulationMode = repo.sosSimulationMode,
                                latestRecord = latestRecord,
                                primaryContact = primaryContact,
                                onSpeak = { speak(it) },
                                onCallEmergencyNow = { phone, name -> placePhoneCall(phone, name, true) },
                                onCancelSos = {
                                    telemetry.increment("sos_cancelled")
                                    currentRouteState.value = "home"
                                    speak("Aviso cancelado. Qué bueno que estás bien.")
                                }
                            )

                            "family_settings" -> FamilySettingsScreen(
                                fontBump = fontBump,
                                repo = repo,
                                contacts = contactsState.value,
                                onSettingsChanged = { loadStateFromVault() },
                                onContactsChanged = { contactsState.value = it },
                                onRequestBasicPermissions = { requestAllBasicPermissions() },
                                onRequestHomeRole = { requestHomeRoleOneTap() },
                                onRequestDialerRole = { requestDialerRole() },
                                onRequestVpnShield = { requestVpnShield() },
                                onExitMalliToNormalPhone = {
                                    wakeWordController?.stop()
                                    hideFloatingOverlayPill()
                                    speak("Abriendo la opción para elegir la pantalla normal de tu teléfono.")
                                    openExitMalliLauncherChooser(this@MainLauncherActivity)
                                },
                                onRestartWelcomeFlow = {
                                    repo.seniorOnboardingDone = false
                                    seniorOnboardingDoneState.value = false
                                    permissionsStepDoneState.value = false
                                    currentRouteState.value = "home"
                                },
                                onSpeak = { speak(it) },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Esta pantalla es para familiares. Aquí se configura el tamaño de letra, los contactos, protecciones opcionales y actualizaciones.") }
                            )

                            "whatsapp_bridge" -> MessagingBridgeScreen(
                                title = "💬 WhatsApp con tu Familia",
                                subtitle = "Elige a un familiar para ir directo a su chat, o abre WhatsApp completo. Arriba verás el botón azul para volver a MALLI.",
                                fontBump = fontBump,
                                contacts = contactsState.value,
                                primaryActionLabel = "Abrir WhatsApp completo",
                                onContactAction = { c -> openWhatsAppForContact(c) },
                                onOpenFullApp = { launchExternalAppWithPill("com.whatsapp", "WhatsApp") },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Toca el nombre de un familiar para escribirle o hacer videollamada en WhatsApp.") }
                            )

                            "sms_bridge" -> MessagingBridgeScreen(
                                title = "✉️ Mensajes de Texto (SMS)",
                                subtitle = "Los mensajes sospechosos son revisados por MALLI automáticamente para protegerte de engaños.",
                                fontBump = fontBump,
                                contacts = contactsState.value,
                                primaryActionLabel = "Abrir mis Mensajes SMS",
                                onContactAction = { c ->
                                    showFloatingOverlayPill()
                                    val clean = c.phone.replace(Regex("[^0-9+]"), "")
                                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    try { startActivity(smsIntent) } catch (_: Exception) {}
                                },
                                onOpenFullApp = {
                                    showFloatingOverlayPill()
                                    val smsHome = Intent(Intent.ACTION_MAIN).apply {
                                        addCategory(Intent.CATEGORY_APP_MESSAGING)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    try { startActivity(smsHome) } catch (_: Exception) {}
                                },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Toca un familiar para enviarle un mensaje de texto normal.") }
                            )

                            "messenger_bridge" -> MessagingBridgeScreen(
                                title = "💬 Messenger",
                                subtitle = "Abre Messenger con protección contra mensajes engañosos y botón flotante para regresar a MALLI.",
                                fontBump = fontBump,
                                contacts = emptyList(),
                                primaryActionLabel = "Abrir Messenger ahora",
                                onContactAction = {},
                                onOpenFullApp = { launchExternalAppWithPill("com.facebook.orca", "Messenger") },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Toca el botón verde para abrir Messenger. Arriba tendrás el botón azul para volver a MALLI.") }
                            )

                            "music" -> YouTubeMusicBridgeScreen(
                                fontBump = fontBump,
                                onSearchYouTube = { q -> openYouTubeSearch(q) },
                                onOpenYouTubeHome = { launchExternalAppWithPill("com.google.android.youtube", "YouTube") },
                                onBack = { currentRouteState.value = "home" },
                                onHelp = { speak("Escribe lo que quieras ver o escuchar y toca Buscar en YouTube, o abre YouTube directamente.") }
                            )
                        }
                    }
                }

                // Aviso de 1 vez si falta el permiso de botón flotante "Volver a MALLI" al abrir WhatsApp/Messenger/YouTube
                val pendingExt = pendingOverlayLaunchState.value
                if (pendingExt != null) {
                    AlertDialog(
                        onDismissRequest = { pendingOverlayLaunchState.value = null },
                        title = { Text("🪟 Botón 'Volver a MALLI' encima", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Para que aparezca el botón flotante 'Volver a MALLI' encima de ${pendingExt.second}, activa el permiso 'Mostrar sobre otras apps' una sola vez.",
                                    fontSize = (15f * fontBump).sp
                                )
                                if (isXiaomiDevice()) {
                                    Text(
                                        "En teléfonos Xiaomi/Redmi también conviene permitir 'Ventanas emergentes en segundo plano'.",
                                        fontSize = 13.sp,
                                        color = MalliColors.InkMuted
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    pendingOverlayLaunchState.value = null
                                    requestOverlayPermissionScreen()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                            ) {
                                Text("Activar botón ahora", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    val (pkg, name) = pendingExt
                                    pendingOverlayLaunchState.value = null
                                    launchExternalAppWithPill(pkg, name, skipOverlayPrompt = true)
                                }
                            ) {
                                Text("Abrir ${pendingExt.second}")
                            }
                        }
                    )
                }

                // Modal de Asistente por Voz "Malli"
                if (voiceDialogOpen.value) {
                    var typedCmd by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = {
                            voiceDialogOpen.value = false
                            syncWakeWordState()
                        },
                        title = { Text("🎙️ Asistente MALLI", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(voiceFeedbackText.value, fontSize = (15f * fontBump).sp)
                                Button(
                                    onClick = { launchVoiceRecognizer() },
                                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                ) {
                                    Text("🎤 Tocar y hablar ahora", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedTextField(
                                    value = typedCmd,
                                    onValueChange = { typedCmd = it },
                                    label = { Text("O escribe tu pedido aquí") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (typedCmd.isNotBlank()) {
                                    Button(
                                        onClick = {
                                            val cmd = typedCmd
                                            typedCmd = ""
                                            handleVoicePhrase(cmd)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Ejecutar pedido", fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text("Pedidos rápidos:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { handleVoicePhrase("Malli sube el brillo") }, modifier = Modifier.weight(1f)) {
                                        Text("☀️ +Brillo", fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = { handleVoicePhrase("Malli sube el volumen") }, modifier = Modifier.weight(1f)) {
                                        Text("🔊 +Volumen", fontSize = 12.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { handleVoicePhrase("Malli toma una foto") }, modifier = Modifier.weight(1f)) {
                                        Text("📷 Foto", fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = { handleVoicePhrase("Malli cual es mi numero") }, modifier = Modifier.weight(1f)) {
                                        Text("📱 Mi número", fontSize = 12.sp)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                voiceDialogOpen.value = false
                                syncWakeWordState()
                            }) {
                                Text("Cerrar", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                // Pantalla persistente a pantalla completa (Pastillas, Alarmas, Temporizador, Recordatorios)
                // Empieza sonando -> Al levantar el teléfono se apaga el sonido, MALLI dice qué es y el mensaje queda fijo.
                val liveAlert = activePersistentAlert.value
                if (liveAlert != null) {
                    PersistentAlertScreen(
                        alert = liveAlert,
                        fontBump = fontBump,
                        onSpeak = { speak(it) },
                        onConfirmDone = {
                            if (liveAlert.kind == MedicationAlarmReceiver.KIND_MEDICATION) {
                                telemetry.increment("meds_taken_on_time")
                                speak("Excelente, anoté que ya tomaste tu medicina.")
                            } else {
                                speak("Listo, aviso cerrado.")
                            }
                            activePersistentAlert.value = null
                        },
                        onSnooze10Min = {
                            if (liveAlert.kind == MedicationAlarmReceiver.KIND_MEDICATION) {
                                telemetry.increment("meds_snoozed")
                            }
                            MedicationAlarmReceiver.scheduleOneShotAlert(
                                context = this@MainLauncherActivity,
                                requestCode = 6999,
                                kind = liveAlert.kind,
                                title = liveAlert.title,
                                subtitle = liveAlert.subtitle,
                                timeLabel = formatClockNow(),
                                spokenMessage = liveAlert.spokenMessage,
                                triggerAtMillis = System.currentTimeMillis() + 10 * 60_000L
                            )
                            activePersistentAlert.value = null
                            speak("De acuerdo, volveré a avisarte en 10 minutos.")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MessagingBridgeScreen(
    title: String,
    subtitle: String,
    fontBump: Float,
    contacts: List<FamilyContact>,
    primaryActionLabel: String,
    onContactAction: (FamilyContact) -> Unit,
    onOpenFullApp: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader(title, fontBump, onBack, onHelp)
        Text(subtitle, fontSize = (15f * fontBump).sp, color = MalliColors.InkMuted)
        Button(
            onClick = onOpenFullApp,
            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
        ) {
            Text(primaryActionLabel, fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
        }
        contacts.forEach { c ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(c.name, fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                        Text(c.role, fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                    }
                    Button(
                        onClick = { onContactAction(c) },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Escribir", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeMusicBridgeScreen(
    fontBump: Float,
    onSearchYouTube: (String) -> Unit,
    onOpenYouTubeHome: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("▶️ YouTube Videos y Música", fontBump, onBack, onHelp)
        Button(
            onClick = onOpenYouTubeHome,
            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
        ) {
            Text("▶️ Abrir YouTube", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar un video, noticia o canción") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { if (query.isNotBlank()) onSearchYouTube(query) else onOpenYouTubeHome() },
            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text("🔍 Buscar en YouTube", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold)
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MalliColors.SafeBg),
            border = BorderStroke(1.dp, MalliColors.SafeBorder),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Consejo: mientras ves un video, arriba tendrás los botones 'Agrandar' (pantalla completa acostada) y 'Volver a MALLI'. Si aparece el botón 'Saltar anuncio', MALLI lo presiona solo.",
                fontSize = (14f * fontBump).sp,
                color = MalliColors.SafeInk,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

private fun formatClockNow(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun formatDayPeriod(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h in 5..11 -> "Mañana"
        h in 12..18 -> "Tarde"
        else -> "Noche"
    }
}

private fun formatShortDate(): String =
    SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() }
