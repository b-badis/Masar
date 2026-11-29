package com.masar.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.masar.ui.theme.DarkColors
import com.masar.ui.theme.LightColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Accessibilité : contraste du texte sur son fond au moins 7:1 (WCAG AAA), en clair et en sombre. */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb).toDouble() / minOf(la, lb)
    }

    private fun pairs(c: ColorScheme) = mapOf(
        "primary" to (c.primary to c.onPrimary),
        "secondary" to (c.secondary to c.onSecondary),
        "secondaryContainer" to (c.secondaryContainer to c.onSecondaryContainer),
        "tertiaryContainer" to (c.tertiaryContainer to c.onTertiaryContainer),
        "surface" to (c.surface to c.onSurface),
        "surfaceVariant" to (c.surfaceVariant to c.onSurfaceVariant),
        "background" to (c.background to c.onBackground),
        "error" to (c.error to c.onError),
        "errorContainer" to (c.errorContainer to c.onErrorContainer),
        "primaryOnSurface" to (c.surface to c.primary),
        "errorOnSurface" to (c.surface to c.error),
        "secondaryOnSurface" to (c.surface to c.secondary),
        "surfaceVariantOnSurface" to (c.surface to c.onSurfaceVariant),
        "inverse" to (c.inverseSurface to c.inverseOnSurface),
    )

    @Test
    fun `text colors meet WCAG AAA in light and dark themes`() {
        val failures = listOf("clair" to LightColors, "sombre" to DarkColors).flatMap { (theme, scheme) ->
            pairs(scheme).mapNotNull { (name, pair) ->
                val r = ratio(pair.first, pair.second)
                if (r < AAA) "$theme/$name : %.2f".format(r) else null
            }
        }
        assertTrue("Contrastes insuffisants : $failures", failures.isEmpty())
    }

    private companion object {
        const val AAA = 7.0
    }
}
