package com.agetech.malli

import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.DoctorValidation
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.MedicalProfile
import com.agetech.malli.data.MedicationItem
import com.agetech.malli.data.QrCodeEncoder
import com.agetech.malli.security.MalliGuardianAccessibilityService
import com.agetech.malli.security.PhishingAnalyzer
import com.agetech.malli.security.SafeWebScanner
import com.agetech.malli.system.CaregiverLocationResponder
import com.agetech.malli.system.FreeCloudLocatorSync
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.system.MalliWakeWordController
import com.agetech.malli.system.PhoneLiftDetector
import com.agetech.malli.system.VoiceCommandProcessor
import com.agetech.malli.ui.YouTubeAdBlocker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias locales (JVM) para verificar seguridad, integridad clínica,
 * comandos de voz deterministas y generación QR ISO/IEC 18004 de MALLI 1.0.
 */
class CoreLogicTest {

    @Test
    fun phishingAnalyzerDetectsBankAndPrizeScams() {
        val scam = PhishingAnalyzer.analyzeMessage(
            senderIsKnownContact = false,
            messageText = "URGENTE: Tu cuenta bancaria fue bloqueada, verifica en http://banco-seguro.xyz y envía tu código de 6 dígitos."
        )
        assertEquals(PhishingAnalyzer.RiskLevel.HIGH, scam.riskLevel)

        val family = PhishingAnalyzer.analyzeMessage(
            senderIsKnownContact = true,
            messageText = "Hola abuela, paso por ti a las 4 de la tarde con pan dulce."
        )
        assertEquals(PhishingAnalyzer.RiskLevel.LOW, family.riskLevel)
    }

