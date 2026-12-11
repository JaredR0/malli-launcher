package com.agetech.malli.system

import com.agetech.malli.security.PhishingAnalyzer

/**
 * Procesador determinista inteligente de comandos por voz (100% offline, latencia cero).
 * Traduce frases cotidianas del adulto mayor en acciones reales del launcher, WhatsApp,
 * YouTube, llamadas, altavoz y cualquier aplicación instalada en el teléfono.
 */
object VoiceCommandProcessor {

    sealed class CommandAction {
        data object WakeOnly : CommandAction()
        data object SpeakerAndMaxVolume : CommandAction()
        data class SpeakerToggle(val enable: Boolean) : CommandAction()
        data object HangUpCall : CommandAction()
        data class BrightnessChange(val increase: Boolean) : CommandAction()
        data class VolumeChange(val increase: Boolean) : CommandAction()
        data class FlashlightToggle(val enable: Boolean) : CommandAction()
        data object OpenHome : CommandAction()
        data object OpenPhone : CommandAction()
        data object OpenDoctor : CommandAction()
        data object OpenAppStore : CommandAction()
        data object OpenCamera : CommandAction()
        data object OpenPhotos : CommandAction()
        data object OpenSpeakerConnect : CommandAction()
        data object OpenWifiConnect : CommandAction()
        data class OpenApp(val appQuery: String, val withSpeaker: Boolean = false) : CommandAction()
        data class WhatsAppContact(
            val queryName: String,
            val isCall: Boolean = false,
            val isVideo: Boolean = false,
            val speakerOn: Boolean = false
        ) : CommandAction()
        data class SearchYouTube(val query: String) : CommandAction()
        data class ToggleYouTubeFullscreen(val expand: Boolean) : CommandAction()
        data class SearchGoogle(val query: String) : CommandAction()
        data object OpenPasswords : CommandAction()
        data object OpenCalendar : CommandAction()
        data class AddCalendarEvent(val title: String, val dayGroup: String) : CommandAction()
        data class StartKitchenTimer(val minutes: Int) : CommandAction()
        data class SetAlarm(val hour24: Int, val minute: Int, val label: String) : CommandAction()
        data class AddReminder(val title: String, val minutesFromNow: Int?, val dayGroup: String) : CommandAction()
        data object OpenStopwatch : CommandAction()
        data class CalculatorResult(val expression: String, val result: Long) : CommandAction()
        data object ReadOwnNumber : CommandAction()
        data object ReadTimeAndDate : CommandAction()
        data object ReadNextMedication : CommandAction()
        data class CallNumber(val digits: String, val speakerOn: Boolean) : CommandAction()
        data class CallContact(val queryName: String, val isVideo: Boolean, val speakerOn: Boolean) : CommandAction()
        data object OpenMagnifier : CommandAction()
        data object OpenLocation : CommandAction()
        data object FontExtraLarge : CommandAction()
        data class Unknown(val original: String) : CommandAction()
    }

    private val wakePrefixRegex = Regex(
        """^(?:oye\s+|hola\s+|por\s+favor\s+)?(?:malli|malla|mayi|maly|mali|molly)\b[\s,.:!?-]*""",
        RegexOption.IGNORE_CASE
    )
    private val calcRegex = Regex("""(\d+)\s*(mas|\+|menos|-|por|x|\*)\s*(\d+)""")
    private val numberRegex = Regex("""(\d+)""")

    private fun mentionsWhatsApp(cmd: String): Boolean =
        cmd.contains("whatsapp") || cmd.contains("wasap") || cmd.contains("guasap") || cmd.contains("watsap")

