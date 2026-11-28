package com.morched.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.morched.data.notes.RoadNoteType
import com.morched.data.prayer.NextPrayer
import com.morched.navigation.NavigationState
import com.morched.ui.components.ManeuverIcon
import com.morched.ui.components.RoundaboutExitBadge
import com.morched.ui.components.SpeedPanel
import com.morched.ui.format.Formatters
import com.morched.ui.places.label
import com.morched.ui.places.symbol
import com.morched.ui.theme.MorchedNavy

/** Écran de guidage (FEATURES C1, D1, D2) : lisible d'un coup d'œil, actions dans le bas de l'écran. */
@Composable
fun NavigationScreen(
    state: NavigationState,
    showRecenter: Boolean,
    nextPrayer: NextPrayer?,
    actions: NavigationActions,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        when (state) {
            is NavigationState.Active -> ActiveGuidance(state, showRecenter, nextPrayer, actions)
            is NavigationState.Arrived -> ArrivalCard(state, actions.onFinish, Modifier.align(Alignment.BottomCenter))
            NavigationState.Idle -> Unit
        }
    }
}

/** Actions de l'écran de guidage, regroupées pour garder des signatures lisibles. */
data class NavigationActions(
    val onRecenter: () -> Unit,
    val onToggleVoice: () -> Unit,
    val onStop: () -> Unit,
    val onFinish: () -> Unit,
    val onReport: (RoadNoteType) -> Unit,
    val onUndoReport: () -> Unit,
    val onNoteAnswer: (Boolean) -> Unit,
    val onAlongRoute: () -> Unit,
    val onMosqueBeforePrayer: (NextPrayer) -> Unit,
    val onShareArrival: (String) -> Unit,
)

@Composable
private fun ActiveGuidance(
    state: NavigationState.Active,
    showRecenter: Boolean,
    nextPrayer: NextPrayer?,
    actions: NavigationActions,
) {
    val context = LocalContext.current
    var showReportSheet by rememberSaveable { mutableStateOf(false) }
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
                    if (progress?.isEstimated == true) {
                        Text(
                            stringResource(R.string.navigation_estimated_position),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    state.stop?.let {
                        Text(
                            stringResource(R.string.navigation_via, it.name),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.notePrompt?.let { note ->
                NotePromptCard(note.type, actions.onNoteAnswer, Modifier.padding(horizontal = 12.dp))
            }
            state.lastReported?.let { note ->
                UndoBanner(note.type, actions.onUndoReport, Modifier.padding(horizontal = 12.dp))
            }
            val remaining = progress?.remainingSeconds ?: state.route.durationSeconds
            val prayerDuringTrip = nextPrayer?.takeIf {
                it.time.toEpochSecond() - System.currentTimeMillis() / MS_PER_SECOND <=
                    remaining + PRAYER_MARGIN_SECONDS
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                SpeedPanel(
                    speedKmh = progress?.speedKmh,
                    limitKmh = state.speedLimitKmh,
                    isOverSpeed = state.isOverSpeed,
                )
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (showRecenter) {
                        ExtendedFloatingActionButton(
                            onClick = actions.onRecenter,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) { Text(stringResource(R.string.recenter)) }
                    }
                    if (prayerDuringTrip != null) {
                        ExtendedFloatingActionButton(
                            onClick = { actions.onMosqueBeforePrayer(prayerDuringTrip) },
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ) {
                            Text(
                                stringResource(
                                    R.string.navigation_mosque_before,
                                    stringResource(prayerDuringTrip.prayer.label()),
                                ),
                            )
                        }
                    }
                    ExtendedFloatingActionButton(
                        onClick = actions.onAlongRoute,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("along_route"),
                    ) { Text(stringResource(R.string.navigation_along_route)) }
                    // Bouton « Signaler » : orange, 64 dp, en bas à droite (FEATURES F1).
                    ExtendedFloatingActionButton(
                        onClick = { showReportSheet = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .heightIn(min = 64.dp)
                            .testTag("report"),
                    ) { Text(stringResource(R.string.navigation_report), style = MaterialTheme.typography.titleMedium) }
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
                    val distance = progress?.remainingDistanceMeters ?: state.route.distanceMeters
                    val arrival = Formatters.arrivalTime(context, remaining)
                    val shareText = stringResource(R.string.share_arrival, state.destination.name, arrival)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { actions.onShareArrival(shareText) },
                    ) {
                        Text(
                            arrival,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${Formatters.duration(context, remaining)} · ${Formatters.distance(context, distance)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(R.string.navigation_tap_to_share),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    OutlinedButton(onClick = actions.onToggleVoice, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(
                            stringResource(if (state.isMuted) R.string.navigation_unmute else R.string.navigation_mute),
                        )
                    }
                    Button(
                        onClick = actions.onStop,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("stop_navigation"),
                    ) { Text(stringResource(R.string.navigation_stop)) }
                }
            }
        }
        if (showReportSheet) {
            ReportSheet(
                onSelect = { type ->
                    showReportSheet = false
                    actions.onReport(type)
                },
                onDismiss = { showReportSheet = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Grille de 6 grandes icônes : un tap = envoyé (FEATURES F1). */
@Composable
private fun ReportSheet(onSelect: (RoadNoteType) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.navigation_report),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            RoadNoteType.entries.chunked(REPORT_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { type ->
                        OutlinedButton(
                            onClick = { onSelect(type) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 88.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(type.symbol(), fontSize = 28.sp)
                                Text(
                                    stringResource(type.label()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

@Composable
private fun NotePromptCard(type: RoadNoteType, onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Text(
                stringResource(R.string.note_still_there, stringResource(type.label())),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                onAnswer(true)
            }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.yes)) }
            OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.note_gone))
            }
        }
    }
}

@Composable
private fun UndoBanner(type: RoadNoteType, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MorchedNavy,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(
                stringResource(R.string.note_saved, stringResource(type.label())),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

private const val REPORT_COLUMNS = 3
private const val MS_PER_SECOND = 1000L
private const val PRAYER_MARGIN_SECONDS = 15 * 60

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
