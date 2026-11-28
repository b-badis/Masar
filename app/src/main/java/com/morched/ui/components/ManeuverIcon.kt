package com.morched.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morched.data.routing.ManeuverType

/** Flèche de manœuvre dessinée (une seule forme orientée : pas d'images à embarquer). */
@Composable
fun ManeuverIcon(type: ManeuverType, modifier: Modifier = Modifier, size: Dp = 56.dp, color: Color = Color.White) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = this.size.minDimension * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val w = this.size.width
            val h = this.size.height
            when (type) {
                ManeuverType.ROUNDABOUT -> {
                    drawCircle(color = color, radius = w * 0.22f, center = Offset(w / 2, h * 0.42f), style = stroke)
                    drawLine(color, Offset(w / 2, h * 0.64f), Offset(w / 2, h * 0.92f), stroke.width, StrokeCap.Round)
                }
                ManeuverType.DESTINATION -> {
                    drawCircle(color = color, radius = w * 0.24f, center = Offset(w / 2, h * 0.4f), style = stroke)
                    drawLine(color, Offset(w / 2, h * 0.64f), Offset(w / 2, h * 0.92f), stroke.width, StrokeCap.Round)
                }
                ManeuverType.UTURN -> {
                    val path = Path().apply {
                        moveTo(w * 0.65f, h * 0.9f)
                        lineTo(w * 0.65f, h * 0.4f)
                        cubicTo(w * 0.65f, h * 0.1f, w * 0.3f, h * 0.1f, w * 0.3f, h * 0.4f)
                        lineTo(w * 0.3f, h * 0.7f)
                        moveTo(w * 0.15f, h * 0.55f)
                        lineTo(w * 0.3f, h * 0.72f)
                        lineTo(w * 0.45f, h * 0.55f)
                    }
                    drawPath(path, color, style = stroke)
                }
                else -> rotate(degrees = angleOf(type)) {
                    val path = Path().apply {
                        moveTo(w / 2, h * 0.9f)
                        lineTo(w / 2, h * 0.15f)
                        moveTo(w * 0.25f, h * 0.38f)
                        lineTo(w / 2, h * 0.12f)
                        lineTo(w * 0.75f, h * 0.38f)
                    }
                    drawPath(path, color, style = stroke)
                }
            }
        }
    }
}

@Suppress("MagicNumber") // Table d'angles des flèches.
private fun angleOf(type: ManeuverType): Float = when (type) {
    ManeuverType.SLIGHT_RIGHT, ManeuverType.EXIT_RIGHT -> 40f
    ManeuverType.RIGHT -> 90f
    ManeuverType.SHARP_RIGHT -> 135f
    ManeuverType.SHARP_LEFT -> -135f
    ManeuverType.LEFT -> -90f
    ManeuverType.SLIGHT_LEFT, ManeuverType.EXIT_LEFT -> -40f
    else -> 0f
}

/** Numéro de sortie affiché sous l'icône du rond-point. */
@Composable
fun RoundaboutExitBadge(exit: Int, modifier: Modifier = Modifier) {
    Text(
        text = exit.toString(),
        color = Color.White,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier,
    )
}