    private fun extractPersonAfterConnectors(cmd: String): String {
        return cmd
            .replace(Regex("\\b(?:en|por|de|el|la|un|una|mi|mis)\\s+(?:whatsapp|wasap|guasap|watsap)\\b"), " ")
            .replace(Regex("\\b(?:whatsapp|wasap|guasap|watsap)\\b"), " ")
            .replace(Regex("\\b(?:en|con)\\s+altavoz\\b"), " ")
            .replace(Regex("\\baltavoz\\b"), " ")
            .replace(
                Regex(
                    """^(?:quiero\s+|necesito\s+|puedes\s+|por\s+favor\s+)*(?:hablar|platicar|chatear|escribir|escribirle|mandar(?:le)?\s+(?:un\s+)?mensaje|enviar(?:le)?\s+(?:un\s+)?mensaje|buscar|busca|llamar|llamarle|llama|hacer\s+(?:una\s+)?videollamada|videollamada|video\s+llamada)\s*(?:con|a|para|al|de)?\s*"""
                ),
                ""
            )
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parse(rawInput: String): CommandAction {
        val norm = PhishingAnalyzer.normalize(rawInput)
        if (norm.isBlank()) return CommandAction.Unknown(rawInput)

        val hasWake = wakePrefixRegex.containsMatchIn(norm)
        val cmd = norm.replace(wakePrefixRegex, "").trim()
        if (hasWake && cmd.isBlank()) return CommandAction.WakeOnly

        val wantsSpeaker = cmd.contains("altavoz") || cmd.contains("manos libres")

        // 1. WhatsApp inteligente: altavoz en WhatsApp, buscar/hablar/llamar a un contacto, o abrir WhatsApp
        if (mentionsWhatsApp(cmd)) {
            val isVideo = cmd.contains("videollamada") || cmd.contains("video llamada") || cmd.contains("ver a")
            val isCall = isVideo || cmd.contains("llama") || cmd.contains("llamar") || cmd.contains("hablar")
            val isMessageOrSearch = cmd.contains("mensaje") || cmd.contains("escrib") || cmd.contains("chat") ||
                cmd.contains("platicar") || cmd.contains("busca") || cmd.contains("buscar")

            val person = extractPersonAfterConnectors(cmd)
                .replace(Regex("^(?:abre|abrir|entra|entrar|ir|pon|poner|activa|activar|quita|quitar|apaga|apagar)\\s*(?:a|en|el|la)?\\s*"), "")
                .trim()

            if (person.isNotBlank() && (isCall || isMessageOrSearch) && person !in setOf("en", "a", "el", "la", "al")) {
                return CommandAction.WhatsAppContact(
                    queryName = person,
                    isCall = isCall,
                    isVideo = isVideo,
                    speakerOn = wantsSpeaker || isVideo
                )
            }
            if (wantsSpeaker) {
                val turnOff = cmd.contains("quita") || cmd.contains("apaga") || cmd.contains("desactiva")
                return if (turnOff) {
                    CommandAction.SpeakerToggle(false)
                } else {
                    CommandAction.OpenApp("whatsapp", withSpeaker = true)
                }
            }
            return CommandAction.OpenApp("whatsapp", withSpeaker = false)
        }

        // 2. Comandos de altavoz y llamada activa
        if (wantsSpeaker && (cmd.contains("no escucho") || cmd.contains("no oigo") || cmd.contains("mas volumen") || cmd.contains("sube"))) {
            return CommandAction.SpeakerAndMaxVolume
        }
        if (wantsSpeaker && !cmd.contains("llama") && !cmd.contains("marca") && !cmd.contains("hablar") && !cmd.contains("videollamada")) {
            val turnOff = cmd.contains("quita") || cmd.contains("apaga") || cmd.contains("desactiva")
            return CommandAction.SpeakerToggle(!turnOff)
        }
        if (cmd.contains("cuelga") || cmd.contains("colgar") || cmd.contains("termina la llamada") || cmd.contains("corta la llamada")) {
            return CommandAction.HangUpCall
        }

        // 3. Brillo y volumen
        if (cmd.contains("mas brillo") || cmd.contains("sube el brillo") || cmd.contains("subir brillo") || cmd.contains("muy oscuro")) {
            return CommandAction.BrightnessChange(true)
        }
        if (cmd.contains("menos brillo") || cmd.contains("baja el brillo") || cmd.contains("bajar brillo") || cmd.contains("lastima la luz")) {
            return CommandAction.BrightnessChange(false)
        }
        if (cmd.contains("mas volumen") || cmd.contains("sube el volumen") || cmd.contains("subir volumen") ||
            cmd.contains("subele") || cmd.contains("no escucho") || cmd.contains("no oigo")
        ) {
            return CommandAction.VolumeChange(true)
        }
        if (cmd.contains("menos volumen") || cmd.contains("baja el volumen") || cmd.contains("bajar volumen") || cmd.contains("bajale")) {
            return CommandAction.VolumeChange(false)
        }

        // 4. Hora, fecha, mi número, calculadora, alarmas, recordatorios y temporizador
        if (cmd.contains("que hora es") || cmd.contains("dime la hora") || cmd.contains("que dia es") || cmd.contains("que fecha es")) {
            return CommandAction.ReadTimeAndDate
        }
        if (cmd.contains("cual es mi numero") || cmd.contains("mi propio numero") || cmd.contains("mi numero de telefono")) {
            return CommandAction.ReadOwnNumber
        }
        if (cmd.contains("cuanto es ")) {
            val m = calcRegex.find(cmd)
            if (m != null) {
                val a = m.groupValues[1].toLongOrNull() ?: 0L
                val op = m.groupValues[2]
                val b = m.groupValues[3].toLongOrNull() ?: 0L
                val res = when (op) {
                    "mas", "+" -> a + b
                    "menos", "-" -> a - b
                    else -> a * b
                }
                return CommandAction.CalculatorResult("$a $op $b", res)
            }
        }
        if (cmd.contains("cronometro")) {
            return CommandAction.OpenStopwatch
        }
        if (cmd.contains("alarma") || cmd.contains("despiertame")) {
            val timeMatch = Regex("""(\d{1,2})(?::(\d{2}))?""").find(cmd)
            var hour = timeMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = timeMatch?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            if ((cmd.contains("tarde") || cmd.contains("noche") || cmd.contains("pm")) && hour in 1..11) {
                hour += 12
            } else if ((cmd.contains("manana") || cmd.contains("am")) && hour == 12) {
                hour = 0
            }
            val label = cmd
                .replace(Regex(".*(?:para|de)\\s+"), "")
                .replace(Regex("^(?:pon(?:er)?|establece(?:r)?|crea(?:r)?)\\s+(?:una\\s+)?alarma.*"), "")
                .trim()
                .ifBlank { "Tu alarma de las %02d:%02d".format(hour, minute) }
            return CommandAction.SetAlarm(hour, minute, label)
        }
        if (cmd.contains("recuerdame") || cmd.contains("recordatorio")) {
            val inMinsMatch = Regex("""en\s+(\d+)\s*minut""").find(cmd)
            val mins = inMinsMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 240)
            val title = cmd
                .replace(Regex(".*(?:recuerdame|recordatorio)(?:\\s+de|\\s+que)?"), "")
                .replace(Regex("en\\s+\\d+\\s*minutos?"), "")
                .trim()
                .ifBlank { "Recordatorio importante" }
            val day = when {
                cmd.contains("manana") -> "Mañana"
                cmd.contains("semana") -> "Esta semana"
                else -> "Hoy"
            }
            return CommandAction.AddReminder(title, mins, day)
        }
        if (cmd.contains("avisame en ") || cmd.contains("temporizador") || cmd.contains("estufa")) {
            val mins = numberRegex.find(cmd)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 180) ?: 15
            return CommandAction.StartKitchenTimer(mins)
        }

