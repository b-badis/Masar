package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.routing.Route

/** Position brute reçue du GPS. */
data class NavigationFix(
    val position: GeoPoint,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float?,
    val bearingDegrees: Float?,
)

data class RouteProgress(
    /** Position recalée sur l'itinéraire (ou position brute si hors itinéraire). */
    val position: GeoPoint,
    val bearingDegrees: Float?,
    val shapeIndex: Int,
    val nextManeuverIndex: Int,
    val distanceToNextManeuverMeters: Double,
    val remainingDistanceMeters: Double,
    val remainingSeconds: Double,
    val speedKmh: Int?,
    val isOffRoute: Boolean,
    val hasArrived: Boolean,
    /** Distance parcourue depuis le début du tracé (m). */
    val distanceAlongMeters: Double = 0.0,
    /** Position estimée (perte du signal GPS, tunnel) plutôt que mesurée. */
    val isEstimated: Boolean = false,
)

/**
 * Suit la progression le long d'un itinéraire (logique pure, sans Android : testée unitairement).
 * Décide aussi quand un recalcul est nécessaire : plusieurs positions fiables consécutives loin du tracé.
 */
class RouteProgressTracker(val route: Route) {

    private val geometry = route.geometry
    private val maneuverDistances = route.maneuvers.map { geometry.cumulativeMeters[it.beginShapeIndex] }
    private var lastSegment = 0
    private var offRouteCount = 0

    val needsReroute: Boolean get() = offRouteCount >= OFF_ROUTE_FIXES_BEFORE_REROUTE

    fun resetOffRoute() {
        offRouteCount = 0
    }

    fun update(fix: NavigationFix): RouteProgress {
        var projection = geometry.project(fix.position, fromSegment = lastSegment - 1, lookAheadSegments = LOOK_AHEAD)
        if (projection.offRouteMeters > LOCAL_SEARCH_LIMIT_METERS) {
            // Après une perte de signal (tunnel…), on recherche sur tout le tracé.
            val global = geometry.project(fix.position)
            if (global.offRouteMeters < projection.offRouteMeters) projection = global
        }
        lastSegment = projection.segmentIndex

        val isOffRoute = projection.offRouteMeters > OFF_ROUTE_METERS
        when {
            isOffRoute && fix.accuracyMeters <= MAX_RELIABLE_ACCURACY_METERS -> offRouteCount++
            projection.offRouteMeters < BACK_ON_ROUTE_METERS -> offRouteCount = 0
        }

        val along = projection.distanceAlongMeters
        val next = nextManeuverIndex(along)
        val distanceToNext = (maneuverDistances.getOrElse(next) { geometry.lengthMeters } - along).coerceAtLeast(0.0)
        val remaining = (geometry.lengthMeters - along).coerceAtLeast(0.0)

        return RouteProgress(
            position = if (isOffRoute) fix.position else projection.point,
            bearingDegrees = fix.bearingDegrees,
            shapeIndex = projection.segmentIndex,
            nextManeuverIndex = next,
            distanceToNextManeuverMeters = distanceToNext,
            remainingDistanceMeters = remaining,
            remainingSeconds = remainingSeconds(along, next),
            speedKmh = fix.speedMetersPerSecond?.let { (it * MPS_TO_KMH).toInt() },
            isOffRoute = isOffRoute,
            hasArrived = !isOffRoute && remaining < ARRIVAL_METERS,
            distanceAlongMeters = along,
        )
    }

    /**
     * Navigation à l'estime (FEATURES H1) : sans GPS, on avance le long du tracé à la dernière vitesse connue.
     * Aucune décision de recalcul n'est prise sur une position estimée.
     */
    fun estimate(lastProgress: RouteProgress, elapsedSeconds: Double, speedMetersPerSecond: Double): RouteProgress =
        estimateAt(lastProgress, lastProgress.distanceAlongMeters + speedMetersPerSecond * elapsedSeconds)

    /** Position estimée à une distance donnée le long du tracé (navigation à l'estime, balises de tunnel). */
    fun estimateAt(lastProgress: RouteProgress, alongMeters: Double): RouteProgress {
        val along = alongMeters.coerceIn(0.0, geometry.lengthMeters)
        val point = geometry.pointAt(along)
        val segment = geometry.cumulativeMeters.indexOfFirst { it > along }.let { if (it <= 0) 0 else it - 1 }
        lastSegment = segment
        val next = nextManeuverIndex(along)
        val remaining = (geometry.lengthMeters - along).coerceAtLeast(0.0)
        return lastProgress.copy(
            position = point,
            shapeIndex = segment,
            nextManeuverIndex = next,
            distanceToNextManeuverMeters =
            (maneuverDistances.getOrElse(next) { geometry.lengthMeters } - along).coerceAtLeast(0.0),
            remainingDistanceMeters = remaining,
            remainingSeconds = remainingSeconds(along, next),
            isOffRoute = false,
            hasArrived = remaining < ARRIVAL_METERS,
            distanceAlongMeters = along,
            isEstimated = true,
        )
    }

    private fun nextManeuverIndex(along: Double): Int {
        for (i in 1 until maneuverDistances.size) {
            if (maneuverDistances[i] > along + PASSED_TOLERANCE_METERS) return i
        }
        return (maneuverDistances.size - 1).coerceAtLeast(0)
    }

    /** Temps restant : fraction de la manœuvre en cours + durée des suivantes (durées estimées par Valhalla). */
    private fun remainingSeconds(along: Double, next: Int): Double {
        val maneuvers = route.maneuvers
        if (maneuvers.isEmpty()) return 0.0
        val current = (next - 1).coerceAtLeast(0)
        val currentStart = maneuverDistances[current]
        val currentEnd = maneuverDistances.getOrElse(next) { geometry.lengthMeters }
        val span = (currentEnd - currentStart).coerceAtLeast(1.0)
        val fraction = ((currentEnd - along) / span).coerceIn(0.0, 1.0)
        val following = if (next > current) maneuvers.drop(next).sumOf { it.durationSeconds } else 0.0
        return maneuvers[current].durationSeconds * fraction + following
    }

    private companion object {
        const val LOOK_AHEAD = 60
        const val LOCAL_SEARCH_LIMIT_METERS = 40.0
        const val OFF_ROUTE_METERS = 50.0
        const val BACK_ON_ROUTE_METERS = 30.0
        const val MAX_RELIABLE_ACCURACY_METERS = 40f
        const val OFF_ROUTE_FIXES_BEFORE_REROUTE = 3
        const val ARRIVAL_METERS = 25.0
        const val PASSED_TOLERANCE_METERS = 3.0
        const val MPS_TO_KMH = 3.6f
    }
}
