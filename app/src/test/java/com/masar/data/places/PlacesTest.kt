package com.masar.data.places

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.prayer.NextPrayer
import com.masar.data.prayer.Prayer
import java.time.LocalDateTime
import java.time.ZoneId
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {

    private val now = LocalDateTime.of(2026, 12, 2, 10, 0)

    private fun poi(
        id: Long,
        lat: Double,
        lon: Double,
        tags: Map<String, String> = emptyMap(),
        cat: PoiCategory = PoiCategory.FUEL,
    ) = Poi(id, cat, "P$id", GeoPoint(lat, lon), tags)

    @Test
    fun `overpass nodes and ways with center are parsed`() {
        val json = """
            {"elements":[
              {"type":"node","id":1,"lat":36.8,"lon":10.18,"tags":{"amenity":"place_of_worship","religion":"muslim","name":"Mosquée Zitouna"}},
              {"type":"way","id":2,"center":{"lat":36.81,"lon":10.19},"tags":{"amenity":"place_of_worship","religion":"muslim"}},
              {"type":"node","id":3,"tags":{"name":"sans position"}}
            ]}
        """.trimIndent()
        val pois = PlacesRepository(OkHttpClient()).parse(json, PoiCategory.MOSQUE)
        assertEquals(2, pois.size)
        assertEquals("Mosquée Zitouna", pois[0].name)
        assertEquals(36.81, pois[1].location.latitude, 1e-9)
    }

    @Test
    fun `along route keeps only places ahead, sorted by detour`() {
        val route = RouteGeometry((0..20).map { GeoPoint(0.0, it * 0.01) }) // ~22 km vers l'est
        val behind = poi(1, 0.0, 0.01)
        val farFromRoad = poi(2, 0.02, 0.10) // ~2,2 km de la route
        val onRoad = poi(3, 0.0005, 0.15)
        val ranked = PlaceRanking.alongRoute(
            listOf(behind, farFromRoad, onRoad),
            route,
            currentAlongMeters = 3_000.0,
            now,
        )
        assertEquals(listOf(3L, 2L), ranked.map { it.poi.id })
        assertTrue(ranked[0].detourSeconds!! < ranked[1].detourSeconds!!)
    }

    @Test
    fun `parking ranking`() {
        val here = GeoPoint(48.0, 2.0)
        val freeFar = poi(1, 48.004, 2.0, mapOf("fee" to "no"), PoiCategory.PARKING)
        val paidNear = poi(2, 48.0005, 2.0, mapOf("fee" to "yes"), PoiCategory.PARKING)
        val closed = poi(3, 48.0001, 2.0, mapOf("opening_hours" to "Mo-Su 20:00-22:00"), PoiCategory.PARKING)
        val ranked = PlaceRanking.around(listOf(freeFar, paidNear, closed), here, now)
        assertEquals(listOf(2L, 1L), PlaceRanking.parkings(ranked, ParkingSort.CLOSEST).map { it.poi.id })
        assertEquals(listOf(1L, 2L), PlaceRanking.parkings(ranked, ParkingSort.CHEAPEST).map { it.poi.id })
        // Fermé à l'arrivée : jamais proposé.
        assertTrue(PlaceRanking.parkings(ranked, ParkingSort.RECOMMENDED).none { it.poi.id == 3L })
    }

    @Test
    fun `mosques reachable before the next prayer`() {
        val route = RouteGeometry((0..100).map { GeoPoint(0.0, it * 0.01) }) // ~111 km
        val near = poi(1, 0.0, 0.05, cat = PoiCategory.MOSQUE) // ~5 km : quelques minutes
        val far = poi(2, 0.0, 0.95, cat = PoiCategory.MOSQUE) // ~105 km : plus d'une heure
        val ranked = PlaceRanking.alongRoute(listOf(near, far), route, 0.0, now)
        val prayer = NextPrayer(Prayer.ASR, now.plusMinutes(30).atZone(ZoneId.systemDefault()))
        assertEquals(listOf(1L), NextPrayerFilter.reachableBefore(ranked, prayer, now).map { it.poi.id })
    }

    @Test
    fun `poi helpers read OSM tags`() {
        val p = poi(1, 0.0, 0.0, mapOf("fee" to "no", "capacity" to "120", "emergency" to "yes", "wheelchair" to "yes"))
        assertEquals(true, p.isFree)
        assertEquals(120, p.capacity)
        assertTrue(p.hasEmergency)
        assertTrue(p.hasWheelchairAccess)
    }
}

class PriceParserTest {
    @org.junit.Test
    fun `common osm charge formats are read`() {
        org.junit.Assert.assertEquals(2.4, PriceParser.eurosPerHour("2.40 EUR/hour")!!, 1e-9)
        org.junit.Assert.assertEquals(3.0, PriceParser.eurosPerHour("3 €/h")!!, 1e-9)
        org.junit.Assert.assertEquals(1.5, PriceParser.eurosPerHour("EUR 1,50/h")!!, 1e-9)
        org.junit.Assert.assertNull(PriceParser.eurosPerHour("yes"))
        org.junit.Assert.assertNull(PriceParser.eurosPerHour(null))
    }
}
