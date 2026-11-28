package com.morched.navigation

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint
import com.morched.data.location.LocationRepository
import com.morched.data.routing.Route
import com.morched.data.routing.RouteOptions
import com.morched.data.routing.RoutingRepository
import com.morched.data.search.Place
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val worker: CoroutineDispatcher,
    private val main: CoroutineDispatcher,
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<NavigationState>(NavigationState.Idle)
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var voice: VoiceGuide? = null
    private var tone: ToneGenerator? = null
    private var tracker: RouteProgressTracker? = null
    private var planner: AnnouncementPlanner? = null
    private var options = RouteOptions()
    private var rerouteJob: Job? = null
    private val phrases = InstructionLanguage.phrases()

    fun start(destination: Place, route: Route, routeOptions: RouteOptions, muted: Boolean) {
        stop()
        options = routeOptions
        val newScope = CoroutineScope(SupervisorJob() + worker)
        scope = newScope
        voice = VoiceGuide(appContext, InstructionLanguage.locale()).also { it.muted = muted }
        tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME) }.getOrNull()
        _state.value = NavigationState.Active(destination, route, null, null, false, false, muted)
        newScope.launch {
            useRoute(route, announceDeparture = true)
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
        _state.value = NavigationState.Idle
    }

    fun setMuted(muted: Boolean) {
        voice?.muted = muted
        val current = _state.value
        if (current is NavigationState.Active) _state.value = current.copy(isMuted = muted)
    }

    private fun useRoute(route: Route, announceDeparture: Boolean) {
        tracker = RouteProgressTracker(route)
        planner = AnnouncementPlanner(route.maneuvers, phrases).also { p ->
            if (announceDeparture) p.departure()?.let { voice?.speak(it) }
        }
        updateActive { it.copy(route = route, progress = null, speedLimitKmh = null) }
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
        val fix = NavigationFix(
            position = GeoPoint(location.latitude, location.longitude),
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
        )
        val progress = activeTracker.update(fix)

        if (progress.hasArrived) {
            onArrived(active.destination)
            return
        }

        val limit = activeTracker.route.speedLimitAt(progress.shapeIndex)
        val overSpeed = limit != null && progress.speedKmh != null && progress.speedKmh > limit + SPEED_TOLERANCE_KMH
        if (overSpeed && !active.isOverSpeed) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS)

        planner?.next(progress)?.let { voice?.speak(it) }
        updateActive { it.copy(progress = progress, speedLimitKmh = limit, isOverSpeed = overSpeed) }

        if (activeTracker.needsReroute && rerouteJob?.isActive != true) reroute(active.destination, fix)
    }

    private fun reroute(destination: Place, fix: NavigationFix) {
        updateActive { it.copy(isRerouting = true) }
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = fix.position,
                to = destination.location,
                options = options,
                headingDegrees = fix.bearingDegrees?.toDouble(),
                alternatives = 0,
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

    private suspend fun onArrived(destination: Place) {
        voice?.speak(phrases.arrived())
        _state.value = NavigationState.Arrived(destination)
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
        const val SPEED_TOLERANCE_KMH = 5
        const val BEEP_VOLUME = 80
        const val BEEP_DURATION_MS = 200
        const val ARRIVAL_ANNOUNCE_DELAY_MS = 4_000L
    }
}
