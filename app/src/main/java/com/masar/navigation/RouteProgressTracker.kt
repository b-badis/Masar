package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.routing.Route

/** Position brute reçue du GPS. */
data class NavigationFix(
    val position: GeoPoint,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float?,
    val bearingDegrees: Float?,
    /** Incertitude de la vitesse Doppler (m/s), quand le GPS la donne. */
    val speedAccuracyMps: Float? = null,
    /** Incertitude du cap (degrés), quand le GPS la donne. */
    val bearingAccuracyDegrees: Float? = null,
    /** Cap donné par le gyroscope recalé sur le GPS ([HeadingFusion]), quand il est connu. */
    val fusedBearingDegrees: Float? = null,
    /** Horloge monotone de la position (ms), pour repérer les sauts impossibles (reflets entre immeubles). */
    val timeMs: Long? = null,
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
    /** Position estimée douteuse : le gyroscope montre que la voiture a pu prendre une autre branche. */
    val isUncertain: Boolean = false,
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
    private var lastAlong = -1.0
    private var shownBearing: Float? = null

    /** Derniers écarts au tracé (m) de positions fiables en roulant : détecte une bretelle qui s'éloigne. */
    private val recentOffsets = ArrayDeque<Double>()

    /** Positions hors tracé à attendre avant de recalculer (plus en ville, où le GPS se décale). */
    private var fixesBeforeReroute = OFF_ROUTE_FIXES_BEFORE_REROUTE
    private val urban = UrbanGps()

    val needsReroute: Boolean get() = offRouteCount >= fixesBeforeReroute

    fun resetOffRoute() {
        offRouteCount = 0
        recentOffsets.clear()
    }

    fun update(fix: NavigationFix): RouteProgress {
        var projection = geometry.project(fix.position, fromSegment = lastSegment - 1, lookAheadSegments = LOOK_AHEAD)
        if (projection.offRouteMeters > LOCAL_SEARCH_LIMIT_METERS) {
            // Après une perte de signal (tunnel…), on recherche sur tout le tracé.
            val global = geometry.project(fix.position)
            if (global.offRouteMeters < projection.offRouteMeters) projection = global
        }
        lastSegment = projection.segmentIndex

        val isOffRoute = checkOffRoute(projection, fix)
        when {
            isOffRoute && fix.accuracyMeters <= MAX_RELIABLE_ACCURACY_METERS -> offRouteCount++
            projection.offRouteMeters < BACK_ON_ROUTE_METERS -> offRouteCount = 0
        }

        // Bruit du GPS : sur l'itinéraire, la position ne recule jamais de quelques mètres (la flèche tremblerait).
        val measured = projection.distanceAlongMeters
        val along = if (isOffRoute) measured else withoutJitter(measured)
        lastAlong = along
        val point = if (along == measured) projection.point else geometry.pointAt(along)
        val next = nextManeuverIndex(along)
        val distanceToNext = (maneuverDistances.getOrElse(next) { geometry.lengthMeters } - along).coerceAtLeast(0.0)
        val remaining = (geometry.lengthMeters - along).coerceAtLeast(0.0)

        return RouteProgress(
            position = if (isOffRoute) fix.position else point,
            // Sur l'itinéraire : le cap de la route (stable, même au pas) ; sinon celui du GPS, ou du gyroscope
            // au pas et au démarrage, quand le cap du GPS manque ou tourne au hasard.
            bearingDegrees = steadyBearing(
                if (isOffRoute) displayBearing(fix) else routeBearing(along) ?: displayBearing(fix),
                fix,
                isOffRoute,
            ),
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
        lastAlong = along
        val next = nextManeuverIndex(along)
        val remaining = (geometry.lengthMeters - along).coerceAtLeast(0.0)
        return lastProgress.copy(
            position = point,
            bearingDegrees = routeBearing(along) ?: lastProgress.bearingDegrees,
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

    /**
     * Hors itinéraire ? La distance au tracé ne suffit pas : une bretelle manquée ou une rue parallèle s'écartent
     * dans une autre direction (seuil plus court), une position peu précise demande plus de marge, et rouler à
     * contresens du tracé (chaussée d'en face, demi-tour) compte comme une sortie.
     */
    private fun isOffRoute(projection: com.masar.core.geo.Projection, fix: NavigationFix): Boolean {
        val margin = maxOf(
            OFF_ROUTE_METERS,
            fix.accuracyMeters.toDouble().coerceAtMost(MAX_MARGIN_METERS) * ACCURACY_MARGIN,
        )
        // Sans cap GPS (signal faible), le cap du gyroscope recalé sur le GPS confirme un écart de direction.
        val bearing = fix.bearingDegrees ?: fix.fusedBearingDegrees
        val moving = (fix.speedMetersPerSecond ?: 0f) >= HEADING_MIN_MPS
        if (bearing == null || !moving) {
            recentOffsets.clear()
            return projection.offRouteMeters > margin
        }
        val segment = projection.segmentIndex.coerceAtMost(geometry.points.size - 2)
        val road = com.masar.core.geo.GeoMath.bearingDegrees(geometry.points[segment], geometry.points[segment + 1])
        val gap = angleBetween(bearing.toDouble(), road)
        val drifting = isDrifting(projection.offRouteMeters, fix, gap)
        return when {
            gap > WRONG_WAY_DEGREES && projection.offRouteMeters > WRONG_WAY_MIN_METERS -> true
            gap > DIVERGING_DEGREES -> projection.offRouteMeters > DIVERGING_OFF_ROUTE_METERS
            drifting -> true
            else -> projection.offRouteMeters > margin
        }
    }

    /**
     * Bretelle manquée ou route parallèle qui s'éloigne en biais : l'écart au tracé grandit à chaque position
     * (8 m au moins sur les 4 dernières), dépasse déjà 20 m, et le cap diffère de celui de la route. Une route
     * parallèle à écart constant ou le simple bruit du GPS ne déclenchent rien.
     */
    private fun isDrifting(offset: Double, fix: NavigationFix, gap: Double): Boolean {
        if (fix.accuracyMeters > DRIFT_MAX_ACCURACY_METERS) {
            recentOffsets.clear()
            return false
        }
        recentOffsets.addLast(offset)
        while (recentOffsets.size > DRIFT_FIXES + 1) recentOffsets.removeFirst()
        if (recentOffsets.size <= DRIFT_FIXES) return false
        val growing = recentOffsets.zipWithNext().all { (a, b) -> b > a }
        val growth = recentOffsets.last() - recentOffsets.first()
        return growing && growth >= DRIFT_GROWTH_METERS && offset > DRIFT_MIN_METERS && gap >= DRIFT_MIN_DEGREES
    }

    private fun displayBearing(fix: NavigationFix): Float? {
        val slow = (fix.speedMetersPerSecond ?: 0f) < HEADING_MIN_MPS
        return if (fix.bearingDegrees == null ||
            slow
        ) {
            fix.fusedBearingDegrees ?: fix.bearingDegrees
        } else {
            fix.bearingDegrees
        }
    }

    /**
     * À l'arrêt (moins de 5 km/h), le cap affiché ne bouge plus : le GPS donne alors des caps au hasard, et un
     * léger bruit de position près d'un virage fait passer le point de visée avant ou après le coin. Sans cela,
     * la carte pivotait sans raison au feu rouge.
     */
    private fun steadyBearing(bearing: Float?, fix: NavigationFix, offRoute: Boolean): Float? {
        val still = (fix.speedMetersPerSecond ?: 0f) < STILL_MPS
        // Le gyroscope, lui, ne bouge pas à l'arrêt et suit les vrais virages au pas (parking) : on le garde.
        val gyro = fix.fusedBearingDegrees?.takeIf { offRoute }
        val shown = if (still) gyro ?: shownBearing ?: bearing else bearing
        shownBearing = shown
        return shown
    }

    /** Cap de la route à [along] (degrés). */
    fun roadBearingAt(along: Double): Float? = routeBearing(along.coerceIn(0.0, geometry.lengthMeters))

    /** Juste après une manœuvre du tracé (embranchement, sortie, intersection) : la voiture a pu s'y tromper. */
    fun isNearBranch(along: Double): Boolean = maneuverDistances.indices
        .filter { it in 1 until maneuverDistances.lastIndex }
        .any { along - maneuverDistances[it] in -BRANCH_BEFORE_METERS..BRANCH_AFTER_METERS }

    /**
     * Sortie d'itinéraire, GPS des villes compris : un saut impossible (reflet du signal sur les immeubles)
     * n'en est pas une, et un décalage imprécis le long de la route demande plus de positions avant de recalculer.
     */
    private fun checkOffRoute(projection: com.masar.core.geo.Projection, fix: NavigationFix): Boolean {
        if (!urban.plausible(fix)) {
            com.masar.core.crash.DiagnosticLog.count("saut du GPS ignoré")
            return false
        }
        val off = isOffRoute(projection, fix)
        if (off) fixesBeforeReroute = urban.fixesBeforeReroute(fix, projection.offRouteMeters, roadGap(projection, fix))
        return off
    }

    /** Écart (°) entre le cap mesuré et celui de la route au point projeté, ou null sans cap. */
    private fun roadGap(projection: com.masar.core.geo.Projection, fix: NavigationFix): Double? {
        val bearing = fix.bearingDegrees ?: fix.fusedBearingDegrees ?: return null
        val segment = projection.segmentIndex.coerceAtMost(geometry.points.size - 2)
        if (segment < 0) return null
        val road = com.masar.core.geo.GeoMath.bearingDegrees(geometry.points[segment], geometry.points[segment + 1])
        return angleBetween(bearing.toDouble(), road)
    }

    private fun angleBetween(a: Double, b: Double): Double {
        val d = kotlin.math.abs(a - b) % FULL_CIRCLE
        return if (d > FULL_CIRCLE / 2) FULL_CIRCLE - d else d
    }

    private fun withoutJitter(measured: Double): Double {
        val back = lastAlong - measured
        return if (back > 0 && back < BACKWARD_JITTER_METERS) lastAlong else measured
    }

    /** Cap de la route un peu devant [along] (lissé sur 20 m, pour ne pas suivre chaque petit coude). */
    private fun routeBearing(along: Double): Float? {
        val from = geometry.pointAt(along)
        val to = geometry.pointAt((along + BEARING_LOOKAHEAD_METERS).coerceAtMost(geometry.lengthMeters))
        if (from == to) return null
        return com.masar.core.geo.GeoMath.bearingDegrees(from, to).toFloat()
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
        const val BACKWARD_JITTER_METERS = 15.0
        const val MAX_MARGIN_METERS = 60.0
        const val ACCURACY_MARGIN = 1.5
        const val HEADING_MIN_MPS = 5f
        const val STILL_MPS = 1.4f
        const val WRONG_WAY_DEGREES = 120.0
        const val WRONG_WAY_MIN_METERS = 8.0
        const val DIVERGING_DEGREES = 35.0
        const val DIVERGING_OFF_ROUTE_METERS = 30.0
        const val BRANCH_BEFORE_METERS = 30.0
        const val BRANCH_AFTER_METERS = 300.0
        const val DRIFT_FIXES = 4
        const val DRIFT_GROWTH_METERS = 8.0
        const val DRIFT_MIN_METERS = 20.0
        const val DRIFT_MIN_DEGREES = 8.0
        const val DRIFT_MAX_ACCURACY_METERS = 20f
        const val FULL_CIRCLE = 360.0
        const val BEARING_LOOKAHEAD_METERS = 20.0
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
