package com.masar.data.fuel

import com.masar.core.geo.GeoPoint
import com.masar.data.places.ParkingSort
import com.masar.data.places.PlaceRanking
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelPricesTest {

    private val server = MockWebServer().apply { start() }
    private val sample = javaClass.getResource("/fuel_sample.json")!!.readText()

    @After
    fun tearDown() = server.shutdown()

    private fun station(id: Long, lat: Double, lon: Double) =
        Poi(id, PoiCategory.FUEL, "Station $id", GeoPoint(lat, lon), mapOf("brand" to "Total"))

    @Test
    fun `official stations without any price are skipped`() {
        val stations = FuelPriceRepository(OkHttpClient(), base = server.url("/")).parse(sample)
        assertEquals(2, stations.size)
        assertEquals(1.99, stations.first().prices[FuelType.E10]!!, 1e-9)
        assertEquals(Instant.parse("2026-11-29T06:00:00Z"), stations.first().updated[FuelType.E10])
    }

    @Test
    fun `osm stations get the prices of the official station nearby`() = runTest {
        server.enqueue(MockResponse().setBody(sample))
        val repository = FuelPriceRepository(OkHttpClient(), io = Dispatchers.Unconfined, base = server.url("/"))
        val near = station(1, 48.83910, 2.38900) // ~7 m de la station officielle
        val far = station(2, 48.85000, 2.35000)
        val parking = Poi(3, PoiCategory.PARKING, "P", GeoPoint(48.839, 2.389), emptyMap())
        val result = repository.enrich(listOf(near, far, parking))
        assertEquals(2.23, result[0].fuelPrice(FuelType.GAZOLE)!!, 1e-9)
        assertEquals(1.99, result[0].fuelPrice(FuelType.SP98)!!, 1e-9)
        assertNull(result[1].fuelPrice(FuelType.GAZOLE))
        assertEquals(parking, result[2])
        val query = server.takeRequest().requestUrl!!.queryParameter("where")!!
        assertEquals(true, query.startsWith("in_bbox(geom, "))
    }

    @Test
    fun `cheapest station for my fuel comes first, unknown prices last`() {
        fun ranked(id: Long, price: String?, distance: Double) = RankedPoi(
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
            distanceMeters = distance,
        )
        val list = listOf(ranked(1, "1.90", 100.0), ranked(2, null, 50.0), ranked(3, "1.75", 900.0))
        val sorted = PlaceRanking.fuel(list, ParkingSort.CHEAPEST) { it.fuelPrice(FuelType.GAZOLE) }
        assertEquals(listOf(3L, 1L, 2L), sorted.map { it.poi.id })
    }

    @Test
    fun `official parking rates are preferred to the osm charge`() {
        val poi = Poi(
            1,
            PoiCategory.PARKING,
            null,
            GeoPoint(48.0, 2.0),
            mapOf(
                "price:1h" to "4.70",
                "charge" to "3 EUR/hour",
                "price:24h" to "42.30",
            ),
        )
        assertEquals(4.70, poi.hourlyPrice!!, 1e-9)
        assertEquals(42.30, poi.dailyPrice!!, 1e-9)
    }
}
