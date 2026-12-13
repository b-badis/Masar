package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.location.GpsTrace
import com.masar.data.location.TracePoint
import com.masar.data.zfe.CritAir
import com.masar.data.zfe.LowEmissionZone
import com.masar.data.zfe.LowEmissionZoneCheck
import com.masar.navigation.AnnouncementPlanner
import com.masar.navigation.EnglishWording
import com.masar.navigation.FrenchPhrases
import com.masar.navigation.FrenchWording
import com.masar.navigation.NavigationFix
import com.masar.navigation.RouteProgress
import com.masar.navigation.RouteProgressTracker
import com.masar.navigation.TestRoutes
import com.masar.navigation.UrbanGps
import com.masar.ui.app.ZfeGuard
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lot J : GPS en ville, rejeu, feux, ZFE en guidage. Scénarios inventés sur l'itinéraire de test. */
class BatchJTest {
    private val metersPerDegree = 111_320.0

    private fun fix(lon: Double, timeMs: Long, northMeters: Double = 0.0, accuracy: Float = 5f) = NavigationFix(
        position = GeoPoint(northMeters / metersPerDegree, lon),
        accuracyMeters = accuracy,
        speedMetersPerSecond = 20f / 3.6f,
        bearingDegrees = 90f,
        timeMs = timeMs,
    )

    @Test
    fun `a jump faster than the car is not plausible`() {
        val urban = UrbanGps()
        assertTrue(urban.plausible(fix(0.0, 0)))
        assertTrue(urban.plausible(fix(0.00005, 1_000)))
        // 150 m au nord en une seconde, à 20 km/h : reflet du signal sur un immeuble.
        assertFalse(urban.plausible(fix(0.0001, 2_000, northMeters = 150.0)))
        // Après une longue coupure (tunnel), un grand déplacement est normal.
        assertTrue(urban.plausible(fix(0.003, 12_000)))
    }

