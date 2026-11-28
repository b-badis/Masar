package com.morched.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.morched.R
import com.morched.navigation.NavigationState
import com.morched.ui.components.ManeuverIcon
import com.morched.ui.components.RoundaboutExitBadge
import com.morched.ui.components.SpeedPanel
import com.morched.ui.format.Formatters
import com.morched.ui.theme.MorchedNavy

/** Écran de guidage (FEATURES C1, D1, D2) : lisible d'un coup d'œil, actions dans le bas de l'écran. */
@Composable
fun NavigationScreen(
    state: NavigationState,
    showRecenter: Boolean,
    onRecenter: () -> Unit,
    onToggleVoice: () -> Unit,
    onStop: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        when (state) {
            is NavigationState.Active -> ActiveGuidance(state, showRecenter, onRecenter, onToggleVoice, onStop)
            is NavigationState.Arrived -> ArrivalCard(state, onFinish, Modifier.align(Alignment.BottomCenter))
            NavigationState.Idle -> Unit
        }
    }
}

@Composable
private fun ActiveGuidance(
    state: NavigationState.Active,
    showRecenter: Boolean,
    onRecenter: () -> Unit,
    onToggleVoice: () -> Unit,
    onStop: () -> Unit,
) {
    val context = LocalContext.current
    val progress = state.progress
    val maneuver = progress?.let { state.route.maneuvers.getOrNull(it.nextManeuverIndex) }
        ?: state.route.maneuvers.firstOrNull()

    Box(modifier = Modifier.fillMaxSize()) {
        // Bandeau de manœuvre (fond foncé, texte ≥ 32 sp).
        Surface(
            color = MorchedNavy,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("maneuver_banner"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                if (maneuver != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ManeuverIcon(maneuver.type)
                        maneuver.roundaboutExit?.let { RoundaboutExitBadge(it) }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isRerouting) {
                            stringResource(R.string.navigation_rerouting)
                        } else {
                            progress?.let { Formatters.distance(context, it.distanceToNextManeuverMeters) } ?: ""
                        },
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = maneuver?.streetName ?: maneuver?.instruction.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                SpeedPanel(
                    speedKmh = progress?.speedKmh,
                    limitKmh = state.speedLimitKmh,
                    isOverSpeed = state.isOverSpeed,
                )
                Box(modifier = Modifier.weight(1f))
                if (showRecenter) {
                    ExtendedFloatingActionButton(
                        onClick = onRecenter,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) { Text(stringResource(R.string.recenter)) }
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val remaining = progress?.remainingSeconds ?: state.route.durationSeconds
                        val distance = progress?.remainingDistanceMeters ?: state.route.distanceMeters
                        Text(
                            Formatters.arrivalTime(context, remaining),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${Formatters.duration(context, remaining)} · ${Formatters.distance(context, distance)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    OutlinedButton(onClick = onToggleVoice, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(
                            stringResource(if (state.isMuted) R.string.navigation_unmute else R.string.navigation_mute),
                        )
                    }
                    Button(
                        onClick = onStop,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("stop_navigation"),
                    ) { Text(stringResource(R.string.navigation_stop)) }
                }
            }
        }
    }
}

@Composable
private fun ArrivalCard(state: NavigationState.Arrived, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.arrived_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(state.destination.name, color = MaterialTheme.colorScheme.onSurface)
            Button(onClick = onFinish, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.arrived_done))
            }
        }
    }
}