        // 5. Linterna, Cámara, Fotos, Bocina, Wi-Fi, Inicio
        if (cmd.contains("linterna") || cmd.contains("prende la luz") || cmd.contains("enciende la luz") || cmd.contains("apaga la luz")) {
            val turnOff = cmd.contains("apaga") || cmd.contains("quita")
            return CommandAction.FlashlightToggle(!turnOff)
        }
        if (cmd.contains("toma una foto") || cmd.contains("tomar foto") || cmd.contains("abre la camara") ||
            cmd.contains("abrir camara") || cmd.contains("sacar foto") || cmd == "camara"
        ) {
            return CommandAction.OpenCamera
        }
        if (cmd.contains("fotos") || cmd.contains("galeria") || cmd.contains("album")) {
            return CommandAction.OpenPhotos
        }
        if (cmd.contains("bocina") || cmd.contains("audifono") || cmd.contains("aparato auditivo") || cmd.contains("bluetooth")) {
            return CommandAction.OpenSpeakerConnect
        }
        if (cmd.contains("wifi") || cmd.contains("wi-fi") || cmd.contains("conectame al internet") || cmd.contains("poner internet")) {
            return CommandAction.OpenWifiConnect
        }
        if (cmd.contains("volver a inicio") || cmd.contains("ir a inicio") || cmd.contains("pantalla principal") || cmd == "inicio") {
            return CommandAction.OpenHome
        }

