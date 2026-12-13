package com.masar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.notes.RoadNoteType
import com.masar.data.prayer.NextPrayer
import com.masar.data.prefs.SpeedDisplay
import com.masar.data.traffic.TrafficIncident
import com.masar.navigation.JunctionPlan
import com.masar.navigation.NavigationState
import com.masar.navigation.remainingSeconds
import com.masar.ui.components.IconBadge
import com.masar.ui.components.MyLocationButton
import com.masar.ui.components.SpeedPanel
import com.masar.ui.components.color
import com.masar.ui.components.icon
import com.masar.ui.format.Formatters
import com.masar.ui.places.label
import com.masar.ui.theme.GuidanceColors
import com.masar.ui.traffic.color
import com.masar.ui.traffic.icon
import com.masar.ui.traffic.label

/**
 * Écran de guidage (FEATURES C1, D1, D2, F1) : un grand bandeau de manœuvre lisible d'un coup d'œil,
 * l'annonce de la manœuvre suivante, et très peu de boutons sur la carte.
 */
@Composable
fun NavigationScreen(
    state: NavigationState,
    speedDisplay: SpeedDisplay,
    nextPrayer: NextPrayer?,
    actions: NavigationActions,
    modifier: Modifier = Modifier,
    onEnableBluetooth: (() -> Unit)? = null,
    prayerStop: com.masar.ui.app.PrayerStopSuggestion? = null,
    routeChoices: com.masar.ui.app.RouteChoices? = null,
    arrivalParking: com.masar.data.places.RankedPoi? = null,
) {
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        when (state) {
            is NavigationState.Active -> ActiveGuidance(
                state,
                speedDisplay,
                nextPrayer,
                actions,
                onEnableBluetooth,
                prayerStop,
                arrivalParking.takeIf { routeChoices == null },
            )
            is NavigationState.Arrived -> ArrivalCard(state, actions, Modifier.align(Alignment.BottomCenter))
            NavigationState.Idle -> Unit
        }
        if (state is NavigationState.Active && routeChoices != null) {
            RouteChoicesSheet(state, routeChoices, actions.onChooseRoute, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ReportButton(lastReport: RoadNoteType?, onTap: () -> Unit, onLongPress: () -> Unit) {
    val label = stringResource(R.string.navigation_report)
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = CircleShape,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(68.dp)
            .testTag("report")
            .combinedClickable(onClick = onTap, onLongClick = onLongPress, onClickLabel = label),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                lastReport?.icon() ?: Icons.Rounded.Warning,
                contentDescription = label,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun MapRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = CircleShape,
        shadowElevation = 6.dp,
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** « Autres itinéraires » : durée et écart avec l'itinéraire actuel ; toucher pour en changer. */
@Composable
private fun RouteChoicesSheet(
    state: NavigationState.Active,
    choices: com.masar.ui.app.RouteChoices,
    onChoose: (com.masar.data.routing.Route?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val current = state.remainingSeconds()
    com.masar.ui.components.DismissibleSheet(onDismiss = { onChoose(null) }, modifier = modifier) {
        Text(stringResource(R.string.navigation_other_routes), style = MaterialTheme.typography.titleLarge)
        when {
            choices.loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            choices.routes.isEmpty() -> Text(stringResource(R.string.navigation_no_other_route))
            else -> choices.routes.forEach { route ->
                val delta = ((route.durationSeconds - current) / SECONDS_PER_MINUTE).toInt()
                val deltaText = when {
                    delta > 0 -> stringResource(R.string.navigation_route_slower, delta)
                    delta < 0 -> stringResource(R.string.navigation_route_faster, -delta)
                    else -> stringResource(R.string.navigation_route_same)
                }
                val details = listOfNotNull(
                    Formatters.distance(context, route.distanceMeters),
                    deltaText,
                    stringResource(R.string.navigation_route_tolls).takeIf { route.hasTolls },
                ).joinToString(" · ")
                androidx.compose.material3.Surface(
                    onClick = { onChoose(route) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            Formatters.duration(context, route.durationSeconds),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            details,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        TextButton(onClick = {
            onChoose(null)
        }, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.cancel)) }
    }
}

private const val SECONDS_PER_MINUTE = 60.0
private const val CLOCK_TICK_MS = 15_000L
private const val CALM_MANEUVER_METERS = 300.0
private const val JUNCTION_MIN_M = 30.0
private const val JUNCTION_MAX_M = 1_000.0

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
    val onCheapestFuel: () -> Unit = {},
    val onOtherRoutes: () -> Unit = {},
    val onChangeDestination: () -> Unit = {},
    val onChooseRoute: (com.masar.data.routing.Route?) -> Unit = {},
    val onOverview: () -> Unit = {},
    val onVoice: (() -> Unit)? = null,
    /** Dernier type signalé : un toucher le signale à nouveau, un appui long ouvre le choix. */
    val lastReport: RoadNoteType? = null,
    val onArrivalParking: (Boolean) -> Unit = {},
    val onCarPhoto: () -> Unit = {},
    val onTicketReminder: (Int) -> Unit = {},
    val onPrayerStop: (com.masar.ui.app.PrayerAnswer) -> Unit = {},
    /** Garé au parking proposé : la destination d'origine, à rejoindre à pied. */
    val walkTo: com.masar.data.search.Place? = null,
    val onWalkTo: () -> Unit = {},
    /** Toucher le bandeau de manœuvre : réentendre l'instruction. */
    val onRepeat: () -> Unit = {},
    /** Boutons du guidage à gauche (gauchers). */
    val leftHanded: Boolean = false,
    /** Guidage simplifié : grande flèche, distance, heure d'arrivée. */
    val simpleMode: Boolean = false,
    /** Astuce « touchez la flèche pour réentendre » pas encore vue. */
    val showRepeatTip: Boolean = false,
    val onRepeatTipSeen: () -> Unit = {},
    /** Voix : messages importants seulement, et changement depuis le menu « … ». */
    val voiceImportantOnly: Boolean = false,
    /** Correction apprise de mes trajets à cette heure (durée réelle / prévue). */
    val etaFactor: Double = 1.0,
    val onVoiceImportantOnly: (Boolean) -> Unit = {},
    /** Pause conseillée (2 h de route) et réponse. */
    val restStop: com.masar.ui.app.RestSuggestion? = null,
    val onRestStop: (Boolean) -> Unit = {},
    /** Bilan du trajet à l'arrivée (null : option masquée ou trajet trop court). */
    val summary: com.masar.data.trips.TripRecord? = null,
    val showCo2: Boolean = true,
    /** Boutons des applis de paiement du stationnement (France). */
    val showParkingPay: Boolean = false,
    /** Signaler une erreur de carte (null : option masquée). */
    val onMapError: ((String) -> Unit)? = null,
    /** Dans un bouchon : (bouchon, minutes gagnées par le meilleur autre itinéraire) ; null : rien de mieux. */
    val jamGain: Pair<String, Int>? = null,
    /** Volume du téléphone trop bas au départ, et les réponses. */
    val lowVolume: Boolean = false,
    val onRaiseVolume: () -> Unit = {},
    val onDismissVolume: () -> Unit = {},
    /** « OK Masar » écoute : petit rappel sous le bandeau. */
    val wakeWordListening: Boolean = false,
    /** ZFE interdite à ma vignette devant, à cette distance (m), ou null. */
    val zfeAheadMeters: Double? = null,
)

@Composable
private fun ActiveGuidance(
    state: NavigationState.Active,
    speedDisplay: SpeedDisplay,
    nextPrayer: NextPrayer?,
    actions: NavigationActions,
    onEnableBluetooth: (() -> Unit)?,
    prayerStop: com.masar.ui.app.PrayerStopSuggestion?,
    arrivalParking: com.masar.data.places.RankedPoi?,
) {
    val context = LocalContext.current
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    val voiceLevel = when {
        state.isMuted -> VoiceLevel.OFF
        actions.voiceImportantOnly -> VoiceLevel.IMPORTANT
        else -> VoiceLevel.ALL
    }
    // Message bref après un changement de son (« Alertes importantes seulement »), lu aussi par TalkBack.
    var voiceHint by remember { mutableStateOf<VoiceLevel?>(null) }
    LaunchedEffect(voiceHint) {
        if (voiceHint != null) {
            kotlinx.coroutines.delay(VOICE_HINT_MS)
            voiceHint = null
        }
    }
    val progress = state.progress
    val maneuvers = state.route.maneuvers
    val nextIndex = progress?.nextManeuverIndex ?: 1.coerceAtMost(maneuvers.size - 1)
    val maneuver = maneuvers.getOrNull(nextIndex) ?: maneuvers.firstOrNull()
    val thenManeuver = maneuvers.getOrNull(nextIndex + 1)?.takeIf { then ->
        val cumulative = state.route.geometry.cumulativeMeters
        val gap = cumulative[then.beginShapeIndex] - cumulative[maneuvers[nextIndex].beginShapeIndex]
        gap in 0.0..THEN_MAX_GAP_METERS
    }
    // Heure d'arrivée : trafic en direct, ralentissements constatés, et recalculée à chaque nouvel itinéraire.
    val remaining = state.remainingSeconds(actions.etaFactor)
    val distanceLeft = progress?.remainingDistanceMeters ?: state.route.distanceMeters
    // L'horloge avance même à l'arrêt (aucune nouvelle position) : l'heure d'arrivée glisse avec elle.
    var nowMillis by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(CLOCK_TICK_MS)
            nowMillis = System.currentTimeMillis()
        }
    }
    val arrival = Formatters.arrivalTime(context, remaining, nowMillis)
    val mapLink = state.destination.location.let {
        "https://www.openstreetmap.org/?mlat=${it.latitude}&mlon=${it.longitude}#map=17/${it.latitude}/${it.longitude}"
    }
    val shareText = stringResource(R.string.share_arrival, state.destination.name, arrival) + "\n" + mapLink
    // Heure partagée : si l'arrivée recule de 5 min ou plus, proposer de prévenir (un nouveau message, sans serveur).
    var sharedArrivalEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    val arrivalEpoch = System.currentTimeMillis() / MS_PER_SECOND + remaining.toLong()
    val lateBy = sharedArrivalEpoch?.let { arrivalEpoch - it }?.takeIf { it >= LATE_NOTICE_SECONDS }
    val lateText = stringResource(R.string.share_arrival_late, arrival, state.destination.name) + "\n" + mapLink
    // Conduite rapide (50 km/h et plus, retour sous 40) : écran allégé, seuls les boutons essentiels restent.
    var fast by rememberSaveable { mutableStateOf(false) }
    val speed = progress?.speedKmh ?: 0
    if (speed >= FAST_KMH) {
        fast = true
    } else if (speed < FAST_KMH - FAST_HYSTERESIS_KMH) {
        fast = false
    }
    val prayerDuringTrip = nextPrayer?.takeIf {
        it.time.toEpochSecond() - System.currentTimeMillis() / MS_PER_SECOND <= remaining + PRAYER_MARGIN_SECONDS
    }

    // Paysage (support de voiture à l'horizontale) : bandeau de guidage à gauche, la carte reste visible.
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(if (landscape) Alignment.TopStart else Alignment.TopCenter)
                .then(if (landscape) Modifier.widthIn(max = LANDSCAPE_PANEL_WIDTH) else Modifier.fillMaxWidth())
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            val repeatLabel = stringResource(R.string.navigation_repeat)
            GuidanceHeader(
                // TalkBack : la nouvelle manœuvre est lue d'elle-même (zone « live »), et un toucher la répète.
                modifier = Modifier
                    .clickable(onClickLabel = repeatLabel, onClick = actions.onRepeat)
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = listOfNotNull(
                            progress?.let { Formatters.distance(context, it.distanceToNextManeuverMeters) },
                            maneuver?.instruction,
                        ).joinToString(", ")
                    },
                maneuver = maneuver,
                distanceMeters = progress?.distanceToNextManeuverMeters,
                distanceText = progress?.let { Formatters.distance(context, it.distanceToNextManeuverMeters) },
                lanes = state.route.laneGuidance[nextIndex],
                thenManeuver = thenManeuver,
                isRerouting = state.isRerouting,
                isEstimated = progress?.isEstimated == true,
                isUncertain = progress?.isUncertain == true,
                simulated = state.simulated,
                beaconAssisted = state.beaconAssisted,
                compact = landscape,
            )
            // Échangeur : schéma de la bretelle dans le dernier kilomètre avant une sortie de voie rapide.
            val junction = remember(state.route, nextIndex) { JunctionPlan.of(state.route, nextIndex) }
            val nearJunction =
                progress?.distanceToNextManeuverMeters?.let { it in JUNCTION_MIN_M..JUNCTION_MAX_M } == true
            val roomForJunction = !landscape && !actions.simpleMode && !state.isRerouting
            if (junction != null && nearJunction && roomForJunction) {
                JunctionView(
                    junction,
                    // Le thème de Masar (nuit au coucher du soleil), pas celui du téléphone.
                    night = MaterialTheme.colorScheme.surface.luminance() < HALF_LUMINANCE,
                    Modifier.padding(top = 8.dp),
                )
            }
            if (actions.showRepeatTip) {
                com.masar.ui.preview.OneTimeTip(
                    stringResource(R.string.tip_repeat),
                    actions.onRepeatTipSeen,
                    Modifier.padding(top = 8.dp),
                )
            }
            state.vigilance?.let { vigilance ->
                VigilanceBanner(vigilance, state.isOverSpeed, Modifier.padding(top = 8.dp))
            }
            if (actions.lowVolume) {
                LowVolumeBanner(actions.onRaiseVolume, actions.onDismissVolume, Modifier.padding(top = 8.dp))
            }
            val along = state.progress?.distanceAlongMeters ?: 0.0
            val jam = com.masar.navigation.Jams.current(state.incidents, along, state.progress?.speedKmh)
            jam?.let {
                val gain = actions.jamGain?.takeIf { (id, _) -> id == it.incidentId }?.second
                JamBanner(it, gain, actions.onOtherRoutes, Modifier.padding(top = 8.dp))
            }
            val incident = state.nextIncident.takeUnless { actions.simpleMode || jam != null }
            val incidentMeters = state.nextIncidentMeters
            if (incident != null && incidentMeters != null && incidentMeters <= INCIDENT_BANNER_M) {
                IncidentBanner(
                    incident.incident,
                    Formatters.distance(context, incidentMeters),
                    Modifier.padding(top = 8.dp),
                )
            }
            if (!actions.simpleMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    // Signal GPS faible : on explique pourquoi la flèche peut hésiter (immeubles, parking).
                    if (state.weakGps) InfoChip(text = stringResource(R.string.navigation_weak_gps))
                    actions.zfeAheadMeters?.let { meters ->
                        InfoChip(text = stringResource(R.string.zfe_ahead, Formatters.distance(context, meters)))
                    }
                    if (actions.wakeWordListening && !landscape) {
                        InfoChip(text = stringResource(R.string.wake_word_listening))
                    }
                    // Paysage : seulement « GPS faible », la place sous le bandeau est comptée.
                    state.lanes?.takeIf { it > 1 && !landscape }?.let { lanes ->
                        InfoChip(text = pluralStringResource(R.plurals.navigation_lanes, lanes, lanes))
                    }
                    if (!fast && !landscape) {
                        state.stop?.let {
                            InfoChip(
                                text = stringResource(
                                    R.string.navigation_next_stop,
                                    com.masar.core.geo.RouteLegs.letter(state.stopsPassed),
                                    it.name,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Gaucher : boutons à gauche, vitesse à droite.
        val speedPanel: @Composable () -> Unit = {
            if (shouldShowSpeed(speedDisplay, state)) {
                SpeedPanel(
                    speedKmh = progress?.speedKmh,
                    limitKmh = state.speedLimitKmh,
                    isOverSpeed = state.isOverSpeed,
                    probableLimitKmh = state.probableLimitKmh,
                )
            }
        }
        val buttons: @Composable () -> Unit = {
            // Paysage : boutons en ligne, sinon leur colonne dépasse la hauteur de l'écran et
            // repousse la barre du bas (heure d'arrivée) hors de l'écran.
            ButtonGroup(horizontal = false, if (actions.leftHanded) Alignment.Start else Alignment.End) {
                MyLocationButton(onClick = actions.onRecenter)
                actions.onVoice?.let { onVoice ->
                    MapRoundButton(Icons.Rounded.Mic, stringResource(R.string.voice_command), onVoice)
                }
                if (!fast) {
                    MapRoundButton(
                        Icons.Rounded.Route,
                        stringResource(R.string.navigation_overview),
                        actions.onOverview,
                    )
                }
                // Bouton « Signaler » : grand, orange, sous le pouce (FEATURES F1). Un toucher signale
                // de nouveau le dernier type choisi (avec « Annuler ») ; un appui long ouvre la liste.
                ReportButton(
                    lastReport = actions.lastReport,
                    onTap = { actions.lastReport?.let(actions.onReport) ?: run { sheet = Sheet.REPORT } },
                    onLongPress = { sheet = Sheet.REPORT },
                )
            }
        }

        // Paysage (support de voiture) : la vitesse et les boutons en colonne sur le bord droit de la carte.
        if (landscape) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 12.dp),
            ) {
                speedPanel()
                buttons()
            }
        }

        // Paysage : la barre d'arrivée se range sous le bandeau de guidage, dans le panneau de gauche.
        Column(
            modifier = Modifier
                .align(if (landscape) Alignment.BottomStart else Alignment.BottomCenter)
                .then(if (landscape) Modifier.widthIn(max = LANDSCAPE_PANEL_WIDTH) else Modifier.fillMaxWidth()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            lateBy?.let {
                androidx.compose.material3.FilledTonalButton(
                    onClick = {
                        sharedArrivalEpoch = arrivalEpoch
                        actions.onShareArrival(lateText)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp).heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Text(
                        stringResource(R.string.share_arrival_late_button, arrival),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            state.lastReported?.let { UndoBanner(it.type, actions.onUndoReport, Modifier.padding(horizontal = 12.dp)) }
            onEnableBluetooth?.let { BluetoothBanner(it, Modifier.padding(horizontal = 12.dp)) }
            // Une seule proposition à la fois, la plus utile maintenant : jamais de cartes empilées sur la carte.
            val cardModifier = Modifier.padding(horizontal = 12.dp)
            val note = state.notePrompt
            when {
                note != null -> NotePromptCard(note.type, actions.onNoteAnswer, cardModifier)
                arrivalParking != null -> ArrivalParkingCard(arrivalParking, actions.onArrivalParking, cardModifier)
                actions.restStop != null -> RestStopCard(actions.restStop, actions.onRestStop, cardModifier)
                // La prière n'est pas urgente : elle attend d'être loin d'une manœuvre pour s'afficher.
                prayerStop != null && (progress?.distanceToNextManeuverMeters ?: 0.0) > CALM_MANEUVER_METERS ->
                    PrayerStopCard(prayerStop, actions.onPrayerStop, cardModifier)
            }
            // Portrait : vitesse et boutons au-dessus de la barre ; paysage : sur le bord droit de la carte.
            if (!landscape) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    if (actions.leftHanded) buttons() else speedPanel()
                    Spacer(Modifier.weight(1f))
                    if (actions.leftHanded) speedPanel() else buttons()
                }
            }
            voiceHint?.let { VoiceHint(it, Modifier.align(Alignment.CenterHorizontally)) }
            BottomBar(
                arrival = arrival,
                details = "${Formatters.duration(context, remaining)} · ${Formatters.distance(context, distanceLeft)}",
                voice = voiceLevel,
                onStop = actions.onStop,
                // Un toucher, trois états comme dans les applis de navigation : tout → alertes → coupé → tout.
                onCycleVoice = {
                    val next = voiceLevel.next()
                    when (next) {
                        VoiceLevel.ALL -> {
                            actions.onVoiceImportantOnly(false)
                            if (state.isMuted) actions.onToggleVoice()
                        }
                        VoiceLevel.IMPORTANT -> actions.onVoiceImportantOnly(true)
                        VoiceLevel.OFF -> if (!state.isMuted) actions.onToggleVoice()
                    }
                    voiceHint = next
                },
                onMore = { sheet = Sheet.MORE },
            )
        }

        when (sheet) {
            Sheet.REPORT -> ReportSheet(
                onSelect = { type ->
                    sheet = Sheet.NONE
                    actions.onReport(type)
                },
                onDismiss = { sheet = Sheet.NONE },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            Sheet.MORE -> MoreSheet(
                prayerDuringTrip = prayerDuringTrip,
                onOtherRoutes = {
                    sheet = Sheet.NONE
                    actions.onOtherRoutes()
                },
                onChangeDestination = {
                    sheet = Sheet.NONE
                    actions.onChangeDestination()
                },
                onCheapestFuel = {
                    sheet = Sheet.NONE
                    actions.onCheapestFuel()
                },
                onAlongRoute = {
                    sheet = Sheet.NONE
                    actions.onAlongRoute()
                },
                onMosque = { prayer ->
                    sheet = Sheet.NONE
                    actions.onMosqueBeforePrayer(prayer)
                },
                onShare = {
                    sheet = Sheet.NONE
                    sharedArrivalEpoch = arrivalEpoch
                    actions.onShareArrival(shareText)
                },
                onDismiss = { sheet = Sheet.NONE },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            Sheet.NONE -> Unit
        }
    }
}

private enum class Sheet { NONE, REPORT, MORE }

private const val LATE_NOTICE_SECONDS = 5 * 60L
private const val FAST_KMH = 50
private const val FAST_HYSTERESIS_KMH = 10

/**
 * Réglage « Affichage de la vitesse » : toujours ; seulement près de la limite (10 km/h ou moins), au-dessus,
 * ou quand elle vient de changer ; ou jamais (sauf en cas de dépassement : la sécurité passe d'abord).
 */
private fun shouldShowSpeed(mode: SpeedDisplay, state: NavigationState.Active): Boolean {
    if (state.isOverSpeed) return true
    val limit = state.speedLimitKmh
    val speed = state.progress?.speedKmh
    return when (mode) {
        SpeedDisplay.ALWAYS -> true
        SpeedDisplay.NEVER -> false
        SpeedDisplay.SMART ->
            limit != null &&
                (state.limitChangedRecently || (speed != null && speed >= limit - NEAR_LIMIT_KMH))
    }
}

private const val NEAR_LIMIT_KMH = 10

/** Prochain événement de circulation : « Accident · A6 · dans 1,2 km · +8 min ». */
@Composable
private fun IncidentBanner(incident: TrafficIncident, distance: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val details = listOfNotNull(
        incident.road,
        stringResource(R.string.incident_in, distance),
        incident.delaySeconds?.takeIf { it >= MIN_DELAY_SHOWN_S }?.let {
            stringResource(R.string.incident_delay, Formatters.duration(context, it.toDouble()))
        },
    ).joinToString(" · ")
    Surface(
        color = incident.kind.color(),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(incident.kind.icon(), contentDescription = null, tint = Color.White)
            Column {
                Text(incident.kind.label(), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(
                    details,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                incident.description?.let {
                    Text(
                        it,
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Le bandeau n'apparaît qu'à l'approche, pour ne pas encombrer l'écran. */
private const val INCIDENT_BANNER_M = 5_000.0
private const val MIN_DELAY_SHOWN_S = 60

@Composable
private fun InfoChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = CircleShape,
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun BottomBar(
    arrival: String,
    details: String,
    voice: VoiceLevel,
    onStop: () -> Unit,
    onCycleVoice: () -> Unit,
    onMore: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            FilledTonalIconButton(
                onClick = onStop,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("stop_navigation"),
            ) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.navigation_stop)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    arrival,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(
                onClick = onCycleVoice,
                modifier = Modifier.size(56.dp).testTag("voice_level"),
            ) {
                // Haut-parleur, haut-parleur avec « ! » (alertes seulement), haut-parleur barré.
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (voice ==
                            VoiceLevel.OFF
                        ) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = stringResource(R.string.voice_level_button, stringResource(voice.label())),
                    )
                    if (voice == VoiceLevel.IMPORTANT) {
                        Text(
                            "!",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .padding(horizontal = 5.dp),
                        )
                    }
                }
            }
            FilledTonalIconButton(onClick = onMore, modifier = Modifier.size(56.dp).testTag("navigation_more")) {
                Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(R.string.navigation_more))
            }
        }
    }
}

@Composable
private fun SheetSurface(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 16.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    }
}

/** Grille de 6 grandes icônes colorées : un tap = enregistré (FEATURES F1). */
@Composable
private fun ReportSheet(onSelect: (RoadNoteType) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    com.masar.ui.components.DismissibleSheet(onDismiss = onDismiss, modifier = modifier) {
        Text(stringResource(R.string.navigation_report_title), style = MaterialTheme.typography.titleLarge)
        RoadNoteType.entries.chunked(REPORT_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { type ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelect(type) }
                            .padding(vertical = 6.dp),
                    ) {
                        IconBadge(type.icon(), size = 64.dp, container = type.color(), content = Color.White)
                        Text(
                            stringResource(type.label()),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
private fun MoreSheet(
    prayerDuringTrip: NextPrayer?,
    onOtherRoutes: () -> Unit,
    onChangeDestination: () -> Unit,
    onCheapestFuel: () -> Unit,
    onAlongRoute: () -> Unit,
    onMosque: (NextPrayer) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    com.masar.ui.components.DismissibleSheet(onDismiss = onDismiss, modifier = modifier) {
        SheetAction(
            Icons.AutoMirrored.Rounded.AltRoute,
            stringResource(R.string.navigation_other_routes),
            onOtherRoutes,
        )
        SheetAction(
            Icons.Rounded.EditLocationAlt,
            stringResource(R.string.navigation_change_destination),
            onChangeDestination,
        )
        SheetAction(Icons.Rounded.Route, stringResource(R.string.navigation_along_route_long), onAlongRoute)
        SheetAction(Icons.Rounded.LocalGasStation, stringResource(R.string.navigation_cheapest_fuel), onCheapestFuel)
        prayerDuringTrip?.let { prayer ->
            SheetAction(
                Icons.Rounded.Mosque,
                stringResource(R.string.navigation_mosque_before, stringResource(prayer.prayer.label())),
            ) { onMosque(prayer) }
        }
        SheetAction(Icons.Rounded.Share, stringResource(R.string.navigation_share_arrival), onShare)
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** Son du guidage : tous les messages, alertes importantes seulement, ou coupé. */
internal enum class VoiceLevel {
    ALL,
    IMPORTANT,
    OFF,
    ;

    fun next(): VoiceLevel = entries[(ordinal + 1) % entries.size]
}

@Composable
private fun VoiceHint(level: VoiceLevel, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = CircleShape,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            stringResource(level.label()),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

private fun VoiceLevel.label(): Int = when (this) {
    VoiceLevel.ALL -> R.string.voice_level_all
    VoiceLevel.IMPORTANT -> R.string.voice_level_important
    VoiceLevel.OFF -> R.string.voice_level_off
}

@Composable
private fun ButtonGroup(horizontal: Boolean, alignment: Alignment.Horizontal, content: @Composable () -> Unit) {
    if (horizontal) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) { content() }
    } else {
        Column(horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
    ) {
        IconBadge(icon)
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun NotePromptCard(type: RoadNoteType, onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            IconBadge(type.icon(), container = type.color(), content = Color.White)
            Text(
                stringResource(R.string.note_still_there, stringResource(type.label())),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                onAnswer(true)
            }, modifier = Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.yes)) }
            OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 52.dp)) {
                Text(stringResource(R.string.note_gone))
            }
        }
    }
}

@Composable
private fun UndoBanner(type: RoadNoteType, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
            Icon(type.icon(), contentDescription = null, tint = type.color())
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.note_saved, stringResource(type.label())),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

/** « Asr dans 25 min · Mosquée Al-Fath à 3 min du trajet » : Y aller / Non merci. */
@Composable
private fun PrayerStopCard(
    suggestion: com.masar.ui.app.PrayerStopSuggestion,
    onAnswer: (com.masar.ui.app.PrayerAnswer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val format = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
    val time = suggestion.prayer.time.toLocalTime().format(format)
    val prayerName = stringResource(suggestion.prayer.prayer.label())
    val mosque = suggestion.mosque
    val mosqueName = mosque.poi.name ?: stringResource(R.string.prayer_stop_mosque)
    val arrival = suggestion.arrival
    val title = if (suggestion.afterArrival && arrival != null) {
        stringResource(R.string.prayer_stop_title_arrival, prayerName, time, arrival.toLocalTime().format(format))
    } else {
        stringResource(R.string.prayer_stop_title, prayerName, time)
    }
    val detail = if (suggestion.afterArrival) {
        stringResource(
            R.string.prayer_stop_near_arrival,
            mosqueName,
            Formatters.distance(context, mosque.distanceMeters),
        )
    } else {
        stringResource(
            R.string.prayer_stop_detail,
            mosqueName,
            Formatters.duration(context, mosque.detourSeconds ?: 0.0),
        )
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Mosque, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { onAnswer(com.masar.ui.app.PrayerAnswer.NO) }) {
                    Text(stringResource(R.string.prayer_stop_no))
                }
                if (suggestion.afterArrival) {
                    androidx.compose.material3.OutlinedButton(onClick = {
                        onAnswer(com.masar.ui.app.PrayerAnswer.FIRST)
                    }) { Text(stringResource(R.string.prayer_stop_first)) }
                    androidx.compose.material3.Button(onClick = {
                        onAnswer(com.masar.ui.app.PrayerAnswer.AFTER_ARRIVAL)
                    }) { Text(stringResource(R.string.prayer_stop_after)) }
                } else {
                    androidx.compose.material3.Button(onClick = {
                        onAnswer(com.masar.ui.app.PrayerAnswer.FIRST)
                    }) { Text(stringResource(R.string.prayer_stop_go)) }
                }
            }
        }
    }
}

/** Tunnel sur le trajet et Bluetooth éteint : les balises ne peuvent pas aider à suivre la position. */
@Composable
private fun BluetoothBanner(onEnable: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
            Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.inversePrimary)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.tunnel_bluetooth_off),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            )
            TextButton(onClick = onEnable, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.tunnel_bluetooth_enable), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

@Composable
private fun ArrivalCard(state: NavigationState.Arrived, actions: NavigationActions, modifier: Modifier = Modifier) {
    var reminder by rememberSaveable { mutableStateOf<Int?>(null) }
    SheetSurface(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(
                Icons.Rounded.CheckCircle,
                size = 56.dp,
                container = GuidanceColors.Positive,
                content = Color.White,
            )
            Column {
                Text(stringResource(R.string.arrived_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    state.destination.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                actions.summary?.let { TripSummaryLine(it, actions.showCo2) }
            }
        }
        if (actions.showParkingPay) ParkingPayRow()
        // Garé : photo de la place (étage, numéro) et rappel avant la fin du ticket.
        androidx.compose.material3.OutlinedButton(
            onClick = actions.onCarPhoto,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
            Text(stringResource(R.string.car_photo), modifier = Modifier.padding(start = 8.dp))
        }
        Text(stringResource(R.string.ticket_remind), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TICKET_DURATIONS.forEach { minutes ->
                androidx.compose.material3.FilterChip(
                    selected = reminder == minutes,
                    onClick = {
                        reminder = minutes
                        actions.onTicketReminder(minutes)
                    },
                    label = { Text(stringResource(R.string.ticket_duration, minutes / MINUTES_PER_HOUR_INT)) },
                )
            }
        }
        actions.walkTo?.let { place ->
            Button(onClick = actions.onWalkTo, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null)
                Text(
                    stringResource(R.string.walk_to_destination, place.name),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        actions.onMapError?.let { MapErrorButton(it) }
        if (actions.walkTo == null) {
            Button(onClick = actions.onFinish, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.arrived_done), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            androidx.compose.material3.TextButton(onClick = actions.onFinish, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.arrived_done))
            }
        }
    }
}

/** Parking proposé juste avant l'arrivée : « Y aller » en fait la nouvelle destination. */
@Composable
private fun ArrivalParkingCard(
    parking: com.masar.data.places.RankedPoi,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val poi = parking.poi
    val money = Formatters.numbers(context).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val details = listOfNotNull(
        stringResource(R.string.parking_usual).takeIf { parking.usual },
        stringResource(R.string.arrival_parking_distance, Formatters.distance(context, parking.distanceMeters)),
        poi.hourlyPrice?.let { stringResource(R.string.parking_hourly, money.format(it)) },
    ).joinToString(" · ")
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    poi.name ?: stringResource(R.string.parking_unnamed),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.prayer_stop_no)) }
            TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.prayer_stop_go)) }
        }
    }
}

private val TICKET_DURATIONS = listOf(60, 120, 180)
private const val MINUTES_PER_HOUR_INT = 60

private const val REPORT_COLUMNS = 3
private const val VOICE_HINT_MS = 2_000L
private val LANDSCAPE_PANEL_WIDTH = 380.dp
private const val HALF_LUMINANCE = 0.5f
private const val MS_PER_SECOND = 1000L
private const val PRAYER_MARGIN_SECONDS = 15 * 60
private const val THEN_MAX_GAP_METERS = 400.0
