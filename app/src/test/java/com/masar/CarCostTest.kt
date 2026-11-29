@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.cost.CostProfile
import com.masar.data.cost.DefaultPrices
import com.masar.data.cost.TripCostEstimator
import com.masar.data.cost.VehicleType
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import com.masar.data.routing.RouteTag
import com.masar.data.routing.RouteVariants
import com.masar.data.routing.TollEstimate
import com.masar.data.trips.TripMeter
import com.masar.data.trips.monthSummary
import com.masar.navigation.NavigationState
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarCostTest {

    private val profile = CostProfile(VehicleType.SEDAN_PETROL, 6.0, 1.80, true, "EUR")

    private fun route(
        points: List<GeoPoint>,
        meters: Double,
        seconds: Double,
        tolls: Boolean = false,
        highways: Boolean = false,
    ) = Route(RouteGeometry(points), emptyList(), meters, seconds, tolls, highways, false, "")

    private val west = (0..40).map { GeoPoint(48.85, 2.20 + it * 0.005) }
    private val north = (0..40).map { GeoPoint(48.85 + (if (it in 5..35) 0.02 else 0.0), 2.20 + it * 0.005) }

    @Test
    fun `fuel cost follows distance, consumption and price, more on motorway`() {
        // 100 km à 60 km/h : 6 L × 1,80 € = 10,80 €.
        val town = TripCostEstimator.estimate(100_000.0, 6_000.0, profile, null)
        assertEquals(6.0, town.energyAmount, 1e-9)
        assertEquals(10.8, town.total, 1e-9)
        // 100 km à 120 km/h : +15 %.
        val motorway = TripCostEstimator.estimate(100_000.0, 3_000.0, profile, TollEstimate(9.5, "EUR", 70_000.0))
        assertEquals(6.9, motorway.energyAmount, 1e-9)
        assertEquals(6.9 * 1.8 + 9.5, motorway.total, 1e-9)
        assertEquals((6.9 * 1.8 + 9.5) * 2 / 3, motorway.adjusted(roundTrip = true, people = 3), 1e-9)
    }

    @Test
    fun `tunisia uses dinars and official prices`() {
        val tunis = GeoPoint(36.8, 10.18)
        assertTrue(DefaultPrices.isTunisia(tunis))
        assertEquals("TND", DefaultPrices.currency(tunis))
        assertFalse(DefaultPrices.isTunisia(GeoPoint(48.85, 2.35)))
        assertEquals(2.205, DefaultPrices.tunisia(com.masar.data.fuel.FuelType.GAZOLE), 1e-9)
    }

    @Test
    fun `duplicate variants are merged and badges are given`() {
        val fast = route(west, 10_000.0, 900.0, tolls = true, highways = true)
        val sameAgain = route(west, 10_050.0, 905.0, tolls = true)
        val other = route(north, 11_500.0, 1_080.0)
        val merged = RouteVariants.merge(listOf(other, sameAgain, fast))
        assertEquals(listOf(fast, other), merged)
        val costs = listOf(
            TripCostEstimator.estimate(10_000.0, 900.0, profile, TollEstimate(3.0, "EUR", 8_000.0)),
            TripCostEstimator.estimate(11_500.0, 1_080.0, profile, null),
        )
        val tags = RouteVariants.tags(merged, costs)
        assertEquals(setOf(RouteTag.FASTEST), tags[0])
        assertEquals(setOf(RouteTag.CHEAPEST, RouteTag.NO_TOLL), tags[1])
    }

    @Test
    fun `vibration says left or right without looking`() {
        assertEquals(HapticKind.LEFT, Haptics.kindFor(ManeuverType.SHARP_LEFT))
        assertEquals(HapticKind.RIGHT, Haptics.kindFor(ManeuverType.SLIGHT_RIGHT))
        assertEquals(HapticKind.ARRIVE, Haptics.kindFor(ManeuverType.DESTINATION))
        assertEquals(2, Haptics.pattern(HapticKind.LEFT).size)
        assertEquals(4, Haptics.pattern(HapticKind.RIGHT).size)
    }

    @Test
    fun `trip log keeps a cost proportional to the distance driven and sums it per month`() {
        var now = 0L
        val meter = TripMeter { now }
        meter.start("Travail", null, cost = 10.0, currency = "EUR", routeMeters = 10_000.0)
        val r = route(west, 10_000.0, 900.0)
        fun state(along: Double) = NavigationState.Active(
            destination = com.masar.data.search.Place.of(
                "Travail",
                "",
                west.last(),
                com.masar.data.search.PlaceKind.FAVORITE,
            ),
            route = r,
            progress = com.masar.navigation.RouteProgress(
                position = west.first(), bearingDegrees = null, shapeIndex = 0, nextManeuverIndex = 0,
                distanceToNextManeuverMeters = 0.0, remainingDistanceMeters = 10_000 - along, remainingSeconds = 0.0,
                speedKmh = 50, isOffRoute = false, hasArrived = false, distanceAlongMeters = along,
            ),
            speedLimitKmh = null,
            isOverSpeed = false,
            isRerouting = false,
            isMuted = false,
            options = com.masar.data.routing.RouteOptions(),
        )
        meter.onState(state(0.0))
        meter.onState(state(5_000.0))
        now = 600_000
        val record = meter.finish()!!
        assertEquals(5.0, record.cost!!, 1e-9)
        val month = YearMonth.from(record.start.atZone(ZoneOffset.UTC))
        assertEquals(mapOf("EUR" to 5.0), listOf(record).monthSummary(month, ZoneOffset.UTC).costs)
    }
}
