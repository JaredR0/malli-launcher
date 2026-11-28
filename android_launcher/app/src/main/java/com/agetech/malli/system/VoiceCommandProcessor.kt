package com.agetech.malli.system

import com.agetech.malli.security.PhishingAnalyzer

/**
 * Procesador determinista Pre-IA de comandos por voz (100% offline, latencia cero).
 * Reconoce la palabra clave "Malli" / "Malla" / "Mayi" y traduce frases cotidianas
 * del adulto mayor en acciones exactas del launcher y del sistema.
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
        data object OpenCamera : CommandAction()
        data object OpenPhotos : CommandAction()
        data object OpenSpeakerConnect : CommandAction()
        data object OpenWifiConnect : CommandAction()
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
        data object ReadNextMedication : CommandAction()
        data class CallContact(val queryName: String, val isVideo: Boolean, val speakerOn: Boolean) : CommandAction()
        data object OpenMagnifier : CommandAction()
        data object OpenLocation : CommandAction()
        data object FontExtraLarge : CommandAction()
        data class Unknown(val original: String) : CommandAction()
    }

    private val wakePrefixRegex = Regex(
        """^(?:oye\s+|hola\s+)?(?:malli|malla|mayi|maly|mali|molly)\b[\s,.:!?-]*""",
        RegexOption.IGNORE_CASE
    )
    private val calcRegex = Regex("""(\d+)\s*(mas|\+|menos|-|por|x|\*)\s*(\d+)""")
    private val numberRegex = Regex("""(\d+)""")

    fun parse(rawInput: String): CommandAction {
        val norm = PhishingAnalyzer.normalize(rawInput)
        if (norm.isBlank()) return CommandAction.Unknown(rawInput)

        val hasWake = wakePrefixRegex.containsMatchIn(norm)
        val cmd = norm.replace(wakePrefixRegex, "").trim()
        if (hasWake && cmd.isBlank()) return CommandAction.WakeOnly

        // 1. Comando compuesto en llamada ("malli pon altavoz no escucho")
        if (cmd.contains("altavoz") && (cmd.contains("no escucho") || cmd.contains("no oigo") || cmd.contains("mas volumen") || cmd.contains("sube"))) {
            return CommandAction.SpeakerAndMaxVolume
        }
        if (cmd.contains("altavoz")) {
            val turnOff = cmd.contains("quita") || cmd.contains("apaga") || cmd.contains("desactiva")
            return CommandAction.SpeakerToggle(!turnOff)
        }
        if (cmd.contains("cuelga") || cmd.contains("colgar") || cmd.contains("termina la llamada")) {
            return CommandAction.HangUpCall
        }

        // 2. Brillo y volumen
        if (cmd.contains("mas brillo") || cmd.contains("sube el brillo") || cmd.contains("subir brillo") || cmd.contains("muy oscuro")) {
            return CommandAction.BrightnessChange(true)
        }
        if (cmd.contains("menos brillo") || cmd.contains("baja el brillo") || cmd.contains("bajar brillo") || cmd.contains("lastima la luz")) {
            return CommandAction.BrightnessChange(false)
        }
        if (cmd.contains("mas volumen") || cmd.contains("sube el volumen") || cmd.contains("subir volumen") || cmd.contains("no escucho") || cmd.contains("no oigo")) {
            return CommandAction.VolumeChange(true)
        }
        if (cmd.contains("menos volumen") || cmd.contains("baja el volumen") || cmd.contains("bajar volumen")) {
            return CommandAction.VolumeChange(false)
        }

        // 3. Linterna, Cámara, Fotos, Bocina, Wi-Fi
        if (cmd.contains("linterna") || cmd.contains("prende la luz") || cmd.contains("apaga la luz")) {
            val turnOff = cmd.contains("apaga") || cmd.contains("quita")
            return CommandAction.FlashlightToggle(!turnOff)
        }
        if (cmd.contains("toma una foto") || cmd.contains("tomar foto") || cmd.contains("abre la camara") || cmd.contains("sacar foto")) {
            return CommandAction.OpenCamera
        }
        if (cmd.contains("fotos") || cmd.contains("galeria") || cmd.contains("album")) {
            return CommandAction.OpenPhotos
        }
        if (cmd.contains("bocina") || cmd.contains("audifono") || cmd.contains("aparato auditivo")) {
            return CommandAction.OpenSpeakerConnect
        }
        if (cmd.contains("wifi") || cmd.contains("wi-fi") || cmd.contains("conectame al internet") || cmd.contains("poner internet")) {
            return CommandAction.OpenWifiConnect
        }

        // 4. Mi propio número, calculadora hablada y temporizador de cocina
        if (cmd.contains("cual es mi numero") || cmd.contains("mi propio numero")) {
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

        // 5. Pantalla completa de video (YouTube), YouTube Música y Google Seguro
        if (cmd.contains("agranda la imagen") || cmd.contains("pantalla completa") ||
            cmd.contains("video grande") || cmd.contains("acuesta la pantalla") ||
            cmd.contains("ponlo acostado") || cmd.contains("hazlo grande") ||
            cmd.contains("pantalla normal") || cmd.contains("hazlo pequeno")
        ) {
            val shrink = cmd.contains("sal de pantalla") || cmd.contains("salir de pantalla") ||
                cmd.contains("pantalla normal") || cmd.contains("hazlo pequeno") || cmd.contains("mas pequeno")
            return CommandAction.ToggleYouTubeFullscreen(expand = !shrink)
        }
        if (cmd.contains("youtube") || cmd.contains("musica") || cmd.contains("cancion") || cmd.contains("boleros") || cmd.contains("rancheras") || cmd.contains("marimba")) {
            val clean = cmd
                .replace(Regex("(?:busca(?:r)?|pon(?:er)?|quiero poner)\\s*(?:en\\s+youtube)?"), "")
                .replace(Regex("(?:en\\s+youtube|musica\\s+de|canciones\\s+de)"), "")
                .trim()
                .ifBlank { "Boleros clásicos inolvidables" }
            return CommandAction.SearchYouTube(clean)
        }
        if (cmd.contains("google") || cmd.startsWith("busca ") || cmd.startsWith("buscar ")) {
            val clean = cmd
                .replace(Regex("busca(?:r)?\\s+en\\s+google"), "")
                .replace(Regex("abre\\s+google"), "")
                .replace(Regex("^busca(?:r)?\\s+"), "")
                .trim()
            return CommandAction.SearchGoogle(clean)
        }

        // 6. Contraseñas, Calendario, Lupa, Ubicación, Medicina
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
        if (cmd.contains("donde estoy") || cmd.contains("ubicacion") || cmd.contains("regresar a casa")) return CommandAction.OpenLocation
        if (cmd.contains("medicina") || cmd.contains("pastilla") || cmd.contains("receta")) return CommandAction.ReadNextMedication
        if (cmd.contains("letra mas grande") || cmd.contains("no veo bien")) return CommandAction.FontExtraLarge

        // 7. Llamadas y Videollamadas
        if (cmd.contains("videollamada") || cmd.contains("video llamada")) {
            val target = cmd.replace(Regex(".*(?:videollamada|video llamada)(?:\\s+(?:con|a))?"), "").trim()
            return CommandAction.CallContact(target, isVideo = true, speakerOn = true)
        }
        if (cmd.contains("llama") || cmd.contains("llamar")) {
            val speaker = cmd.contains("altavoz")
            val target = cmd.replace(Regex(".*(?:llama(?:r)?)(?:\\s+a)?"), "")
                .replace("en altavoz", "")
                .replace("con altavoz", "")
                .trim()
            return CommandAction.CallContact(target, isVideo = false, speakerOn = speaker)
        }

        return CommandAction.Unknown(rawInput)
    }
}