    @Test
    fun `a GPS jump never triggers a reroute`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        var t = 0L
        (0..4).forEach { i -> tracker.update(fix(i * 0.00005, t).also { t += 1_000 }) }
        tracker.update(fix(0.00025, t, northMeters = 200.0))
        t += 1_000
        tracker.update(fix(0.0003, t))
        assertFalse(tracker.needsReroute)
    }

    @Test
    fun `a blurry parallel shift in town needs twice as many positions`() {
        fun run(accuracy: Float, shifted: Int): Boolean {
            val tracker = RouteProgressTracker(TestRoutes.route)
            var t = 0L
            (0..3).forEach { i -> tracker.update(fix(i * 0.00005, t, accuracy = accuracy)).also { t += 1_000 } }
            (4 until 4 + shifted).forEach { i ->
                tracker.update(fix(i * 0.00005, t, northMeters = 80.0, accuracy = accuracy))
                t += 1_000
            }
            return tracker.needsReroute
        }
        // Précis (5 m) : le premier décalage est un saut ignoré, puis 3 positions suffisent.
        assertFalse(run(5f, 3))
        assertTrue(run(5f, 4))
        // Imprécis (12 m) au pas, même cap que la route : 6 positions.
        assertFalse(run(12f, 5))
        assertTrue(run(12f, 7))
    }

    @Test
    fun `recorded trip summary keeps only precise positions`() {
        val points = listOf(
            TracePoint(0, 0.0, 0.0, 5f, 10f, 90f),
            TracePoint(60_000, 0.0, 0.005, 6f, 10f, 90f),
            TracePoint(30_000, 0.3, 0.3, 900f, null, null),
            TracePoint(120_000, 0.0, 0.01, 4f, 10f, 90f),
        )
        assertEquals(3, GpsTrace.usable(points).size)
        val (seconds, meters) = GpsTrace.summary(points)
        assertEquals(120L, seconds)
        assertEquals(1_113.0, meters, 5.0)
    }

    @Test
    fun `turn at the traffic light, or at the second one`() {
        // Feux aux points 3 (~334 m) et 5 (~556 m, le virage).
        val route = TestRoutes.route.copy(trafficSignals = listOf(3, 5))
        assertEquals(2, route.trafficLightOrdinal(1, 0.0))
        assertEquals(1, route.trafficLightOrdinal(1, 400.0))
        assertNull(TestRoutes.route.copy(trafficSignals = listOf(3)).trafficLightOrdinal(1, 0.0))
        assertNull(route.trafficLightOrdinal(2, 0.0)) // L'arrivée n'est pas un virage.
        assertEquals("Au deuxième feu, tournez à droite.", FrenchWording.atTrafficLight(2, "Tournez à droite."))
        assertEquals("At the traffic light, turn right.", EnglishWording.atTrafficLight(1, "Turn right."))
        assertNull(FrenchWording.atTrafficLight(4, "Tournez à droite."))
    }

    @Test
    fun `the planner names the light`() {
        val route = TestRoutes.route.copy(trafficSignals = listOf(5))
        val planner = AnnouncementPlanner(
            route.maneuvers,
            FrenchPhrases,
            lightAt = { i, along -> route.trafficLightOrdinal(i, along) },
        )
        fun progress(along: Double) = RouteProgress(
            position = TestRoutes.points[0],
            bearingDegrees = null,
            shapeIndex = 0,
            nextManeuverIndex = 1,
            distanceToNextManeuverMeters = 556.0 - along,
            remainingDistanceMeters = 1_000.0 - along,
            remainingSeconds = 60.0,
            speedKmh = 30,
            isOffRoute = false,
            hasArrived = false,
            distanceAlongMeters = along,
        )
        assertEquals("Dans 300 mètres, au feu, tournez à droite sur la rue Test.", planner.next(progress(266.0)))
        assertEquals("Au feu, tournez à droite.", planner.next(progress(515.0)))
    }

    /** Zone inventée : un carré traversé par l'itinéraire de test, de 0,004° à 0,006° de longitude. */
    private fun zone(hours: String? = null) = LowEmissionZone(
        id = "zfe-test",
        name = "ZFE test",
        forbiddenFromRank = 3,
        hours = hours,
        start = null,
        end = null,
        infoUrl = null,
        rings = listOf(
            listOf(
                GeoPoint(-0.001, 0.004),
                GeoPoint(0.001, 0.004),
                GeoPoint(0.001, 0.006),
                GeoPoint(-0.001, 0.006),
            ),
        ),
    )

    @Test
    fun `low emission zone hours are respected`() {
        val weekdays = zone("Mo-Fr 08:00-20:00")
        val monday = LocalDateTime.of(2027, 3, 1, 10, 0)
        val saturday = LocalDateTime.of(2027, 3, 6, 10, 0)
        assertTrue(weekdays.activeAt(monday))
        assertFalse(weekdays.activeAt(saturday))
        assertFalse(weekdays.activeAt(monday.withHour(21)))
        assertTrue(zone().activeAt(saturday))
        val geometry = TestRoutes.route.geometry
        val check = LowEmissionZoneCheck
        assertNull(check.check(listOf(weekdays), geometry, CritAir.FOUR, saturday.toLocalDate(), listOf(saturday)))
        assertNotNull(check.check(listOf(weekdays), geometry, CritAir.FOUR, monday.toLocalDate(), listOf(monday)))
        assertNull(check.check(listOf(weekdays), geometry, CritAir.TWO, monday.toLocalDate(), listOf(monday)))
        assertEquals("ZFE test", check.anyCrossed(listOf(weekdays), geometry, monday.toLocalDate())?.name)
    }

    @Test
    fun `guidance warns once, 3 km before the zone`() {
        val now = LocalDateTime.of(2027, 3, 1, 10, 0)
        val geometry = TestRoutes.route.geometry
        val entry = LowEmissionZoneCheck.entry(listOf(zone()), geometry, CritAir.FOUR, now)
        assertNotNull(entry)
        assertEquals(500.0, entry!!.alongMeters, 100.0)
        // Déjà dans la zone au départ : rien à annoncer.
        val inside = RouteGeometry(TestRoutes.points.drop(5))
        assertNull(LowEmissionZoneCheck.entry(listOf(zone()), inside, CritAir.FOUR, now))

        val guard = ZfeGuard()
        assertTrue(guard.needsCheck(geometry))
        guard.set(geometry, entry)
        assertFalse(guard.needsCheck(geometry))
        val ahead = guard.ahead(100.0)!!
        assertTrue(guard.warnOnce(ahead))
        assertFalse(guard.warnOnce(ahead - 50))
        assertNull(guard.ahead(entry.alongMeters + 10))
        assertEquals(
            "Attention, zone à faibles émissions dans 400 mètres, interdite à votre vignette Crit'Air.",
            FrenchWording.zfeAhead(400.0),
        )
    }
}
