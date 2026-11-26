package com.agetech.malli.security

import java.text.Normalizer

/**
 * Motor Heurístico Local Anti-Smishing y Anti-Phishing (100% offline, < 10 ms).
 * Normaliza tildes (NFD), detecta enlaces con o sin http/www, direcciones IP,
 * robo de código de 6 dígitos de WhatsApp y suplantación de familiares.
 */
object PhishingAnalyzer {

    enum class RiskLevel { LOW, MEDIUM, HIGH }

    data class AnalysisResult(
        val riskLevel: RiskLevel,
        val reasons: List<String>,
        val seniorFriendlyWarning: String
    )

    private data class PatternRule(val keyword: String, val points: Int, val reason: String)

    private val scamRules = listOf(
        PatternRule("cuenta bancaria fue bloqueada", 3, "urgencia bancaria falsa"),
        PatternRule("cuenta bloqueada", 3, "urgencia bancaria falsa"),
        PatternRule("cuenta suspendida", 3, "urgencia falsa"),
        PatternRule("ultimo aviso", 2, "presión de urgencia"),
        PatternRule("aviso urgente", 2, "presión de urgencia"),
        PatternRule("verifica tu cuenta", 3, "pide verificar cuenta por enlace"),
        PatternRule("ganaste un premio", 3, "premio falso"),
        PatternRule("reclama tu premio", 3, "premio falso"),
        PatternRule("tu telefono tiene virus", 3, "falso aviso de virus"),
        PatternRule("codigo de 6 digitos", 4, "pide un código secreto de 6 dígitos"),
        PatternRule("envie un codigo por error", 4, "intento de robo de WhatsApp"),
        PatternRule("te mande un codigo por error", 4, "intento de robo de WhatsApp"),
        PatternRule("pasame el codigo", 3, "pide tu código privado"),
        PatternRule("clave dinamica", 3, "pide tu clave bancaria"),
        PatternRule("cambie de numero", 2, "posible suplantación de familiar"),
        PatternRule("necesito dinero urgente", 3, "solicitud urgente de dinero"),
        PatternRule("transferencia urgente", 3, "solicitud urgente de transferencia")
    )

    private val linkOrRiskyDomainRegex = Regex(
        """(?:https?://|www\.)\S+|\b[a-z0-9-]+\.(?:xyz|top|click|gq|tk|buzz|info|online|site)\b(?:/\S*)?|\b(?:bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|cutt\.ly)/\S+|\b\d{1,3}(?:\.\d{1,3}){3}(?:/\S*)?""",
        RegexOption.IGNORE_CASE
    )

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase().trim(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
    }

    fun analyzeMessage(senderIsKnownContact: Boolean, messageText: String): AnalysisResult {
        val norm = normalize(messageText)
        val reasons = mutableListOf<String>()
        var score = 0

        if (!senderIsKnownContact) {
            score += 1
            reasons.add("persona desconocida")
        }

        for (rule in scamRules) {
            if (norm.contains(rule.keyword)) {
                score += rule.points
                if (!reasons.contains(rule.reason)) reasons.add(rule.reason)
            }
        }

        if (linkOrRiskyDomainRegex.containsMatchIn(norm)) {
            score += 2
            reasons.add("enlace sospechoso")
        }

        val risk = when {
            score >= 4 -> RiskLevel.HIGH
            score >= 2 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val warning = when (risk) {
            RiskLevel.HIGH ->
                "¡Cuidado! Este mensaje parece un engaño. Nunca des códigos de 6 dígitos ni contraseñas, ni toques enlaces desconocidos."
            RiskLevel.MEDIUM ->
                "Este mensaje viene de alguien desconocido y parece sospechoso. Consúltalo primero con tu familia antes de responder."
            RiskLevel.LOW ->
                "No se detectaron señales de engaño en este mensaje."
        }

        return AnalysisResult(risk, reasons, warning)
    }
}
