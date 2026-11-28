package com.agetech.buscarmalli

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Escucha automáticamente la respuesta SMS "MALLI_POS ..." enviada por el teléfono del adulto mayor
 * (sin que el adulto mayor haya necesitado internet ni datos móviles) y actualiza el mapa en vivo.
 */
class LocationReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val body = messages.joinToString(" ") { it.messageBody ?: "" }
        if (body.isBlank()) return

        val store = BuscarMalliStore(context)
        val expectedCode = store.pairingCode.trim()

        val fix = BuscarMalliProtocol.parseLocationReply(body)
        if (fix != null) {
            if (expectedCode.isBlank() || fix.code.equals(expectedCode, ignoreCase = true)) {
                store.recordLocationFix(fix)
            }
            return
        }

        val noFix = BuscarMalliProtocol.parseNoFixReply(body)
        if (noFix != null) {
            if (expectedCode.isBlank() || noFix.code.equals(expectedCode, ignoreCase = true)) {
                BuscarMalliStore.publishStatus(
                    "⚠️ El teléfono respondió a las ${noFix.timeLabel} (Batería ${noFix.batteryPercent}%), pero está en un lugar cerrado sin señal de satélite GPS. Intenta en 1 minuto."
                )
            }
        }
    }
}
