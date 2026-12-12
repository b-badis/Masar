@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.offline.OfflinePack
import com.masar.data.places.ParkingSort
import com.masar.data.places.PlaceRanking
import com.masar.data.places.PlacesRepository
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.prayer.NextPrayer
import com.masar.data.prayer.Prayer
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.TollEstimator
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.trips.TripMeter
import com.masar.data.trips.monthSummary
import com.masar.navigation.NavigationState
import com.masar.navigation.RouteProgress
import com.masar.ui.app.PrayerStopAdvisor
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesBatchTest {

    private val points = (0..40).map { GeoPoint(48.85, 2.30 + it * 0.002) } // ~6 km vers l'est
    private val route =
        Route(RouteGeometry(points), emptyList(), 6_000.0, 600.0, false, false, false, Polyline.encode(points))
    private val destination = Place.of("Bureau", "", points.last(), PlaceKind.ADDRESS)

    private fun active(along: Double, routeOverride: Route = route, secondsLeft: Double = 3_600.0) =
        NavigationState.Active(
            destination = destination,
            route = routeOverride,
            progress = RouteProgress(
                GeoPoint(
                    48.85,
                    2.30,
                ),
                90f, 0, 0, 100.0, 6_000.0 - along, secondsLeft, 50, false, false, along,
            ),
            speedLimitKmh = null,
            isOverSpeed = false,
            isRerouting = false,
            isMuted = false,
            options = RouteOptions(),
        )

    @Test
    fun `trip meter counts driven distance across reroutes`() {
        var now = 0L
        val meter = TripMeter { now }
        meter.start("Bureau")
        meter.onState(active(0.0))
        meter.onState(active(1_000.0))
        meter.onState(active(1_500.0))
        val rerouted = route.copy(distanceMeters = 4_800.0)
        meter.onState(active(0.0, rerouted)) // recalcul : nouvelle origine
        meter.onState(active(800.0, rerouted))
        now = 900_000
        val trip = meter.finish()!!
        assertEquals(2_300.0, trip.distanceMeters, 0.1)
        assertEquals(900L, trip.durationSeconds)
        assertEquals(
            1,
            listOf(trip).monthSummary(YearMonth.from(trip.start.atZone(ZoneOffset.UTC)), ZoneOffset.UTC).trips,
        )
        assertNull(meter.finish())
    }

    @Test
    fun `toll estimate in euros or dinars`() {
        val france = TollEstimator.estimate(55_600.0, GeoPoint(48.85, 2.35))!!
        assertEquals("EUR", france.currency)
        assertEquals(7.2, france.amount, 0.1)
        val tunisia = TollEstimator.estimate(140_000.0, GeoPoint(36.8, 10.18))!!
        assertEquals("TND", tunisia.currency)
        assertEquals(3.5, tunisia.amount, 0.01)
        assertNull(TollEstimator.estimate(500.0, GeoPoint(48.85, 2.35)))
    }

    @Test
    fun `recommended fuel balances price and detour`() {
        fun r(id: Long, price: String?, detour: Double) = RankedPoi(
            Poi(
                id,
                PoiCategory.FUEL,
                null,
                GeoPoint(48.0, 2.0),
                listOfNotNull(
                    price?.let {
                        "fuel:price:GAZOLE" to it
                    },
                ).toMap(),
            ),
            distanceMeters = 1_000.0,
            detourSeconds = detour,
        )
        // 1,70 € avec 10 min de détour (68 + 3) est battu par 1,75 € sans détour (70) ; 1,80 € est dernier.
        val list = listOf(r(1, "1.70", 600.0), r(2, "1.75", 0.0), r(3, "1.80", 0.0))
        val sorted = PlaceRanking.fuel(list, ParkingSort.RECOMMENDED) { it.tags["fuel:price:GAZOLE"]?.toDouble() }
        assertEquals(listOf(2L, 1L, 3L), sorted.map { it.poi.id })
    }

    @Test
    fun `prayer reminder proposes a mosque ahead, once`() = runBlocking {
        val pack = OfflinePack.parse(
            """{"region":"t","bbox":[48.8,2.2,48.9,2.5],"pois":[["MOSQUE",48.8505,2.33,"Mosquée Al-Fath",{}],["MOSQUE",48.86,2.60,"Loin",{}]]}""",
        )
        val advisor = PrayerStopAdvisor(PlacesRepository(OkHttpClient(), emptyList(), offlinePack = { pack }))
        val now = ZonedDateTime.now()
        val asr = NextPrayer(Prayer.ASR, now.plusMinutes(20))
        val suggestion = advisor.check(active(500.0), asr, now)
        assertNotNull(suggestion)
        assertEquals("Mosquée Al-Fath", suggestion!!.mosque.poi.name)
        assertNull(advisor.check(active(600.0), asr, now)) // une seule fois par prière
        // En roulant, l'heure de la prière bouge de quelques secondes (elle dépend de la position) : toujours rien.
        assertNull(advisor.check(active(900.0), NextPrayer(Prayer.ASR, now.plusMinutes(20).plusSeconds(7)), now))
        advisor.reset() // nouveau trajet (vers la mosquée) : pas de nouvelle proposition
        assertNull(advisor.check(active(100.0), asr, now.plusMinutes(1)))
        assertNull(advisor.check(active(600.0), NextPrayer(Prayer.MAGHRIB, now.plusHours(2)), now)) // trop tôt
    }

    @Test
    fun `arriving before the prayer proposes the mosque near the destination, before or after`() = runBlocking {
        val pack = OfflinePack.parse(
            """{"region":"t","bbox":[48.8,2.2,48.9,2.5],"pois":[["MOSQUE",48.851,2.381,"Mosquée du Bureau",{}]]}""",
        )
        val advisor = PrayerStopAdvisor(PlacesRepository(OkHttpClient(), emptyList(), offlinePack = { pack }))
        val now = ZonedDateTime.now()
        // Arrivée dans 5 min, Asr dans 20 min : pas de détour, mais la mosquée près de l'arrivée.
        val suggestion = advisor.check(
            active(500.0, secondsLeft = 300.0),
            NextPrayer(Prayer.ASR, now.plusMinutes(20)),
            now,
        )
        assertNotNull(suggestion)
        assertEquals(true, suggestion!!.afterArrival)
        assertEquals("Mosquée du Bureau", suggestion.mosque.poi.name)
        assertTrue(suggestion.mosque.distanceMeters < 200)
    }
}
