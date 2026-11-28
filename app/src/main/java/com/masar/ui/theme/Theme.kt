package com.masar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palette tirée de l'icône Masar.
val MasarNavy = Color(0xFF122140)
val MasarTeal = Color(0xFF057277)
val MasarOrange = Color(0xFFE06A43)
val MasarGold = Color(0xFFC89A45)

private val DarkColors = darkColorScheme(
    primary = MasarOrange,
    onPrimary = Color.White,
    secondary = MasarTeal,
    onSecondary = Color.White,
    tertiary = MasarGold,
    background = MasarNavy,
    onBackground = Color.White,
    surface = Color(0xFF1B2D52),
    onSurface = Color.White,
)

private val LightColors = lightColorScheme(
    primary = MasarOrange,
    onPrimary = Color.White,
    secondary = MasarTeal,
    onSecondary = Color.White,
    tertiary = MasarGold,
    background = Color(0xFFF7F7FA),
    onBackground = MasarNavy,
    surface = Color.White,
    onSurface = MasarNavy,
)

@Composable
fun MasarTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
