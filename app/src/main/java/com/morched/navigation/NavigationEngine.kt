package com.morched.navigation

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint
import com.morched.data.location.LocationRepository
import com.morched.data.notes.RoadNote
import com.morched.data.notes.RoadNoteType
import com.morched.data.notes.RoadNotesStore
import com.morched.data.routing.Route
import com.morched.data.routing.RouteOptions
import com.morched.data.routing.RoutingRepository
import com.morched.data.routing.TravelMode
import com.morched.data.search.Place
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface NavigationState {
    data object Idle : NavigationState

    data class Active(
        val destination: Place,
        val route: Route,
        val progress: RouteProgress?,
        val speedLimitKmh: Int?,
        val isOverSpeed: Boolean,
        val isRerouting: Boolean,
        val isMuted: Boolean,
        val options: RouteOptions,
        /** Étape intermédiaire ajoutée en route (station, mosquée…). */
        val stop: Place? = null,
        /** Note de route que je viens de dépasser : « Toujours là ? ». */
        val notePrompt: RoadNote? = null,
        /** Dernière note créée, pour le bandeau « Annuler » (5 s). */
        val lastReported: RoadNote? = null,
    ) : NavigationState

    data class Arrived(val destination: Place) : NavigationState
}

/**
 * Moteur de guidage. Il vit dans l'AppContainer (et non dans un écran) pour continuer écran éteint ;
 * le [NavigationService] maintient le processus en vie pendant ce temps.
 *
 * Tout le traitement se fait sur un seul fil logique ([worker]) : pas de concurrence sur l'état du trajet.
 * [stop] annule la portée et libère GPS, synthèse vocale et bip : rien ne survit au trajet.
 */
