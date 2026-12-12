package com.masar.ui.app

import com.masar.AppContainer
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.offline.RouteDownload
import com.masar.data.offline.RouteDownloads
import com.masar.data.places.PlaceRanking
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.routing.Route
import com.masar.data.trips.RestReminder
import com.masar.data.trips.TripRecord
import com.masar.data.weather.RouteWeather
import com.masar.navigation.NavigationState
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pause conseillée : l'aire la plus proche devant moi (null si aucune trouvée : simple rappel). */
data class RestSuggestion(val area: RankedPoi?)

/**
 * Aides autour du trajet, à part de [MainViewModel] : pause toutes les 2 h, météo sur le trajet,
 * cartes à télécharger pour le trajet, bilan à l'arrivée, signalement d'erreur de carte.
 */
class TripCompanion(private val container: AppContainer, private val clock: () -> Long = System::currentTimeMillis) {
    private val reminder = RestReminder()

    private val _restStop = MutableStateFlow<RestSuggestion?>(null)
    val restStop: StateFlow<RestSuggestion?> = _restStop.asStateFlow()

    private val _summary = MutableStateFlow<TripRecord?>(null)

    /** Bilan du trajet qui vient de se terminer (affiché sur la carte d'arrivée). */
    val summary: StateFlow<TripRecord?> = _summary.asStateFlow()

    /** Appelé toutes les 10 s pendant le guidage. */
    suspend fun checkRest(active: NavigationState.Active) {
        val speed = active.progress?.speedKmh ?: 0
        val hour = java.time.Instant.ofEpochMilli(clock()).atZone(java.time.ZoneId.systemDefault()).hour
        val due = reminder.check(
            clock(),
            moving = speed > MOVING_KMH,
            onFerry = onFerry(active),
            night = hour < NIGHT_END_HOUR,
        )
        if (!due) return
        _restStop.value = RestSuggestion(restAreaAhead(active))
    }

    /** « Y aller » : l'aire devient une étape ; « Plus tard » : nouveau rappel dans 20 min. */
    fun answerRest(accept: Boolean): RankedPoi? {
        val suggestion = _restStop.value ?: return null
        _restStop.value = null
        return if (accept) {
            reminder.accepted(clock())
            suggestion.area
        } else {
            reminder.snooze(clock())
            null
        }
    }

    fun onTripEnded(record: TripRecord?, arrived: Boolean) {
        reminder.reset()
        _restStop.value = null
        _summary.value = record.takeIf { arrived }
    }

    fun clearSummary() {
        _summary.value = null
    }

    /** Sur un ferry : la dernière manœuvre passée est l'embarquement. */
    private fun onFerry(active: NavigationState.Active): Boolean {
        val next = active.progress?.nextManeuverIndex ?: return false
        return active.route.maneuvers.getOrNull(next - 1)?.type == com.masar.data.routing.ManeuverType.FERRY
    }

    private suspend fun restAreaAhead(active: NavigationState.Active): RankedPoi? {
        val geometry = active.route.geometry
        val along = active.progress?.distanceAlongMeters ?: 0.0
        val line = geometry.sample(along, along + REST_LOOKAHEAD_M, SAMPLE_STEP_M)
        val found = (container.places.alongLine(PoiCategory.REST_AREA, line, REST_RADIUS_M) as? Outcome.Success)
            ?.value ?: return null
        return PlaceRanking.alongRoute(found, geometry, along, LocalDateTime.now())
            .filter { (it.aheadMeters ?: 0.0) > MIN_AHEAD_M }
            .minByOrNull { it.aheadMeters ?: Double.MAX_VALUE }
    }

    /** Météo aux points du trajet où je passerai (plus de points pour un long trajet). */
    suspend fun weather(route: Route, departureEpochSeconds: Long = clock() / MS_PER_SECOND): RouteWeather? {
        val count = (route.distanceMeters / WEATHER_SPACING_M).toInt().coerceIn(1, MAX_WEATHER_POINTS)
        val points = (1..count).map { i ->
            val fraction = i.toDouble() / count
            route.geometry.pointAt(route.geometry.lengthMeters * fraction) to
                departureEpochSeconds + (route.durationSeconds * fraction).toLong()
        }
        return runCatching { container.weather.along(points) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            .getOrNull()
    }

    /** Cartes et lieux hors ligne des régions traversées qui manquent encore. */
    fun downloadFor(route: Route): RouteDownload {
        val geometry = route.geometry
        val samples = geometry.sample(0.0, geometry.lengthMeters, DOWNLOAD_SAMPLE_M)
        return RouteDownloads.missing(
            samples,
            container.basemaps.catalog.value,
            container.basemaps.installed.value,
            container.offlinePacks.catalog.value,
            container.offlinePacks.installed.value,
        )
    }

    suspend fun reportMapError(point: GeoPoint, text: String): Boolean = container.mapErrors.report(point, text)

    private companion object {
        const val MOVING_KMH = 10
        const val NIGHT_END_HOUR = 6
        const val REST_LOOKAHEAD_M = 40_000.0
        const val SAMPLE_STEP_M = 1_500.0
        const val REST_RADIUS_M = 1_000
        const val MIN_AHEAD_M = 500.0
        const val WEATHER_SPACING_M = 60_000.0
        const val MAX_WEATHER_POINTS = 6
        const val DOWNLOAD_SAMPLE_M = 5_000.0
        const val MS_PER_SECOND = 1_000L
    }
}
