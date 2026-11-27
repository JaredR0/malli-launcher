package com.agetech.malli.system

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.agetech.malli.MainLauncherActivity
import com.agetech.malli.data.EncryptedVaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Capa 1 (ROLE_DIALER): Reemplaza la pantalla de llamadas entrantes y en curso de Android
 * por la ventana simplificada de MALLI (1 toque para contestar sin deslizar + botón gigante de Altavoz).
 */
class MalliInCallService : InCallService() {

    data class LiveCallState(
        val phoneNumber: String,
        val state: Int, // Call.STATE_RINGING, STATE_ACTIVE, STATE_DIALING...
        val speakerOn: Boolean
    )

    companion object {
        @Volatile
        private var serviceInstance: MalliInCallService? = null

        @Volatile
        private var activeCall: Call? = null

        private val _liveCall = MutableStateFlow<LiveCallState?>(null)
        val liveCall: StateFlow<LiveCallState?> = _liveCall.asStateFlow()

        fun answerIncomingCall(withSpeaker: Boolean = true) {
            MalliRingtonePlayer.stop()
            activeCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
            if (withSpeaker) setSpeakerphone(true)
        }

        fun rejectOrHangUp() {
            MalliRingtonePlayer.stop()
            val c = activeCall ?: return
            val st = getCallStateCompat(c)
            if (st == Call.STATE_RINGING) {
                c.reject(false, null)
            } else {
                c.disconnect()
            }
        }

        @Suppress("DEPRECATION")
        fun setSpeakerphone(enable: Boolean) {
            val svc = serviceInstance ?: return
            val route = if (enable) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
            try {
                svc.setAudioRoute(route)
                _liveCall.value = _liveCall.value?.copy(speakerOn = enable)
            } catch (_: Exception) {
            }
        }

        @Suppress("DEPRECATION")
        private fun getCallStateCompat(call: Call): Int {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                call.details.state
            } else {
                call.state
            }
        }
    }

    private var wasAnswered = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state != Call.STATE_RINGING) {
                MalliRingtonePlayer.stop()
            }
            if (state == Call.STATE_ACTIVE) wasAnswered = true
            updateLiveState(call, state)
            if (state == Call.STATE_DISCONNECTED) {
                if (!wasAnswered) {
                    val number = call.details?.handle?.schemeSpecificPart ?: "Número desconocido"
                    EncryptedVaultRepository(applicationContext).lastMissedCaller = number
                }
                activeCall = null
                _liveCall.value = null
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        wasAnswered = false
        activeCall = call
        call.registerCallback(callCallback)
        val st = getCallStateCompat(call)
        updateLiveState(call, st)

        if (st == Call.STATE_RINGING) {
            val toneId = EncryptedVaultRepository(applicationContext).selectedRingtoneId
            MalliRingtonePlayer.startRinging(applicationContext, toneId)
        }

        // Traer la ventana simplificada de MALLI al frente para contestar en 1 solo toque
        val uiIntent = Intent(this, MainLauncherActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("open_live_call", true)
        }
        startActivity(uiIntent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        MalliRingtonePlayer.stop()
        call.unregisterCallback(callCallback)
        if (activeCall == call) {
            activeCall = null
            _liveCall.value = null
        }
    }

    @Suppress("DEPRECATION")
    private fun updateLiveState(call: Call, state: Int) {
        val number = call.details?.handle?.schemeSpecificPart ?: "Desconocido"
        val isSpk = callAudioState?.route == CallAudioState.ROUTE_SPEAKER
        _liveCall.value = LiveCallState(phoneNumber = number, state = state, speakerOn = isSpk)
    }

    override fun onDestroy() {
        MalliRingtonePlayer.stop()
        serviceInstance = null
        super.onDestroy()
    }
}