class NavigationEngine(
    context: Context,
    private val locationRepository: LocationRepository,
    private val routing: RoutingRepository,
    private val notes: RoadNotesStore,
    private val worker: CoroutineDispatcher,
    private val main: CoroutineDispatcher,
    private val onCarParked: suspend (GeoPoint) -> Unit,
    private val speedToleranceKmh: () -> Int,
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<NavigationState>(NavigationState.Idle)
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var voice: VoiceGuide? = null
    private var tone: ToneGenerator? = null
    private var tracker: RouteProgressTracker? = null
    private var planner: AnnouncementPlanner? = null
    private var noteAlerts: NoteAlerts? = null
    private var rerouteJob: Job? = null
    private var lastFixElapsedMs = 0L
    private var lastSpeedMps = 0.0
    private var lastRawPosition: GeoPoint? = null
    private val phrases = InstructionLanguage.phrases()

    fun start(destination: Place, route: Route, routeOptions: RouteOptions, muted: Boolean) {
        stop()
        val newScope = CoroutineScope(SupervisorJob() + worker)
        scope = newScope
        voice = VoiceGuide(appContext, InstructionLanguage.locale()).also { it.muted = muted }
        tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME) }.getOrNull()
        _state.value = NavigationState.Active(
            destination = destination,
            route = route,
            progress = null,
            speedLimitKmh = null,
            isOverSpeed = false,
            isRerouting = false,
            isMuted = muted,
            options = routeOptions,
        )
        newScope.launch {
            useRoute(route, announceDeparture = true)
            lastFixElapsedMs = SystemClock.elapsedRealtime()
            launch { deadReckoningLoop() }
            locationRepository.updates().collect { onLocation(it) }
        }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        rerouteJob = null
        voice?.shutdown()
        voice = null
        tone?.release()
        tone = null
        tracker = null
        planner = null
        noteAlerts = null
        lastRawPosition = null
        _state.value = NavigationState.Idle
    }

    fun setMuted(muted: Boolean) {
        voice?.muted = muted
        updateActive { it.copy(isMuted = muted) }
    }

    /** Ajoute une étape (FEATURES O2) : le trajet passe par [stop] puis reprend vers la destination. */
    fun addStop(stop: Place) {
        val active = _state.value as? NavigationState.Active ?: return
        val from = active.progress?.position ?: return
        updateActive { it.copy(isRerouting = true, stop = stop) }
        rerouteJob?.cancel()
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = from,
                to = active.destination.location,
                options = active.options,
                headingDegrees = active.progress.bearingDegrees?.toDouble(),
                alternatives = 0,
                via = listOf(stop.location),
            )
            if (result is Outcome.Success) {
                useRoute(result.value.first(), announceDeparture = false)
                voice?.speak(phrases.rerouting())
            } else {
                updateActive { it.copy(stop = null) }
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    /** Note de route à la position actuelle (FEATURES F1) : un tap, enregistrée immédiatement. */
    fun report(type: RoadNoteType) {
        val active = _state.value as? NavigationState.Active ?: return
        val position = active.progress?.position ?: lastRawPosition ?: return
        scope?.launch {
            val note = notes.add(type, position, active.progress?.bearingDegrees)
            updateActive { it.copy(lastReported = note) }
            delay(UNDO_WINDOW_MS)
            updateActive { if (it.lastReported?.id == note.id) it.copy(lastReported = null) else it }
        }
    }

    fun undoReport() {
        val note = (_state.value as? NavigationState.Active)?.lastReported ?: return
        updateActive { it.copy(lastReported = null) }
        scope?.launch { notes.remove(note.id) }
    }

    /** Réponse à « Toujours là ? » : oui prolonge la note, non la supprime. */
    fun answerNotePrompt(stillThere: Boolean) {
        val note = (_state.value as? NavigationState.Active)?.notePrompt ?: return
        updateActive { it.copy(notePrompt = null) }
        scope?.launch { if (stillThere) notes.confirm(note.id) else notes.remove(note.id) }
    }

    private fun useRoute(route: Route, announceDeparture: Boolean) {
        tracker = RouteProgressTracker(route)
        noteAlerts = NoteAlerts(route.geometry)
        planner = AnnouncementPlanner(route.maneuvers, phrases).also { p ->
            if (announceDeparture) p.departure()?.let { voice?.speak(it) }
        }
        updateActive { it.copy(route = route, progress = null, speedLimitKmh = null) }
        if ((_state.value as? NavigationState.Active)?.options?.mode == TravelMode.WALK) return
        scope?.launch {
            val limits = routing.speedLimits(route)
            if (limits.isNotEmpty() && tracker?.route === route) {
                val withLimits = route.copy(speedLimits = limits)
                tracker = RouteProgressTracker(withLimits)
                updateActive { it.copy(route = withLimits) }
            }
        }
    }

    private suspend fun onLocation(location: Location) {
        val activeTracker = tracker ?: return
        val active = _state.value as? NavigationState.Active ?: return
        lastFixElapsedMs = SystemClock.elapsedRealtime()
        val fix = NavigationFix(
            position = GeoPoint(location.latitude, location.longitude),
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
        )
        lastRawPosition = fix.position
        fix.speedMetersPerSecond?.let { lastSpeedMps = it.toDouble() }
        val progress = activeTracker.update(fix)
        handleProgress(active, activeTracker, progress)
        if (activeTracker.needsReroute && rerouteJob?.isActive != true) reroute(active, fix)
    }

    private suspend fun handleProgress(
        active: NavigationState.Active,
        activeTracker: RouteProgressTracker,
        progress: RouteProgress,
    ) {
        if (progress.hasArrived) {
            onArrived(active)
            return
        }
        val limit = activeTracker.route.speedLimitAt(progress.shapeIndex)
        val overSpeed = limit != null &&
            progress.speedKmh != null &&
            progress.speedKmh > limit + speedToleranceKmh()
        if (overSpeed && !active.isOverSpeed) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS)

        val announcement = planner?.next(progress)
        val currentNotes = notes.notes.value
        val noteAhead = noteAlerts?.toAnnounce(currentNotes, progress.distanceAlongMeters, progress.speedKmh ?: 0)
        val passed = noteAlerts?.justPassed(currentNotes, progress.distanceAlongMeters)
        when {
            announcement != null -> voice?.speak(announcement)
            noteAhead != null -> voice?.speak(phrases.noteAhead(noteAhead.type))
        }
        updateActive {
            it.copy(
                progress = progress,
                speedLimitKmh = limit,
                isOverSpeed = overSpeed,
                notePrompt = passed ?: it.notePrompt,
            )
        }
        if (passed != null) {
            scope?.launch {
                delay(NOTE_PROMPT_MS)
                updateActive { s -> if (s.notePrompt?.id == passed.id) s.copy(notePrompt = null) else s }
            }
        }
    }

    /** Sans position GPS depuis quelques secondes (tunnel…), le curseur continue d'avancer sur le tracé. */
    private suspend fun deadReckoningLoop() {
        while (currentCoroutineContext().isActive) {
            delay(DEAD_RECKONING_TICK_MS)
            estimateIfSignalLost()
        }
    }

    private suspend fun estimateIfSignalLost() {
        val activeTracker = tracker ?: return
        val active = _state.value as? NavigationState.Active ?: return
        val last = active.progress ?: return
        val silenceMs = SystemClock.elapsedRealtime() - lastFixElapsedMs
        val signalLost = silenceMs in GPS_LOST_AFTER_MS..MAX_ESTIMATION_MS
        if (!signalLost || lastSpeedMps < MIN_ESTIMATION_SPEED) return
        val estimated = activeTracker.estimate(last, DEAD_RECKONING_TICK_MS / MS_PER_SECOND, lastSpeedMps)
        handleProgress(active, activeTracker, estimated)
    }

    private fun reroute(active: NavigationState.Active, fix: NavigationFix) {
        updateActive { it.copy(isRerouting = true) }
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = fix.position,
                to = active.destination.location,
                options = active.options,
                headingDegrees = fix.bearingDegrees?.toDouble(),
                alternatives = 0,
                via = listOfNotNull(active.stop?.location),
            )
            when (result) {
                is Outcome.Success -> {
                    voice?.speak(phrases.rerouting())
                    useRoute(result.value.first(), announceDeparture = false)
                }
                // Échec (pas de réseau…) : on garde l'itinéraire et on réessaiera après quelques positions.
                is Outcome.Failure -> tracker?.resetOffRoute()
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    private suspend fun onArrived(active: NavigationState.Active) {
        voice?.speak(phrases.arrived())
        if (active.options.mode == TravelMode.CAR) {
            (lastRawPosition ?: active.progress?.position)?.let { onCarParked(it) }
        }
        _state.value = NavigationState.Arrived(active.destination)
        // Laisse le temps à l'annonce d'être dite, puis libère tout.
        delay(ARRIVAL_ANNOUNCE_DELAY_MS)
        withContext(main) { if (_state.value is NavigationState.Arrived) releaseResources() }
    }

    private fun releaseResources() {
        val arrived = _state.value
        stop()
        _state.value = arrived
    }

    /** Remet l'état à « inactif » après l'écran d'arrivée. */
    fun dismissArrival() {
        if (_state.value is NavigationState.Arrived) _state.value = NavigationState.Idle
    }

    private inline fun updateActive(transform: (NavigationState.Active) -> NavigationState.Active) {
        val current = _state.value
        if (current is NavigationState.Active) _state.value = transform(current)
    }

    private companion object {
        const val BEEP_VOLUME = 80
        const val BEEP_DURATION_MS = 200
        const val ARRIVAL_ANNOUNCE_DELAY_MS = 4_000L
        const val UNDO_WINDOW_MS = 5_000L
        const val NOTE_PROMPT_MS = 8_000L
        const val DEAD_RECKONING_TICK_MS = 1_000L
        const val MS_PER_SECOND = 1_000.0
        const val GPS_LOST_AFTER_MS = 3_000L
        const val MAX_ESTIMATION_MS = 120_000L
        const val MIN_ESTIMATION_SPEED = 2.0
    }
}
