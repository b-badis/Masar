package com.masar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette tirée de l'icône Masar.
val MasarNavy = Color(0xFF122140)
val MasarNavyLight = Color(0xFF1E3260)
val MasarTeal = Color(0xFF057277)
val MasarOrange = Color(0xFFE06A43)
val MasarOrangeAccessible = Color(0xFF8F3A1C)
val MasarGold = Color(0xFFC89A45)

/** Couleurs du guidage : bandeau de manœuvre, tracé, alertes. */
object GuidanceColors {
    val Banner = Color(0xFF0B6E73)
    val BannerNext = Color(0xFF085458)
    val Route = Color(0xFF2F80ED)
    val RouteCasing = Color(0xFF1B4F9C)
    val Alert = Color(0xFFD32F2F)
    val Positive = Color(0xFF1E8E3E)
}

internal val DarkColors = darkColorScheme(
    // Orange éclairci : texte foncé dessus à 9:1, et lisible sur le fond sombre à 7,8:1 (WCAG AAA).
    primary = Color(0xFFFF9E7A),
    onPrimary = Color(0xFF2A0E04),
    primaryContainer = Color(0xFF5A2A1A),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFF6FD0D4),
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF0B4F53),
    onSecondaryContainer = Color(0xFFB8F0F2),
    tertiary = MasarGold,
    tertiaryContainer = Color(0xFF4A3A10),
    onTertiaryContainer = Color(0xFFFFE9B8),
    background = Color(0xFF0D1830),
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF15233F),
    onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF22335A),
    onSurfaceVariant = Color(0xFFCBD3E6),
    outline = Color(0xFF55658A),
    error = Color(0xFFFF9C93),
    onError = Color(0xFF4A0E0A),
    errorContainer = Color(0xFF5C1310),
    onErrorContainer = Color(0xFFFFDAD6),
)

internal val LightColors = lightColorScheme(
    // Orange plus soutenu que la marque : texte blanc à 7,5:1 (WCAG AAA).
    primary = MasarOrangeAccessible,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3D8),
    onPrimaryContainer = Color(0xFF5A2A1A),
    secondary = Color(0xFF035A5E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F1F2),
    onSecondaryContainer = Color(0xFF00363A),
    tertiary = MasarGold,
    tertiaryContainer = Color(0xFFFFF0D6),
    onTertiaryContainer = Color(0xFF3D2A00),
    background = Color(0xFFF4F6FA),
    onBackground = MasarNavy,
    surface = Color.White,
    onSurface = MasarNavy,
    surfaceVariant = Color(0xFFEEF1F7),
    onSurfaceVariant = Color(0xFF3F4A66),
    outline = Color(0xFFD3D9E6),
    error = Color(0xFFA31B1B),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val MasarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val base = Typography()
private val MasarTypography = base.copy(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** Grands chiffres du guidage (distance à la manœuvre, vitesse) : lisibles d'un coup d'œil. */
val GuidanceDistanceStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 44.sp)
val GuidanceStreetStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)

@Composable
fun MasarTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = MasarShapes,
        typography = MasarTypography,
        content = content,
    )
}
