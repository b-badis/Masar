package com.masar.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.RampLeft
import androidx.compose.material.icons.rounded.RampRight
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.masar.data.routing.ManeuverType

/** Pictogrammes de navigation standard (Material) : reconnus immédiatement, nets à toutes les tailles. */
@Suppress("CyclomaticComplexMethod") // Simple table : une icône par type de manœuvre.
fun ManeuverType.icon(): ImageVector = when (this) {
    ManeuverType.DEPART -> Icons.Rounded.Navigation
    ManeuverType.STRAIGHT -> Icons.Rounded.Straight
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    ManeuverType.UTURN -> Icons.Rounded.UTurnLeft
    ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    ManeuverType.LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.EXIT_RIGHT -> Icons.Rounded.RampRight
    ManeuverType.EXIT_LEFT -> Icons.Rounded.RampLeft
    ManeuverType.MERGE -> Icons.Rounded.Merge
    ManeuverType.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    ManeuverType.FERRY -> Icons.Rounded.DirectionsBoat
    ManeuverType.DESTINATION -> Icons.Rounded.SportsScore
}

@Composable
fun ManeuverIcon(type: ManeuverType, modifier: Modifier = Modifier, size: Dp = 56.dp, color: Color = Color.White) {
    // Direction physique : la flèche « droite » reste à droite, même en arabe (pas de miroir RTL).
    Icon(type.icon(), contentDescription = null, tint = color, modifier = modifier.size(size))
}
