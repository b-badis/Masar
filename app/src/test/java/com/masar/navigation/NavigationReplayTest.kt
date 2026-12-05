package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trajets rejoués de bout en bout (filtre de Kalman puis suivi de l'itinéraire), entièrement inventés :
 * une ligne droite fictive sur l'équateur, du bruit GPS tiré au hasard avec une graine fixe. Aucune trace
 * réelle n'est utilisée ni enregistrée ici.
 */
class NavigationReplayTest {

    private val metersPerDegree = 111_320.0

    /** Ligne droite de 3 km vers l'est, un point tous les 100 m. */
    private val route: Route = run {
        val points = (0..30).map { GeoPoint(0.0, it * 100.0 / metersPerDegree) }
        fun maneuver(type: ManeuverType, index: Int) = Maneuver(
            type = type, instruction = type.name, verbalAlert = null, verbalPre = null, streetName = "Route fictive",
            lengthMeters = 0.0, durationSeconds = if (index == 0) 200.0 else 0.0, beginShapeIndex = index,
            roundaboutExit = null,
        )
        Route(
            geometry = RouteGeometry(points),
            maneuvers = listOf(maneuver(ManeuverType.DEPART, 0), maneuver(ManeuverType.DESTINATION, 30)),
            distanceMeters = 3_000.0,
            durationSeconds = 200.0,
            hasTolls = false,
            hasHighways = false,
            hasFerries = false,
            encodedShape = Polyline.encode(points),
        )
    }

    /** Une position simulée : vraie position (m, est/nord), précision annoncée, vitesse et cap réels. */
    private data class Sample(
        val timeMs: Long,
        val east: Double,
        val north: Double,
        val accuracy: Float = 4f,
        val speed: Double,
        val bearing: Double = 90.0,
    )

    private class Result(val progresses: List<RouteProgress>, val rerouteAtMs: Long?)

    private fun Random.gaussian(): Double {
        val u = nextDouble().coerceAtLeast(1e-9)
        return sqrt(-2 * ln(u)) * cos(2 * Math.PI * nextDouble())
    }

    /** Rejoue [samples] : bruit proportionnel à la précision annoncée, puis filtre et suivi comme dans l'appli. */
    private fun replay(samples: List<Sample>, seed: Int = 11): Result {
        val random = Random(seed)
        val filter = PositionFilter()
        val tracker = RouteProgressTracker(route)
        val progresses = mutableListOf<RouteProgress>()
        var rerouteAt: Long? = null
        samples.forEach { s ->
            val sigma = s.accuracy / 1.5
            val raw = NavigationFix(
                position = GeoPoint(
                    (s.north + random.gaussian() * sigma) / metersPerDegree,
                    (s.east + random.gaussian() * sigma) / metersPerDegree,
                ),
                accuracyMeters = s.accuracy,
                speedMetersPerSecond = (s.speed + random.gaussian() * 0.3).coerceAtLeast(0.0).toFloat(),
                bearingDegrees = if (s.speed > 1) (s.bearing + random.gaussian() * 3).toFloat() else null,
                speedAccuracyMps = 0.5f,
                bearingAccuracyDegrees = 5f,
            )
            val f = filter.update(raw, s.timeMs)
            val fix = raw.copy(
                position = f.position,
                speedMetersPerSecond = f.speedMps?.toFloat(),
                bearingDegrees = f.bearingDegrees,
            )
            progresses += tracker.update(fix)
            if (tracker.needsReroute && rerouteAt == null) rerouteAt = s.timeMs
        }
        return Result(progresses, rerouteAt)
    }

    /** Roulé tout droit à [speed] m/s, 2 positions par seconde, sur [seconds] secondes. */
    private fun straight(speed: Double, seconds: Int, startMs: Long = 0, startEast: Double = 0.0, north: Double = 0.0) =
        (0 until seconds * 2).map { i ->
            val t = i * 500L
            Sample(startMs + t, startEast + speed * t / 1000.0, north, speed = speed)
        }

    @Test
    fun `normal drive stays on route, moves forward and arrives`() {
        val result = replay(straight(speed = 14.0, seconds = 214))
        assertTrue(
            "hors itinéraire : ${result.progresses.indexOfFirst {
                it.isOffRoute
            }}",
            result.progresses.none { it.isOffRoute },
        )
        assertTrue(result.rerouteAtMs == null)
        result.progresses.zipWithNext().forEach { (a, b) ->
            assertTrue(
                "recul ${a.distanceAlongMeters} → ${b.distanceAlongMeters}",
                b.distanceAlongMeters >= a.distanceAlongMeters - 1,
            )
        }
        assertTrue("arrivée : ${result.progresses.last()}", result.progresses.last().hasArrived)
    }

    @Test
    fun `stop and go with poor indoor-like fixes never reroutes`() {
        val samples = buildList {
            addAll(straight(speed = 10.0, seconds = 30))
            // Arrêt 2 min près d'immeubles : positions Wi-Fi à 200 m de précision, très dispersées.
            (0 until 240).forEach { i -> add(Sample(30_000L + i * 500, 300.0, 0.0, accuracy = 200f, speed = 0.0)) }
            addAll(straight(speed = 10.0, seconds = 60, startMs = 150_000, startEast = 300.0))
        }
        assertTrue(replay(samples).rerouteAtMs == null)
    }

    @Test
    fun `a parallel road at a constant 15 m offset is not a detour`() {
        val result = replay(straight(speed = 15.0, seconds = 150, north = 15.0))
        assertTrue(result.rerouteAtMs == null)
    }

    @Test
    fun `missed exit drifting away at 15 degrees reroutes within 8 seconds`() {
        val speed = 20.0
        val angle = Math.toRadians(15.0)
        val samples = buildList {
            addAll(straight(speed = speed, seconds = 40))
            val east0 = speed * 40
            (1..40).forEach { i ->
                val d = speed * i * 0.5
                add(Sample(40_000L + i * 500, east0 + d * cos(angle), -d * sin(angle), speed = speed, bearing = 105.0))
            }
        }
        val reroute = replay(samples).rerouteAtMs
        assertTrue("recalcul à $reroute ms", reroute != null && reroute in 40_000..48_000)
    }

    @Test
    fun `u-turn reroutes quickly`() {
        val samples = buildList {
            addAll(straight(speed = 12.0, seconds = 40))
            val east0 = 12.0 * 40
            // Demi-tour sur la chaussée d'en face, à 10 m du tracé.
            (1..20).forEach { i ->
                add(Sample(40_000L + i * 500, east0 - 12.0 * i * 0.5, 10.0, speed = 12.0, bearing = 270.0))
            }
        }
        val reroute = replay(samples).rerouteAtMs
        assertTrue("recalcul à $reroute ms", reroute != null && reroute <= 47_000)
    }

    @Test
    fun `tunnel gap then a fix far ahead jumps forward without reroute`() {
        val samples = straight(speed = 20.0, seconds = 30) +
            straight(speed = 20.0, seconds = 30, startMs = 60_000, startEast = 20.0 * 60)
        val result = replay(samples)
        assertTrue(result.rerouteAtMs == null)
        assertTrue(result.progresses.last().distanceAlongMeters > 1_700)
    }

    @Test
    fun `a single 80 m bounce does not reroute`() {
        val samples = straight(speed = 12.0, seconds = 120).mapIndexed { i, s ->
            if (i == 100) s.copy(north = 80.0, accuracy = 12f) else s
        }
        val result = replay(samples)
        assertTrue(result.rerouteAtMs == null)
        assertFalse(result.progresses.drop(110).any { it.isOffRoute })
    }
}
