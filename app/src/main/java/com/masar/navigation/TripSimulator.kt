package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Scénarios d'essai sans conduire (Réglages › Outils de test). */
enum class SimulationScenario { NORMAL, TUNNEL, MISSED_EXIT, TRAFFIC_JAM }

/** Position simulée ; [signal] faux : pas de GPS (tunnel), aucune position n'est envoyée. */
data class SimulatedFix(
    val position: GeoPoint,
    val speedMps: Double,
    val bearingDegrees: Double,
    val accuracyMeters: Float,
    val signal: Boolean,
)

/**
 * Faux GPS qui roule le long de l'itinéraire réellement calculé (logique pure, testée) : bruit réaliste,
 * tunnel sans signal, sortie manquée (on continue tout droit, puis on suit le nouvel itinéraire), bouchon.
 * Tout est inventé à partir de l'itinéraire : aucune trace réelle n'est utilisée ni enregistrée.
 */
class TripSimulator(private val scenario: SimulationScenario, seed: Int = SEED) {
    private val random = Random(seed)
    private var geometry: RouteGeometry? = null
    private var along = 0.0
    private var position: GeoPoint? = null
    private var bearing = 0.0

    /** Sortie manquée : distance restant à parcourir tout droit, et déjà faite. */
    private var detourLeft = 0.0
    private var detourDone = false
    private var tunnelFrom = 0.0
    private var tunnelTo = 0.0
    private var jamFrom = 0.0
    private var jamTo = 0.0
    private var speed = 0.0

    var finished = false
        private set

    fun step(route: Route, dtSeconds: Double): SimulatedFix {
        val geo = route.geometry
        if (geometry !== geo) onNewRoute(route)
        val length = geo.lengthMeters
        if (detourLeft > 0) return driveStraight(dtSeconds)
        val target = targetSpeed(route)
        speed += (target - speed).coerceIn(-MAX_DECEL * dtSeconds, MAX_ACCEL * dtSeconds)
        along = (along + speed * dtSeconds).coerceAtMost(length)
        if (scenario == SimulationScenario.MISSED_EXIT && !detourDone && along >= missedManeuverAt(route)) {
            detourLeft = DETOUR_METERS
            detourDone = true
            bearing = roadBearing(geo, along - BEARING_SPAN_M)
        } else {
            bearing = roadBearing(geo, along)
        }
        val point = geo.pointAt(along)
        position = point
        if (along >= length - END_METERS) finished = true
        return fix(point, signal = scenario != SimulationScenario.TUNNEL || along !in tunnelFrom..tunnelTo)
    }

    private fun onNewRoute(route: Route) {
        val geo = route.geometry
        geometry = geo
        along = position?.let { geo.project(it).distanceAlongMeters } ?: 0.0
        val length = geo.lengthMeters
        val cumulative = geo.cumulativeMeters
        // Le vrai tunnel de l'itinéraire s'il y en a un, sinon 600 m vers 40 % du trajet.
        val tunnel = route.tunnels.firstOrNull { cumulative[it.beginIndex] > along }
        tunnelFrom = tunnel?.let { cumulative[it.beginIndex] } ?: (along + (length - along) * TUNNEL_SHARE)
        tunnelTo = tunnel?.let { cumulative[it.endIndex.coerceAtMost(cumulative.lastIndex)] } ?: (tunnelFrom + TUNNEL_M)
        jamFrom = along + (length - along) * JAM_SHARE
        jamTo = jamFrom + JAM_M
    }

    private fun targetSpeed(route: Route): Double {
        if (scenario == SimulationScenario.TRAFFIC_JAM && along in jamFrom..jamTo) return JAM_SPEED
        val average = if (route.durationSeconds > 0) route.distanceMeters / route.durationSeconds else CITY_SPEED
        return average.coerceIn(MIN_SPEED, MAX_SPEED)
    }

    /** Première manœuvre à plus de 300 m (hors départ et arrivée) : celle que l'on « rate ». */
    private fun missedManeuverAt(route: Route): Double {
        val cumulative = route.geometry.cumulativeMeters
        return route.maneuvers
            .filter { it.type != ManeuverType.DEPART && it.type != ManeuverType.DESTINATION }
            .map { cumulative[it.beginShapeIndex.coerceIn(0, cumulative.lastIndex)] }
            .firstOrNull { it > MISSED_MIN_M }
            ?: Double.MAX_VALUE
    }

    private fun driveStraight(dtSeconds: Double): SimulatedFix {
        val step = speed * dtSeconds
        detourLeft -= step
        val from = position ?: return fix(GeoPoint(0.0, 0.0), signal = false)
        val point = offset(from, bearing, step)
        position = point
        // Fin du détour : on rejoint l'itinéraire courant (le nouvel itinéraire si un recalcul a eu lieu).
        if (detourLeft <= 0) geometry = null
        return fix(point, signal = true)
    }

    private fun fix(point: GeoPoint, signal: Boolean): SimulatedFix {
        val noisy = offset(offset(point, 0.0, gaussian() * NOISE_M), DEGREES_EAST, gaussian() * NOISE_M)
        return SimulatedFix(
            position = noisy,
            speedMps = (speed + gaussian() * SPEED_NOISE).coerceAtLeast(0.0),
            bearingDegrees = (bearing + gaussian() * BEARING_NOISE + FULL_CIRCLE) % FULL_CIRCLE,
            accuracyMeters = ACCURACY_M,
            signal = signal,
        )
    }

    private fun roadBearing(geo: RouteGeometry, at: Double): Double {
        val from = geo.pointAt(at.coerceIn(0.0, geo.lengthMeters))
        val to = geo.pointAt((at + BEARING_SPAN_M).coerceAtMost(geo.lengthMeters))
        return if (from == to) bearing else GeoMath.bearingDegrees(from, to)
    }

    private fun gaussian(): Double {
        val u = random.nextDouble().coerceAtLeast(MIN_UNIFORM)
        return sqrt(MINUS_TWO * ln(u)) * cos(TWO_PI * random.nextDouble())
    }

    private companion object {
        const val SEED = 2024
        const val MINUS_TWO = -2.0
        const val TWO_PI = 2 * Math.PI
        const val METERS_PER_DEGREE = 111_320.0
        const val FULL_CIRCLE = 360.0
        const val DEGREES_EAST = 90.0
        const val MIN_UNIFORM = 1e-9
        const val NOISE_M = 2.5
        const val SPEED_NOISE = 0.3
        const val BEARING_NOISE = 3.0
        const val ACCURACY_M = 4f
        const val MAX_ACCEL = 2.0
        const val MAX_DECEL = 3.0
        const val CITY_SPEED = 12.0
        const val MIN_SPEED = 8.0
        const val MAX_SPEED = 30.0
        const val JAM_SPEED = 2.0
        const val JAM_SHARE = 0.3
        const val JAM_M = 400.0
        const val TUNNEL_SHARE = 0.4
        const val TUNNEL_M = 600.0
        const val DETOUR_METERS = 400.0
        const val MISSED_MIN_M = 300.0
        const val BEARING_SPAN_M = 20.0
        const val END_METERS = 5.0

        fun offset(from: GeoPoint, bearingDegrees: Double, meters: Double): GeoPoint {
            val rad = Math.toRadians(bearingDegrees)
            val north = meters * cos(rad)
            val east = meters * sin(rad)
            return GeoPoint(
                from.latitude + north / METERS_PER_DEGREE,
                from.longitude + east / (METERS_PER_DEGREE * cos(Math.toRadians(from.latitude))),
            )
        }
    }
}
