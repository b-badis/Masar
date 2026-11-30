package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.ProbableSpeedLimit
import com.masar.data.routing.Route
import com.masar.data.routing.Side
import com.masar.data.routing.SpeedLimitSpan
import com.masar.data.trips.EtaLearning
import com.masar.data.trips.TripRecord
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class GuidanceBatchTest {

    @Test
    fun `probable speed limits follow the road type`() {
        assertEquals(130, ProbableSpeedLimit.of("motorway", 3, tunisia = false))
        assertEquals(110, ProbableSpeedLimit.of("motorway", 2, tunisia = true))
        assertEquals(110, ProbableSpeedLimit.of("trunk", 2, tunisia = false))
        assertEquals(80, ProbableSpeedLimit.of("trunk", 1, tunisia = false))
        assertEquals(80, ProbableSpeedLimit.of("secondary", null, tunisia = false))
        assertEquals(50, ProbableSpeedLimit.of("residential", null, tunisia = false))
        assertNull(ProbableSpeedLimit.of("track", null, tunisia = false))
    }

    @Test
    fun `probable limit is only used where the real one is unknown`() {
        val route = TestRoutes.route.copy(
            speedLimits = listOf(SpeedLimitSpan(0, 3, 50)),
            probableLimits = listOf(SpeedLimitSpan(0, 9, 80)),
        )
        assertNull(route.probableLimitAt(1))
        assertEquals(80, route.probableLimitAt(5))
    }

    private fun trip(hour: Int, actual: Long, predicted: Double) = TripRecord(
        startEpochMs = LocalDateTime.of(2026, 11, 2, hour, 10).toInstant(ZoneOffset.UTC).toEpochMilli(),
        durationSeconds = actual,
        distanceMeters = 10_000.0,
        destination = "Travail",
        predictedSeconds = predicted,
    )

    @Test
    fun `arrival time learns from usual trips at the same hour`() {
        val trips =
            listOf(trip(8, 1_320, 1_000.0), trip(8, 1_250, 1_000.0), trip(9, 1_300, 1_000.0), trip(18, 900, 1_000.0))
        assertEquals(1.3, EtaLearning.factor(trips, 8, ZoneOffset.UTC), 0.01)
        // Pas assez de trajets à cette heure : pas de correction.
        assertEquals(1.0, EtaLearning.factor(trips, 18, ZoneOffset.UTC), 0.0)
        // Bornée : jamais plus de 40 % de plus.
        val jams = List(3) { trip(8, 3_000, 1_000.0) }
        assertEquals(1.4, EtaLearning.factor(jams, 8, ZoneOffset.UTC), 0.0)
    }

    private fun route(duration: Double, uturn: Boolean): Route {
        val points = (0..9).map { GeoPoint(0.0, it * 0.001) }
        fun m(type: ManeuverType, index: Int) = Maneuver(type, "", null, null, null, 0.0, 0.0, index, null)
        val maneuvers = listOf(m(ManeuverType.DEPART, 0)) +
            (if (uturn) listOf(m(ManeuverType.UTURN, 1)) else listOf(m(ManeuverType.RIGHT, 5))) +
            m(ManeuverType.DESTINATION, 9)
        return Route(RouteGeometry(points), maneuvers, 1_000.0, duration, false, false, false, Polyline.encode(points))
    }

    @Test
    fun `reroute avoids an immediate u-turn when going forward costs little`() {
        val uturn = route(300.0, uturn = true)
        val forward = route(390.0, uturn = false)
        assertSame(forward, RerouteChoice.pick(listOf(uturn, forward)))
        // Vers l'avant beaucoup plus long : le demi-tour reste le bon choix.
        val longWay = route(600.0, uturn = false)
        assertSame(uturn, RerouteChoice.pick(listOf(uturn, longWay)))
    }

    @Test
    fun `arrival announces the side of the street`() {
        assertEquals("Vous êtes arrivé. Votre destination est à droite.", FrenchPhrases.arrived(Side.RIGHT))
        assertEquals("You have arrived. Your destination is on the left.", EnglishPhrases.arrived(Side.LEFT))
        assertEquals("Vous êtes arrivé.", FrenchPhrases.arrived())
    }
}
