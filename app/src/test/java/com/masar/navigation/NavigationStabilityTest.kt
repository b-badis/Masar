package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.location.GpsTrace
import com.masar.data.location.TracePoint
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Suivi de la position sur un trajet simulé : bruit GPS réaliste, rebond sur un immeuble, contresens. */
class NavigationStabilityTest {

    private val metersPerDegree = 111_320.0

    /** Trajet vers l'est le long du tracé de test, à 10 m/s, 2 positions par seconde, bruit de 5 m. */
    private fun noisyTrace(seed: Int = 7, outlierAt: Int? = null): List<Pair<Long, NavigationFix>> {
        val random = Random(seed)
        return (0 until 160).map { i ->
            val t = i * 500L
            val trueMeters = 10.0 * t / 1000.0
            var north = random.nextGaussian() * 5.0
            val east = trueMeters + random.nextGaussian() * 5.0
            if (i == outlierAt) north += 80.0
            t to NavigationFix(
                position = GeoPoint(north / metersPerDegree, east / (metersPerDegree * cos(0.0))),
                accuracyMeters = if (i == outlierAt) 12f else 5f,
                speedMetersPerSecond = (10.0 + random.nextGaussian() * 0.3).toFloat(),
                bearingDegrees = (90.0 + random.nextGaussian() * 4.0).toFloat(),
            )
        }
    }

    private fun Random.nextGaussian(): Double {
        // Box-Muller : suffisant pour simuler le bruit du GPS.
        val u = nextDouble().coerceAtLeast(1e-9)
        val v = nextDouble()
        return sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * v)
    }

    @Test
    fun `kalman filter reduces gps noise`() {
        val filter = PositionFilter()
        var rawError = 0.0
        var filteredError = 0.0
        noisyTrace().forEachIndexed { i, (t, fix) ->
            val truth = GeoPoint(0.0, 10.0 * t / 1000.0 / metersPerDegree)
            val filtered = filter.update(fix, t)
            if (i > 10) {
                rawError += GeoMath.distanceMeters(fix.position, truth).let { it * it }
                filteredError += GeoMath.distanceMeters(filtered.position, truth).let { it * it }
            }
        }
        assertTrue("lissé : $filteredError, brut : $rawError", filteredError < rawError * 0.6)
    }

    @Test
    fun `a single bounced position barely moves the filtered position`() {
        val filter = PositionFilter()
        var worst = 0.0
        noisyTrace(outlierAt = 60).forEach { (t, fix) ->
            val filtered = filter.update(fix, t)
            val truth = GeoPoint(0.0, 10.0 * t / 1000.0 / metersPerDegree)
            worst = maxOf(worst, GeoMath.distanceMeters(filtered.position, truth))
        }
        assertTrue("écart maximal $worst m", worst < 35.0)
    }

    @Test
    fun `replayed trip never moves backwards and never asks for a reroute`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val filter = PositionFilter()
        var previous = -1.0
        noisyTrace(seed = 3, outlierAt = 40).forEach { (t, raw) ->
            val f = filter.update(raw, t)
            val fix = raw.copy(
                position = f.position,
                speedMetersPerSecond = f.speedMps?.toFloat(),
                bearingDegrees = f.bearingDegrees,
            )
            val progress = tracker.update(fix)
            if (!progress.isOffRoute) {
                assertTrue(
                    "recul : $previous → ${progress.distanceAlongMeters}",
                    progress.distanceAlongMeters >= previous - 1.0,
                )
                previous = progress.distanceAlongMeters
            }
            assertFalse("recalcul injustifié à t=$t", tracker.needsReroute)
        }
    }

    @Test
    fun `driving the wrong way next to the route counts as off route`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        // 15 m au nord du tracé (chaussée d'en face), vers l'ouest à 50 km/h.
        val fix = TestRoutes.fix(15.0 / metersPerDegree, 0.004, speedKmh = 50f).copy(bearingDegrees = 270f)
        assertTrue(tracker.update(fix).isOffRoute)
        // Même écart, dans le bon sens : imprécision du GPS, on reste sur l'itinéraire.
        assertFalse(tracker.update(fix.copy(bearingDegrees = 90f)).isOffRoute)
    }

    @Test
    fun `last announcement leaves at least six seconds to react`() {
        val highway = AnnouncementPlanner.thresholdsFor(130)
        assertTrue(highway.last() >= 130 / 3.6 * 6 - 1)
        assertEquals(listOf(300, 50), AnnouncementPlanner.thresholdsFor(20))
        assertEquals(listOf(300, 66), AnnouncementPlanner.thresholdsFor(40))
    }

    @Test
    fun `gps trace lines round trip`() {
        val point = TracePoint(12_345, 48.8566123, 2.3522456, 4.5f, 13.89f, 271.5f)
        val parsed = GpsTrace.parse(GpsTrace.HEADER + "\n" + GpsTrace.line(point, "gps") + "\nligne abîmée\n")
        assertEquals(listOf(point.copy(latitude = 48.8566123, longitude = 2.3522456)), parsed)
    }
}