    @Test
    fun safeWebScannerBlocksMaliciousDownloadsAndRawIps() {
        assertFalse(SafeWebScanner.inspectUrl("https://sitio-falso.xyz/premio").allowed)
        assertFalse(SafeWebScanner.inspectUrl("https://example.com/virus.apk").allowed)
        assertFalse(SafeWebScanner.inspectUrl("http://198.51.100.12/login").allowed)
        assertFalse(SafeWebScanner.inspectUrl("javascript:alert(1)").allowed)
        assertTrue(SafeWebScanner.inspectUrl("https://www.google.com/search?q=receta+sopa").allowed)
        assertTrue(SafeWebScanner.isAdRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(SafeWebScanner.isAdRequest("https://googleads.g.doubleclick.net/pagead/ads"))
        assertFalse(SafeWebScanner.isAdRequest("https://www.google.com/search?q=clima"))
    }

    @Test
    fun voiceCommandProcessorParsesDailySeniorPhrases() {
        assertTrue(VoiceCommandProcessor.parse("Malli pon altavoz no escucho") is VoiceCommandProcessor.CommandAction.SpeakerAndMaxVolume)
        assertTrue(VoiceCommandProcessor.parse("Malli toma una foto") is VoiceCommandProcessor.CommandAction.OpenCamera)
        assertTrue(VoiceCommandProcessor.parse("Malli conecta mi bocina") is VoiceCommandProcessor.CommandAction.OpenSpeakerConnect)
        assertTrue(VoiceCommandProcessor.parse("Malli conéctame al wifi") is VoiceCommandProcessor.CommandAction.OpenWifiConnect)

        val calc = VoiceCommandProcessor.parse("Malli cuánto es 45 más 38")
        assertTrue(calc is VoiceCommandProcessor.CommandAction.CalculatorResult)
        assertEquals(83L, (calc as VoiceCommandProcessor.CommandAction.CalculatorResult).result)

        val timer = VoiceCommandProcessor.parse("Malli avísame en 20 minutos por la estufa")
        assertTrue(timer is VoiceCommandProcessor.CommandAction.StartKitchenTimer)
        assertEquals(20, (timer as VoiceCommandProcessor.CommandAction.StartKitchenTimer).minutes)
    }

    @Test
    fun clinicalRecordLocalSealDetectsTampering() {
        val original = ClinicalRecord.sealed(
            ClinicalRecord(
                recordUuid = "rec-test-001",
                validatedBy = DoctorValidation("Dra. Ana Ruiz", "MED-999", "2026-01-01T08:00:00Z"),
                medicalProfile = MedicalProfile("O+", listOf("Hipertensión"), listOf("Penicilina"), listOf("Bajo en sodio")),
                medications = listOf(
                    MedicationItem("m1", "Losartán", "50 mg", listOf("08:00", "20:00"), "Con comida", true)
                )
            )
        )
        assertTrue(ClinicalRecord.verifyLocalSeal(original))
        assertTrue(ClinicalRecord.isValidTime24h("08:00"))
        assertFalse(ClinicalRecord.isValidTime24h("25:99"))

        // Alterar la dosis invalida el sello SHA-256
        val tampered = original.copy(
            medications = listOf(original.medications.first().copy(dose = "500 mg"))
        )
        assertFalse(ClinicalRecord.verifyLocalSeal(tampered))
    }

    @Test
    fun qrCodeEncoderGeneratesValidMatrix() {
        val qr = QrCodeEncoder.encode("https://github.com/releases/latest/download/malli-launcher.apk")
        assertTrue(qr.size >= 29)
        // Verificar esquina superior izquierda del patrón buscador (finder 7x7)
        assertTrue(qr.modules[0][0])
        assertTrue(qr.modules[0][6])
        assertTrue(qr.modules[6][0])
        assertTrue(qr.modules[3][3])

        val recetaQr = QrCodeEncoder.encode("https://jaredr0.github.io/malli-launcher/receta/?d=Dr+Perez&s=O%2B&m=Med+08%3A00")
        assertTrue(recetaQr.size >= 29)
    }

    @Test
    fun builtInRingtonesGenerateThreeDistinctAudibleMelodies() {
        assertEquals(3, MalliRingtonePlayer.RINGTONE_OPTIONS.size)
        val hashes = MalliRingtonePlayer.RINGTONE_OPTIONS.map { opt ->
            val pcm = MalliRingtonePlayer.generatePcmSamples(opt.id)
            assertTrue("El timbre ${opt.id} debe tener audio suficiente", pcm.size > 20_000)
            val maxAmp = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("El timbre ${opt.id} no debe ser silencioso", maxAmp > 5_000)
            pcm.contentHashCode()
        }.toSet()
        assertEquals("Los 3 timbres deben sonar diferente", 3, hashes.size)

        // También verificar tono dedicado de pastillas / alarmas / recordatorios
        val alertPcm = MalliRingtonePlayer.generatePcmSamples(MalliRingtonePlayer.TONE_ALERT_CHIME)
        assertTrue(alertPcm.size > 20_000)
        assertTrue(alertPcm.maxOf { kotlin.math.abs(it.toInt()) } > 5_000)
    }

    @Test
    fun phoneLiftDetectorDistinguishesRestingTableFromPickup() {
        // Teléfono quieto sobre la mesa (gravedad en Z ~ 9.81)
        assertFalse(PhoneLiftDetector.isLiftMotion(0f, 0f, 9.81f, 0.1f, -0.1f, 9.80f))
        // Teléfono levantado/inclinado hacia la cara (~45 grados)
        assertTrue(PhoneLiftDetector.isLiftMotion(0f, 0f, 9.81f, 0f, 6.9f, 6.9f))
        // Impulso vertical al levantarlo de la mesa
        assertTrue(PhoneLiftDetector.isLiftMotion(0f, 0f, 9.81f, 0f, 0f, 12.2f))
    }

    @Test
    fun voiceCommandProcessorParsesAlarmsRemindersAndStopwatch() {
        val alarm = VoiceCommandProcessor.parse("Malli pon una alarma a las 7:30 de la noche para cenar")
        assertTrue(alarm is VoiceCommandProcessor.CommandAction.SetAlarm)
        val a = alarm as VoiceCommandProcessor.CommandAction.SetAlarm
        assertEquals(19, a.hour24)
        assertEquals(30, a.minute)

        val rem = VoiceCommandProcessor.parse("Malli recuérdame en 25 minutos apagar el horno")
        assertTrue(rem is VoiceCommandProcessor.CommandAction.AddReminder)
        assertEquals(25, (rem as VoiceCommandProcessor.CommandAction.AddReminder).minutesFromNow)

        assertTrue(VoiceCommandProcessor.parse("Malli abre el cronómetro") is VoiceCommandProcessor.CommandAction.OpenStopwatch)

        val ytBig = VoiceCommandProcessor.parse("Malli agranda la imagen")
        assertTrue(ytBig is VoiceCommandProcessor.CommandAction.ToggleYouTubeFullscreen)
        assertTrue((ytBig as VoiceCommandProcessor.CommandAction.ToggleYouTubeFullscreen).expand)

        val ytSmall = VoiceCommandProcessor.parse("Malli sal de pantalla completa")
        assertTrue(ytSmall is VoiceCommandProcessor.CommandAction.ToggleYouTubeFullscreen)
        assertFalse((ytSmall as VoiceCommandProcessor.CommandAction.ToggleYouTubeFullscreen).expand)
    }

    @Test
    fun caregiverLocationResponderValidatesSmsProtocol() {
        assertEquals("842915", CaregiverLocationResponder.parseRequestCode("MALLI_LOC 842915"))
        assertEquals(null, CaregiverLocationResponder.parseRequestCode("Hola mamá cómo estás"))

        assertTrue(
            CaregiverLocationResponder.isAuthorizedRequest(
                providedCode = "842915",
                expectedCode = "842915",
                senderPhone = "+502 5544-3322",
                authorizedPhone = "55443322"
            )
        )
        assertFalse(
            CaregiverLocationResponder.isAuthorizedRequest(
                providedCode = "842915",
                expectedCode = "842915",
                senderPhone = "+502 9999-1111",
                authorizedPhone = "55443322"
            )
        )

        val reply = CaregiverLocationResponder.formatLocationReply("842915", 14.634915, -90.506882, 12, 78, "14:25")
        assertTrue(reply.startsWith("MALLI_POS 842915 14.634915,-90.506882 12m 78% 14:25"))
        assertTrue(reply.contains("https://maps.google.com/?q=14.634915,-90.506882"))
    }

    @Test
    fun silentStandbyWakeWordVadDistinguishesRoomNoiseFromSpeech() {
        val quietRoom = ShortArray(480) { 120 }
        val quietRms = MalliWakeWordController.computeRms(quietRoom, quietRoom.size)
        assertFalse(MalliWakeWordController.isVoiceOnset(quietRms, ambientNoiseRms = 350.0))

        val spokenVoice = ShortArray(480) { if (it % 2 == 0) 2400 else -2400 }
        val voiceRms = MalliWakeWordController.computeRms(spokenVoice, spokenVoice.size)
        assertTrue(MalliWakeWordController.isVoiceOnset(voiceRms, ambientNoiseRms = 350.0))

        assertTrue(MalliWakeWordController.containsWakeWord("Malli sube el brillo"))
        assertTrue(MalliWakeWordController.containsWakeWord("oye mali llama a casa"))
        assertFalse(MalliWakeWordController.containsWakeWord("pásame el pan por favor"))

        assertTrue(MalliGuardianAccessibilityService.isReadySkipAdLabel("Omitir"))
        assertTrue(MalliGuardianAccessibilityService.isReadySkipAdLabel("Saltar anuncio"))
        assertTrue(MalliGuardianAccessibilityService.isReadySkipAdLabel("Skip"))
        assertFalse(MalliGuardianAccessibilityService.isReadySkipAdLabel("Omitir en 4"))
        assertFalse(MalliGuardianAccessibilityService.isReadySkipAdLabel("Saltar anuncio en 3 s"))

        assertTrue(YouTubeAdBlocker.isYouTubeAdRequest("https://www.youtube.com/pagead/interaction/?ai=123"))
        assertTrue(YouTubeAdBlocker.isYouTubeAdRequest("https://googleads.g.doubleclick.net/pagead/ads"))
        assertFalse(YouTubeAdBlocker.isYouTubeAdRequest("https://rr1---sn-abc.googlevideo.com/videoplayback?id=1"))
        assertFalse(YouTubeAdBlocker.isYouTubeAdRequest("https://i.ytimg.com/vi/abc/hqdefault.jpg"))

        val enc = FreeCloudLocatorSync.encryptForCode("842915", "MALLI_POS 842915 14.634915,-90.506882 12m 78% 14:25")
        assertTrue(enc.startsWith("ENC1:"))
        assertEquals("MALLI_POS 842915 14.634915,-90.506882 12m 78% 14:25", FreeCloudLocatorSync.decryptForCode("842915", enc))
        assertEquals(null, FreeCloudLocatorSync.decryptForCode("999999", enc))
    }

    @Test
    fun localPhoneStripperAndExpandedVoiceCommandsWorkAccurately() {
        // Quitar prefijo +502 / 502 del número propio
        assertEquals("5544 3322", EncryptedVaultRepository.stripCountryCodeForDisplay("+502 5544-3322"))
        assertEquals("5544 3322", EncryptedVaultRepository.stripCountryCodeForDisplay("50255443322"))
        assertEquals("5544 3322", EncryptedVaultRepository.stripCountryCodeForDisplay("55443322"))

        // Abrir WhatsApp normal y con altavoz
        val wa = VoiceCommandProcessor.parse("Malli abre WhatsApp")
        assertTrue(wa is VoiceCommandProcessor.CommandAction.OpenApp)
        assertEquals("whatsapp", (wa as VoiceCommandProcessor.CommandAction.OpenApp).appQuery)
        assertFalse(wa.withSpeaker)

        val waSpk = VoiceCommandProcessor.parse("Malli pon en altavoz WhatsApp")
        assertTrue(waSpk is VoiceCommandProcessor.CommandAction.OpenApp)
        assertEquals("whatsapp", (waSpk as VoiceCommandProcessor.CommandAction.OpenApp).appQuery)
        assertTrue(waSpk.withSpeaker)

        // WhatsApp buscando persona
        val waPerson = VoiceCommandProcessor.parse("Malli quiero hablar con María en WhatsApp")
        assertTrue(waPerson is VoiceCommandProcessor.CommandAction.WhatsAppContact)
        assertEquals("maria", (waPerson as VoiceCommandProcessor.CommandAction.WhatsAppContact).queryName)

        // Música directa en YouTube
        val yt = VoiceCommandProcessor.parse("Malli quiero música de Vicente Fernández")
        assertTrue(yt is VoiceCommandProcessor.CommandAction.SearchYouTube)
        assertEquals("vicente fernandez", (yt as VoiceCommandProcessor.CommandAction.SearchYouTube).query)

        // Abrir cualquier otra app y hora
        val fb = VoiceCommandProcessor.parse("Malli abre Facebook")
        assertTrue(fb is VoiceCommandProcessor.CommandAction.OpenApp)
        assertEquals("facebook", (fb as VoiceCommandProcessor.CommandAction.OpenApp).appQuery)
        assertTrue(VoiceCommandProcessor.parse("Malli qué hora es") is VoiceCommandProcessor.CommandAction.ReadTimeAndDate)
    }
}
