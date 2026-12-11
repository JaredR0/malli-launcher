package com.agetech.malli.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sistema visual de alta confianza (inspirado en referencias LazyWeb: Capital One, Amex, NYT Hub, me+).
 * - Superficies blancas limpias con bordes hairline suaves (#E2E8F0) sobre fondo cálido #F6F8FB.
 * - Paleta institucional sobria (Azul Confianza #0F294A + Verde Salud #0E7460) con contraste WCAG AAA.
 * - Tipografía sans-serif limpia con jerarquía clara y normalización responsiva de escala de fuente.
 */
object MalliColors {
    val ScreenBg = Color(0xFFF6F8FB)
    val CardBg = Color(0xFFFFFFFF)
    val Ink = Color(0xFF0F172A)
    val InkMuted = Color(0xFF475569)
    val Border = Color(0xFFE2E8F0)

    val Navy = Color(0xFF0F294A)
    val NavyDark = Color(0xFF091B33)
    val Teal = Color(0xFF0E7460)
    val Crimson = Color(0xFFB4232A)

    val SafeBg = Color(0xFFECFDF5)
    val SafeInk = Color(0xFF065F46)
    val SafeBorder = Color(0xFFA7F3D0)

    val WarnBg = Color(0xFFFFFBEB)
    val WarnInk = Color(0xFF92400E)
    val WarnBorder = Color(0xFFFDE68A)

    val DangerBg = Color(0xFFFEF2F2)
    val DangerInk = Color(0xFF991B1B)
    val DangerBorder = Color(0xFFFECACA)

    val HabitBg = Color(0xFFF0F9FF)
    val HabitInk = Color(0xFF0C4A6E)
    val HabitBorder = Color(0xFFBAE6FD)

    // Medallones tonales suaves y coherentes para módulos propios de MALLI
    val BadgeCallsBg = Color(0xFFE6F7F0);  val BadgeCallsFg = Color(0xFF0E7460)
    val BadgeWaBg = Color(0xFFE7F8EE);     val BadgeWaFg = Color(0xFF15803D)
    val BadgeMsgrBg = Color(0xFFEAF2FF);   val BadgeMsgrFg = Color(0xFF1D4ED8)
    val BadgeYtBg = Color(0xFFFEECEC);     val BadgeYtFg = Color(0xFFDC2626)
    val BadgeSmsBg = Color(0xFFEEF2FF);    val BadgeSmsFg = Color(0xFF4338CA)
    val BadgeDocBg = Color(0xFFE6F6F8);    val BadgeDocFg = Color(0xFF0E7490)
    val BadgeGoogleBg = Color(0xFFEBF2FF); val BadgeGoogleFg = Color(0xFF2563EB)
    val BadgeCalBg = Color(0xFFE8F6F4);    val BadgeCalFg = Color(0xFF0F766E)
    val BadgePassBg = Color(0xFFF3EEFF);   val BadgePassFg = Color(0xFF6D28D9)
    val BadgeAppsBg = Color(0xFFFFF3E6);   val BadgeAppsFg = Color(0xFFC2410C)
    val BadgeMagBg = Color(0xFFECF1F8);    val BadgeMagFg = Color(0xFF0F294A)
    val BadgeLocBg = Color(0xFFE7F7ED);    val BadgeLocFg = Color(0xFF15803D)
    val BadgePhotoBg = Color(0xFFFCEEF5);  val BadgePhotoFg = Color(0xFFBE185D)
    val BadgeCamBg = Color(0xFFE8F3FC);    val BadgeCamFg = Color(0xFF0369A1)
    val BadgeSpkBg = Color(0xFFEAF6F2);    val BadgeSpkFg = Color(0xFF0F766E)
}

private val MalliTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    )
)

@Composable
fun MalliTheme(
    themeMode: String = "default",
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        "night" -> darkColorScheme(
            primary = Color(0xFF60A5FA),
            secondary = Color(0xFF34D399),
            background = Color(0xFF0B1220),
            surface = Color(0xFF152033),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF8FAFC)
        )
        "high-contrast" -> lightColorScheme(
            primary = Color.Black,
            secondary = Color(0xFF064E3B),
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

    val currentDensity = LocalDensity.current
    val normalizedDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale.coerceIn(1.0f, 1.15f)
    )

    CompositionLocalProvider(LocalDensity provides normalizedDensity) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MalliTypography,
            content = content
        )
    }
}

/** Barra superior profesional en sub-pantallas con íconos vectoriales redondeados (sin emojis). */
@Composable
fun MalliSubScreenHeader(
    title: String,
    fontBump: Float = 1f,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, MalliColors.Border),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = MalliColors.Navy,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Inicio",
                    fontSize = (15.5f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
            FilledTonalButton(
                onClick = onHelp,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFEAF1F8)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = MalliColors.Navy,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    "Ayuda",
                    fontSize = (14.5f * fontBump).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
        Text(
            text = title,
            fontSize = (21f * fontBump).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (26f * fontBump).sp,
            letterSpacing = (-0.25).sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
