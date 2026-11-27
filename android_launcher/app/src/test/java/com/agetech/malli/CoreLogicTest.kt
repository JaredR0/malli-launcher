package com.agetech.malli

import com.agetech.malli.data.ClinicalRecord
import com.agetech.malli.data.DoctorValidation
import com.agetech.malli.data.MedicalProfile
import com.agetech.malli.data.MedicationItem
import com.agetech.malli.data.QrCodeEncoder
import com.agetech.malli.security.PhishingAnalyzer
import com.agetech.malli.security.SafeWebScanner
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.system.VoiceCommandProcessor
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
    }
}
