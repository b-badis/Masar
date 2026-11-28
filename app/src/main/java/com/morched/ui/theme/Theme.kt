package com.morched.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palette tirée de l'icône Morched.
val MorchedNavy = Color(0xFF122140)
val MorchedTeal = Color(0xFF057277)
val MorchedOrange = Color(0xFFE06A43)
val MorchedGold = Color(0xFFC89A45)

private val DarkColors = darkColorScheme(
    primary = MorchedOrange,
    onPrimary = Color.White,
    secondary = MorchedTeal,
    onSecondary = Color.White,
    tertiary = MorchedGold,
    background = MorchedNavy,
    onBackground = Color.White,
    surface = Color(0xFF1B2D52),
    onSurface = Color.White,
)

private val LightColors = lightColorScheme(
    primary = MorchedOrange,
    onPrimary = Color.White,
    secondary = MorchedTeal,
    onSecondary = Color.White,
    tertiary = MorchedGold,
    background = Color(0xFFF7F7FA),
    onBackground = MorchedNavy,
    surface = Color.White,
    onSurface = MorchedNavy,
)

@Composable
fun MorchedTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
