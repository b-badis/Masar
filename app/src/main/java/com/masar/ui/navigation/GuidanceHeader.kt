package com.masar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.routing.Lane
import com.masar.data.routing.LaneDirection
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.ui.components.ManeuverIcon
import com.masar.ui.theme.GuidanceColors
import com.masar.ui.theme.GuidanceDistanceCompactStyle
import com.masar.ui.theme.GuidanceDistanceStyle
import com.masar.ui.theme.GuidanceStreetStyle

/** Distance à partir de laquelle la jauge d'approche se remplit. */
private const val APPROACH_METERS = 400.0

/** Les voies ne s'affichent qu'à l'approche de la manœuvre (au-delà, elles distraient). */
private const val LANES_VISIBLE_METERS = 1_500.0

/**
 * En-tête du guidage, inspiré des GPS les plus lisibles :
 * 1. le pictogramme et la distance en très grand ;
 * 2. l'action en clair (« Tournez à droite », « Au rond-point, 2e sortie ») puis la rue ;
 * 3. une jauge qui se remplit dans les 400 derniers mètres ;
 * 4. les voies à prendre (flèches blanches = voies conseillées) ;
 * 5. « Puis » : la manœuvre qui suit de près.
 */
@Composable
fun GuidanceHeader(
    maneuver: Maneuver?,
    distanceMeters: Double?,
    distanceText: String?,
    lanes: List<Lane>?,
    thenManeuver: Maneuver?,
    isRerouting: Boolean,
    isEstimated: Boolean,
    modifier: Modifier = Modifier,
    /** Estimation douteuse (le gyroscope montre une autre branche possible). */
    isUncertain: Boolean = false,
    /** Trajet simulé (outils de test) : on le rappelle pour ne pas le confondre avec un vrai guidage. */
    simulated: Boolean = false,
    beaconAssisted: Boolean = false,
    /** Paysage : bandeau plus compact, pour laisser la carte visible. */
    compact: Boolean = false,
) {
    val showLanes = lanes != null &&
        lanes.size >= 2 &&
        lanes.any { !it.valid } &&
        (distanceMeters ?: Double.MAX_VALUE) <= LANES_VISIBLE_METERS
    Column(modifier = modifier) {
        Surface(
            color = GuidanceColors.Banner,
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp,
                bottomStart = if (showLanes || thenManeuver != null) 0.dp else 24.dp,
                bottomEnd = if (showLanes) 0.dp else 24.dp,
            ),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("maneuver_banner"),
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                ) {
                    if (maneuver != null) ManeuverBadge(maneuver, if (compact) COMPACT_ICON else FULL_ICON)
                    Column(modifier = Modifier.weight(1f)) {
                        when {
                            isRerouting -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                                Text(
                                    stringResource(R.string.navigation_rerouting),
                                    color = Color.White,
                                    style = GuidanceStreetStyle,
                                )
                            }
                            distanceText != null -> Text(
                                distanceText,
                                color = Color.White,
                                style = if (compact) GuidanceDistanceCompactStyle else GuidanceDistanceStyle,
                            )
                        }
                        if (maneuver != null && !isRerouting) {
                            val street = maneuver.streetName
                            Text(
                                text = maneuverAction(maneuver),
                                color = Color.White.copy(alpha = if (street != null) 0.85f else 1f),
                                style = if (street !=
                                    null
                                ) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    GuidanceStreetStyle
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (street != null) {
                                Text(
                                    street,
                                    color = Color.White,
                                    style = if (compact) MaterialTheme.typography.titleLarge else GuidanceStreetStyle,
                                    maxLines = if (compact) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (simulated && !isEstimated) {
                            Text(
                                stringResource(R.string.navigation_simulated),
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        if (isEstimated) {
                            Text(
                                stringResource(
                                    if (isUncertain) {
                                        R.string.navigation_uncertain_position
                                    } else if (beaconAssisted) {
                                        R.string.navigation_beacon_position
                                    } else {
                                        R.string.navigation_estimated_position
                                    },
                                ),
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                if (maneuver?.hasSign == true &&
                    !isRerouting &&
                    (distanceMeters ?: Double.MAX_VALUE) <= SIGN_VISIBLE_METERS
                ) {
                    ExitSign(maneuver)
                }
                ApproachGauge(distanceMeters)
            }
        }
        if (showLanes) LaneStrip(checkNotNull(lanes), maneuver?.type)
        if (thenManeuver != null) ThenPill(thenManeuver)
    }
}

/** Panneau de sortie, comme sur l'autoroute : « Sortie 12 » puis les directions (« A 6 · Lyon · Mâcon »). */
@Composable
private fun ExitSign(maneuver: Maneuver) {
    Surface(
        color = SIGN_BLUE,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            maneuver.exitNumber?.let { number ->
                Surface(color = Color.White, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        stringResource(R.string.navigation_exit_number, number),
                        color = SIGN_BLUE,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (maneuver.exitToward.isNotEmpty()) {
                Text(
                    maneuver.exitToward.joinToString(" · "),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Bleu des panneaux d'autoroute français (texte blanc : contraste 7,6:1). */
private val SIGN_BLUE = Color(0xFF1E4F9C)
private const val SIGN_VISIBLE_METERS = 3_000.0
private val FULL_ICON = 76.dp
private val COMPACT_ICON = 56.dp

@Composable
private fun ManeuverBadge(maneuver: Maneuver, size: androidx.compose.ui.unit.Dp = FULL_ICON) {
    Box(contentAlignment = Alignment.Center) {
        ManeuverIcon(maneuver.type, size = size)
        maneuver.roundaboutExit?.let { exit ->
            Text(
                exit.toString(),
                color = GuidanceColors.Banner,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(Color.White, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }
}

/** Jauge d'approche : vide à 400 m, pleine au moment de la manœuvre. */
@Composable
private fun ApproachGauge(distanceMeters: Double?) {
    val distance = distanceMeters ?: return
    if (distance > APPROACH_METERS) return
    val fraction = (1 - distance / APPROACH_METERS).toFloat().coerceIn(0f, 1f)
    LinearProgressIndicator(
        progress = { fraction },
        color = Color.White,
        trackColor = Color.White.copy(alpha = 0.25f),
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp),
    )
}

/** Voies de gauche à droite : flèche blanche = voie conseillée, grisée = à éviter. */
@Composable
private fun LaneStrip(lanes: List<Lane>, maneuverType: ManeuverType?) {
    Surface(
        color = GuidanceColors.BannerNext,
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lanes"),
    ) {
        // Les voies restent dans leur ordre réel (gauche → droite), même quand l'écran est en arabe.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                lanes.forEach { lane ->
                    val direction = laneArrow(lane, maneuverType)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 40.dp, height = 44.dp)
                            .background(
                                if (lane.valid) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                RoundedCornerShape(10.dp),
                            ),
                    ) {
                        Icon(
                            direction.icon(),
                            contentDescription = null,
                            tint = if (lane.valid) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Flèche à dessiner : pour une voie conseillée, la direction qui correspond à la manœuvre. */
/** Flèche à montrer pour une voie : la direction de la manœuvre si la voie la permet. */
fun laneArrow(lane: Lane, maneuverType: ManeuverType?): LaneDirection {
    val preferred = when (maneuverType) {
        ManeuverType.RIGHT, ManeuverType.SHARP_RIGHT -> listOf(LaneDirection.RIGHT, LaneDirection.SHARP_RIGHT)
        ManeuverType.SLIGHT_RIGHT, ManeuverType.EXIT_RIGHT -> listOf(LaneDirection.SLIGHT_RIGHT, LaneDirection.RIGHT)
        ManeuverType.LEFT, ManeuverType.SHARP_LEFT -> listOf(LaneDirection.LEFT, LaneDirection.SHARP_LEFT)
        ManeuverType.SLIGHT_LEFT, ManeuverType.EXIT_LEFT -> listOf(LaneDirection.SLIGHT_LEFT, LaneDirection.LEFT)
        ManeuverType.UTURN -> listOf(LaneDirection.UTURN)
        else -> listOf(LaneDirection.STRAIGHT)
    }
    if (lane.valid) preferred.firstOrNull { it in lane.directions }?.let { return it }
    return lane.directions.firstOrNull() ?: LaneDirection.STRAIGHT
}

private fun LaneDirection.icon(): ImageVector = when (this) {
    LaneDirection.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    LaneDirection.LEFT -> Icons.Rounded.TurnLeft
    LaneDirection.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    LaneDirection.STRAIGHT -> Icons.Rounded.Straight
    LaneDirection.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    LaneDirection.RIGHT -> Icons.Rounded.TurnRight
    LaneDirection.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    LaneDirection.UTURN -> Icons.Rounded.UTurnLeft
}

/** « Puis ↱ » : la manœuvre qui suit de près la prochaine. */
@Composable
private fun ThenPill(maneuver: Maneuver) {
    Surface(
        color = GuidanceColors.BannerNext,
        shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
        shadowElevation = 6.dp,
        modifier = Modifier.padding(start = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(R.string.navigation_then),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
            ManeuverIcon(maneuver.type, size = 28.dp)
            Text(
                maneuverAction(maneuver),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** L'action en clair, courte et sans la rue (affichée à part). */
@Composable
fun maneuverAction(maneuver: Maneuver): String = when (maneuver.type) {
    ManeuverType.DEPART -> stringResource(R.string.maneuver_depart)
    ManeuverType.STRAIGHT -> stringResource(R.string.maneuver_straight)
    ManeuverType.SLIGHT_RIGHT -> stringResource(R.string.maneuver_slight_right)
    ManeuverType.RIGHT -> stringResource(R.string.maneuver_right)
    ManeuverType.SHARP_RIGHT -> stringResource(R.string.maneuver_sharp_right)
    ManeuverType.UTURN -> stringResource(R.string.maneuver_uturn)
    ManeuverType.SHARP_LEFT -> stringResource(R.string.maneuver_sharp_left)
    ManeuverType.LEFT -> stringResource(R.string.maneuver_left)
    ManeuverType.SLIGHT_LEFT -> stringResource(R.string.maneuver_slight_left)
    ManeuverType.EXIT_RIGHT -> stringResource(R.string.maneuver_exit_right)
    ManeuverType.EXIT_LEFT -> stringResource(R.string.maneuver_exit_left)
    ManeuverType.MERGE -> stringResource(R.string.maneuver_merge)
    ManeuverType.ROUNDABOUT ->
        maneuver.roundaboutExit
            ?.let { stringResource(R.string.maneuver_roundabout_exit, it) }
            ?: stringResource(R.string.maneuver_roundabout)
    ManeuverType.FERRY -> stringResource(R.string.maneuver_ferry)
    ManeuverType.DESTINATION -> when (maneuver.arrivalSide) {
        com.masar.data.routing.Side.RIGHT -> stringResource(R.string.maneuver_arrive_right)
        com.masar.data.routing.Side.LEFT -> stringResource(R.string.maneuver_arrive_left)
        null -> stringResource(R.string.maneuver_destination)
    }
}
