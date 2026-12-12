package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.places.PlaceRanking
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.traffic.IncidentKind
import com.masar.data.traffic.IncidentSource
import com.masar.data.traffic.RouteIncident
import com.masar.data.traffic.TrafficIncident
import com.masar.data.trips.RestReminder
import com.masar.data.trips.TripMeter
import com.masar.navigation.EnglishPhrases
import com.masar.navigation.FrenchPhrases
import com.masar.navigation.Jams
import com.masar.navigation.NavigationState
import com.masar.navigation.RouteProgress
import com.masar.navigation.Vigilance
import com.masar.ui.app.VolumeCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lot I : pause (ferry, nuit), mode bouchon, étape à la voix, volume, bilan de trajet. Données inventées. */
class BatchITest {
    private val minute = 60_000L
    private val m = 1 / 111_320.0

    // Trajet inventé : 6 km plein est, sur l'équateur.
    private val points = (0..60).map { GeoPoint(0.0, it * 100 * m) }
    private val route =
        Route(RouteGeometry(points), emptyList(), 6_000.0, 600.0, false, false, false, Polyline.encode(points))

    private fun jam(fromM: Double, toM: Double, id: String = "j1", kind: IncidentKind = IncidentKind.JAM) =
        RouteIncident(
            TrafficIncident(
                id,
                kind,
                listOf(GeoPoint(0.0, fromM * m), GeoPoint(0.0, toM * m)),
                null,
                "A6",
                420,
                null,
                null,
                IncidentSource.TOMTOM,
            ),
            fromM,
        )

    @Test
    fun `ferry crossing counts as a break`() {
        val reminder = RestReminder()
        reminder.check(0, moving = true)
        reminder.check(100 * minute, moving = true, onFerry = true)
        assertFalse(reminder.check(150 * minute, moving = true))
        assertFalse(reminder.check(219 * minute, moving = true))
        assertTrue(reminder.check(221 * minute, moving = true))
    }

    @Test
    fun `at night a break is suggested after 90 minutes`() {
        val reminder = RestReminder()
        reminder.check(0, moving = true, night = true)
        assertFalse(reminder.check(89 * minute, moving = true, night = true))
        assertTrue(reminder.check(90 * minute, moving = true, night = true))
    }

    @Test
    fun `jam mode only when crawling inside a known jam`() {
        val incidents = listOf(jam(2_000.0, 3_500.0), jam(4_000.0, 4_500.0, "w", IncidentKind.ROADWORKS))
        val inside = Jams.current(incidents, 2_500.0, 8)!!
        assertEquals("j1", inside.incidentId)
        assertEquals(1_000.0, inside.remainingMeters, 5.0)
        assertEquals(420, inside.delaySeconds)
        assertNotNullTail(Jams.current(incidents, 1_800.0, 5)) // la queue remonte un peu avant
        assertNull("roule normalement", Jams.current(incidents, 2_500.0, 60))
        assertNull("après le bouchon", Jams.current(incidents, 3_600.0, 5))
        assertNull("travaux : pas un bouchon", Jams.current(incidents, 4_200.0, 5))
    }

    private fun assertNotNullTail(status: Any?) = assertTrue(status != null)

    @Test
    fun `an alternative on the same road is not another route`() {
        val here = GeoPoint(0.0, 1_000 * m)
        assertTrue(Jams.samePath(route.geometry, route.geometry, here))
        val detour = RouteGeometry(listOf(here, GeoPoint(2_000 * m, 1_000 * m), GeoPoint(2_000 * m, 6_000 * m)))
        assertFalse(Jams.samePath(detour, route.geometry, here))
    }

    private fun poi(id: Long, name: String, price: Double? = null) = Poi(
        id,
        PoiCategory.FUEL,
        name,
        GeoPoint(0.0, 0.0),
        price?.let { mapOf("fuel:price:GAZOLE" to it.toString()) }.orEmpty(),
    )

    @Test
    fun `voice stop picks the nearest open place ahead, or the cheapest`() {
        val ranked = listOf(
            RankedPoi(poi(1, "Trop près", 1.70), 0.0, aheadMeters = 200.0, detourSeconds = 30.0),
            RankedPoi(poi(2, "Proche", 1.85), 0.0, aheadMeters = 2_000.0, detourSeconds = 60.0),
            RankedPoi(poi(3, "Moins chère", 1.72), 0.0, aheadMeters = 9_000.0, detourSeconds = 90.0),
            RankedPoi(poi(4, "Fermée", 1.60), 0.0, aheadMeters = 3_000.0, openOnArrival = false),
            RankedPoi(poi(5, "Loin du trajet", 1.50), 0.0, aheadMeters = 4_000.0, detourSeconds = 900.0),
        )
        assertEquals("Proche", PlaceRanking.bestStop(ranked)?.poi?.name)
        assertEquals(
            "Moins chère",
            PlaceRanking.bestStop(ranked) {
                it.tags["fuel:price:GAZOLE"]?.toDouble()
            }?.poi?.name,
        )
        assertNull(PlaceRanking.bestStop(ranked.take(1)))
    }

    @Test
    fun `low phone volume`() {
        assertTrue(VolumeCheck.isLow(3, 15))
        assertFalse(VolumeCheck.isLow(5, 15))
        assertFalse(VolumeCheck.isLow(0, 0))
        assertEquals(9, VolumeCheck.target(3, 15))
        assertEquals(12, VolumeCheck.target(12, 15))
    }

    @Test
    fun `stop added phrases`() {
        assertEquals("Étape ajoutée : Total, dans 3 kilomètres.", FrenchPhrases.stopAdded("Total", 3_000.0))
        assertEquals("Stop added, in 800 meters.", EnglishPhrases.stopAdded(null, 800.0))
    }

    private fun active(along: Double, speed: Int, vigilance: Vigilance? = null, overSpeed: Boolean = false) =
        NavigationState.Active(
            destination = Place.of("Bureau", "", points.last(), PlaceKind.ADDRESS),
            route = route,
            progress = RouteProgress(
                GeoPoint(0.0, along * m),
                90f,
                0,
                0,
                100.0,
                6_000.0 - along,
                600.0,
                speed,
                false,
                false,
                along,
            ),
            speedLimitKmh = 90,
            isOverSpeed = overSpeed,
            isRerouting = false,
            isMuted = false,
            options = RouteOptions(),
            incidents = listOf(jam(2_000.0, 3_500.0)),
            vigilance = vigilance,
        )

    @Test
    fun `trip report counts jam time and caution zones`() {
        var now = 0L
        val meter = TripMeter { now }
        meter.start("Bureau")
        meter.onState(active(0.0, 50))
        now += minute
        meter.onState(active(1_000.0, 50))
        // 5 minutes au pas dans le bouchon (une position toutes les 10 s).
        repeat(30) { i ->
            now += 10_000
            meter.onState(active(2_000.0 + i * 40, 10))
        }
        val zoneIn = Vigilance(0.0, 500.0, 2_000.0, 90)
        now += 10_000
        meter.onState(active(4_000.0, 85, zoneIn))
        now += 10_000
        meter.onState(active(4_300.0, 95, zoneIn, overSpeed = true))
        now += 10_000
        meter.onState(active(4_700.0, 85))
        now += 10_000
        meter.onState(active(5_000.0, 85, zoneIn))
        now += 10_000
        meter.onState(active(5_500.0, 85))
        val trip = meter.finish()!!
        assertEquals(300L, trip.jamSeconds)
        assertEquals(2, trip.cautionZones)
        assertEquals(1, trip.cautionZonesOverSpeed)
    }
}