        // 6. Pantalla completa de video, YouTube / Música / Videos con búsqueda directa
        if (cmd.contains("agranda la imagen") || cmd.contains("pantalla completa") ||
            cmd.contains("video grande") || cmd.contains("acuesta la pantalla") ||
            cmd.contains("ponlo acostado") || cmd.contains("hazlo grande") ||
            cmd.contains("pantalla normal") || cmd.contains("hazlo pequeno")
        ) {
            val shrink = cmd.contains("sal de pantalla") || cmd.contains("salir de pantalla") ||
                cmd.contains("pantalla normal") || cmd.contains("hazlo pequeno") || cmd.contains("mas pequeno")
            return CommandAction.ToggleYouTubeFullscreen(expand = !shrink)
        }
        if (cmd.contains("youtube") || cmd.contains("musica") || cmd.contains("cancion") ||
            cmd.contains("escuchar") || cmd.contains("video") || cmd.contains("boleros") ||
            cmd.contains("rancheras") || cmd.contains("marimba") || cmd.contains("cumbia") ||
            cmd.contains("alabanza") || cmd.contains("misa")
        ) {
            val clean = cmd
                .replace(Regex("^(?:quiero\\s+|pon(?:me|er)?\\s+|busca(?:me|r)?\\s+|abre\\s+|abrir\\s+|ver\\s+|oir\\s+|escuchar\\s+)+"), "")
                .replace(Regex("\\b(?:en\\s+youtube|youtube|videos?\\s+de|musica\\s+de|canciones?\\s+de|algo\\s+de|a\\s+escuchar)\\b"), " ")
                .replace(Regex("^(?:de|a|el|la|los|las|un|una)\\s+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            return CommandAction.SearchYouTube(clean)
        }

        // 7. Google y búsquedas web
        if (cmd.contains("google") || cmd.startsWith("busca ") || cmd.startsWith("buscar ") || cmd.startsWith("investig")) {
            val clean = cmd
                .replace(Regex("busca(?:r)?\\s+en\\s+google"), "")
                .replace(Regex("(?:abre|abrir|entra\\s+a)\\s+google"), "")
                .replace(Regex("^(?:busca(?:r)?|investiga(?:r)?)\\s+"), "")
                .trim()
            return CommandAction.SearchGoogle(clean)
        }

        // 8. Módulos internos de MALLI
        if (cmd.contains("contrasena") || cmd.contains("clave")) return CommandAction.OpenPasswords
        if (cmd.contains("calendario") || cmd.contains("agenda") || cmd.contains("anota")) {
            if (cmd.contains("anota") || cmd.contains("agrega")) {
                val title = cmd.replace(Regex(".*(?:anota|agrega)(?:\\s+en\\s+mi\\s+calendario)?(?:\\s+que)?"), "")
                    .trim()
                    .ifBlank { "Recordatorio personal" }
                val day = when {
                    cmd.contains("hoy") -> "Hoy"
                    cmd.contains("manana") -> "Mañana"
                    else -> "Esta semana"
                }
                return CommandAction.AddCalendarEvent(title, day)
            }
            return CommandAction.OpenCalendar
        }
        if (cmd.contains("lupa") || cmd.contains("agrandar")) return CommandAction.OpenMagnifier
        if (cmd.contains("donde estoy") || cmd.contains("ubicacion") || cmd.contains("regresar a casa") || cmd.contains("mapa")) {
            return CommandAction.OpenLocation
        }
        if (cmd.contains("medicina") || cmd.contains("pastilla") || cmd.contains("receta")) {
            return if (cmd.contains("abre") || cmd.contains("ver")) CommandAction.OpenDoctor else CommandAction.ReadNextMedication
        }
        if (cmd.contains("doctor") || cmd.contains("medico")) return CommandAction.OpenDoctor
        if (cmd.contains("aplicaciones") || cmd.contains("mis apps") || cmd.contains("tienda")) return CommandAction.OpenAppStore
        if (cmd.contains("contactos") || cmd == "telefono" || cmd == "abre telefono" || cmd == "abrir telefono") {
            return CommandAction.OpenPhone
        }
        if (cmd.contains("letra mas grande") || cmd.contains("no veo bien")) return CommandAction.FontExtraLarge

        // 9. Videollamadas, mensajes a contactos, llamadas por nombre o por número
        if (cmd.contains("videollamada") || cmd.contains("video llamada")) {
            val target = extractPersonAfterConnectors(cmd)
            return CommandAction.WhatsAppContact(target, isCall = true, isVideo = true, speakerOn = true)
        }
        if (cmd.contains("mensaje a ") || cmd.contains("escribir a ") || cmd.contains("escribe a ") || cmd.contains("escribirle a ")) {
            val target = extractPersonAfterConnectors(cmd)
            if (target.isNotBlank()) {
                return CommandAction.WhatsAppContact(target, isCall = false, isVideo = false, speakerOn = wantsSpeaker)
            }
        }
        if (cmd.contains("llama") || cmd.contains("llamar") || cmd.contains("marca ") || cmd.contains("marcar ") ||
            cmd.contains("quiero hablar con") || cmd.contains("hablar con")
        ) {
            val digitsOnly = cmd.replace(Regex("[^0-9]"), "")
            if (digitsOnly.length >= 7) {
                return CommandAction.CallNumber(digitsOnly, speakerOn = wantsSpeaker)
            }
            val target = cmd
                .replace(Regex(".*(?:llama(?:r|le)?|marca(?:r)?|hablar)(?:\\s+(?:a|con|al))?"), "")
                .replace("en altavoz", "")
                .replace("con altavoz", "")
                .replace("altavoz", "")
                .trim()
            return CommandAction.CallContact(target, isVideo = false, speakerOn = wantsSpeaker)
        }

        // 10. Abrir cualquier aplicación instalada por su nombre ("abre messenger", "abre facebook", "entra a tiktok", etc.)
        val openAppMatch = Regex(
            """^(?:abre|abrir|abreme|entra(?:r)?\s+a|ir\s+a|pon(?:er)?|inicia(?:r)?|quiero\s+(?:abrir|entrar\s+a|ir\s+a|usar))\s+(?:la\s+aplicacion\s+(?:de\s+)?|el\s+|la\s+)?(.+)$"""
        ).find(cmd)
        if (openAppMatch != null) {
            val appName = openAppMatch.groupValues[1]
                .replace(Regex("\\b(?:en|con)\\s+altavoz\\b"), "")
                .trim()
            if (appName.isNotBlank()) {
                return CommandAction.OpenApp(appName, withSpeaker = wantsSpeaker)
            }
        }

        // Si el usuario simplemente dijo el nombre de una app popular ("messenger", "facebook", "mensajes")
        if (cmd in setOf("messenger", "facebook", "mensajes", "sms", "instagram", "tiktok", "spotify", "biblia")) {
            return CommandAction.OpenApp(cmd, withSpeaker = wantsSpeaker)
        }

        return CommandAction.Unknown(rawInput)
    }
}
