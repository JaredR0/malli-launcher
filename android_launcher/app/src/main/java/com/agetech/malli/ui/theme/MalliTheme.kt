package com.agetech.malli.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Paleta institucional seria y de alta confianza (WCAG AAA) — MALLI 1.0.
 * Cero arcoíris saturados: fondo porcelana, tarjetas blancas con bordes finos,
 * Azul Marino Pizarra (#1B365D), Verde Bosque (#1D6352) y Carmesí (#9E2226) solo para emergencias.
 */
object MalliColors {
    val ScreenBg = Color(0xFFF5F7FA)
    val CardBg = Color(0xFFFFFFFF)
    val Ink = Color(0xFF102033)
    val InkMuted = Color(0xFF46586E)
    val Border = Color(0xFFD5DFEA)

    val Navy = Color(0xFF1B365D)
    val NavyDark = Color(0xFF132846)
    val Teal = Color(0xFF1D6352)
    val Crimson = Color(0xFF9E2226)

    val SafeBg = Color(0xFFEBF6F1)
    val SafeInk = Color(0xFF134D3B)
    val SafeBorder = Color(0xFF8BC7AE)

    val WarnBg = Color(0xFFFBF4E4)
    val WarnInk = Color(0xFF6E420B)
    val WarnBorder = Color(0xFFD9A74A)

    val DangerBg = Color(0xFFFDF0F0)
    val DangerInk = Color(0xFF7F1D1D)
    val DangerBorder = Color(0xFFD96B6E)

    val HabitBg = Color(0xFFF7F4EB)
    val HabitInk = Color(0xFF3D2E0D)
    val HabitBorder = Color(0xFFC9A653)

    // Medallones suaves de íconos
    val BadgeCallsBg = Color(0xFFE7F4EF);  val BadgeCallsFg = Color(0xFF175C48)
    val BadgeWaBg = Color(0xFFE8F6EE);     val BadgeWaFg = Color(0xFF157A46)
    val BadgeMsgrBg = Color(0xFFEAF2FC);   val BadgeMsgrFg = Color(0xFF1A5BB5)
    val BadgeYtBg = Color(0xFFFCECEC);     val BadgeYtFg = Color(0xFFA61C1C)
    val BadgeSmsBg = Color(0xFFF0EEF9);    val BadgeSmsFg = Color(0xFF4B388C)
    val BadgeDocBg = Color(0xFFE6F4F5);    val BadgeDocFg = Color(0xFF0F626E)
    val BadgeGoogleBg = Color(0xFFEBF1FC); val BadgeGoogleFg = Color(0xFF224DA3)
    val BadgeCalBg = Color(0xFFE8F4F2);    val BadgeCalFg = Color(0xFF14665C)
    val BadgePassBg = Color(0xFFF2EEFB);   val BadgePassFg = Color(0xFF5B3299)
    val BadgeAppsBg = Color(0xFFFBF2E6);   val BadgeAppsFg = Color(0xFF9C5211)
    val BadgeMagBg = Color(0xFFEDF1F7);    val BadgeMagFg = Color(0xFF1B365D)
    val BadgeLocBg = Color(0xFFE8F5EC);    val BadgeLocFg = Color(0xFF1D6B3C)
    val BadgePhotoBg = Color(0xFFFAEEF3);  val BadgePhotoFg = Color(0xFF9C2B59)
    val BadgeCamBg = Color(0xFFE6F2FA);    val BadgeCamFg = Color(0xFF155282)
    val BadgeSpkBg = Color(0xFFEBF5F0);    val BadgeSpkFg = Color(0xFF1B6349)
}

@Composable
fun MalliTheme(
    themeMode: String = "default",
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        "night" -> darkColorScheme(
            primary = Color(0xFF60A5FA),
            secondary = Color(0xFF34D399),
            background = Color(0xFF111827),
            surface = Color(0xFF1C2433),
            onBackground = Color(0xFFF3F6FA),
            onSurface = Color(0xFFF3F6FA)
        )
        "high-contrast" -> lightColorScheme(
            primary = Color.Black,
            secondary = Color(0xFF0B4F3A),
            background = Color.White,
            surface = Color.White,
            onBackground = Color.Black,
            onSurface = Color.Black
        )
        else -> lightColorScheme(
            primary = MalliColors.Navy,
            secondary = MalliColors.Teal,
            background = MalliColors.ScreenBg,
            surface = MalliColors.CardBg,
            onBackground = MalliColors.Ink,
            onSurface = MalliColors.Ink
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}

/** Barra superior estándar en todas las sub-pantallas: Volver al Inicio + Ayuda hablada. */
@Composable
fun MalliSubScreenHeader(
    title: String,
    fontBump: Float = 1f,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, MalliColors.Navy),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                Text(
                    "← Volver al Inicio",
                    fontSize = (17f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
            }
            FilledTonalButton(
                onClick = onHelp,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(54.dp)
            ) {
                Text(
                    "❓ Ayuda",
                    fontSize = (15f * fontBump).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MalliColors.Navy
                )
            }
        }
        Text(
            text = title,
            fontSize = (22f * fontBump).sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
