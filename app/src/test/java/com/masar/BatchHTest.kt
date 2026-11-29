package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.data.cost.CostProfile
import com.masar.data.cost.TripCostEstimator
import com.masar.data.cost.VehicleType
import com.masar.data.offline.MapInfo
import com.masar.data.offline.PackInfo
import com.masar.data.offline.RouteDownloads
import com.masar.data.prefs.AppSettings
import com.masar.data.prefs.OptionalFeature
import com.masar.data.routing.StopOrder
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.trips.ActiveTrip
import com.masar.data.trips.RestReminder
import com.masar.data.weather.Sky
import com.masar.data.weather.WeatherRepository
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchHTest {

    private val minute = 60_000L

    @Test
    fun `rest reminder fires after two hours of driving, once, and snoozes`() {
        val reminder = RestReminder()
        assertFalse(reminder.check(0, moving = true))
        assertFalse(reminder.check(119 * minute, moving = true))
        assertTrue(reminder.check(120 * minute, moving = true))
        assertFalse("une seule fois", reminder.check(121 * minute, moving = true))
        reminder.snooze(121 * minute)
        assertFalse(reminder.check(140 * minute, moving = true))
        assertTrue(reminder.check(141 * minute, moving = true))
    }

    @Test
    fun `a 15 minute stop counts as a break`() {
        val reminder = RestReminder()
        reminder.check(0, moving = true)
        reminder.check(100 * minute, moving = false)
        reminder.check(116 * minute, moving = false)
        assertFalse(reminder.check(130 * minute, moving = true))
        assertTrue(reminder.check(236 * minute, moving = true))
    }

    @Test
    fun `short stops do not reset the driving time`() {
        val reminder = RestReminder()
        reminder.check(0, moving = true)
        reminder.check(60 * minute, moving = false)
        reminder.check(65 * minute, moving = false)
        assertTrue(reminder.check(121 * minute, moving = true))
    }

    private fun place(name: String, lat: Double, lon: Double) = Place.of(name, "", GeoPoint(lat, lon), PlaceKind.POI)

    @Test
    fun `stops are reordered to shorten the trip`() {
        val from = GeoPoint(48.80, 2.30)
        val to = GeoPoint(48.80, 2.60)
        val far = place("far", 48.80, 2.50)
        val near = place("near", 48.80, 2.35)
        val middle = place("middle", 48.80, 2.42)
        val ordered = StopOrder.optimize(from, listOf(far, near, middle), to) { it.location }
        assertEquals(listOf("near", "middle", "far"), ordered.map { it.name })
        // Déjà dans le bon ordre : inchangé.
        assertEquals(ordered, StopOrder.optimize(from, ordered, to) { it.location })
    }

    @Test
    fun `co2 follows the energy used`() {
        val petrol = TripCostEstimator.estimate(
            100_000.0,
            4_000.0,
            CostProfile(VehicleType.SEDAN_PETROL, 6.0, 1.8, false, "EUR"),
            null,
        )
        assertEquals(6.0 * 2.31, petrol.co2Kg, 0.2)
        val diesel = TripCostEstimator.estimate(
            100_000.0,
            4_000.0,
            CostProfile(VehicleType.SEDAN_DIESEL, 5.0, 1.7, false, "EUR"),
            null,
        )
        assertEquals(5.0 * 2.68, diesel.co2Kg, 0.2)
        val electric = TripCostEstimator.estimate(
            100_000.0,
            4_000.0,
            CostProfile(VehicleType.ELECTRIC, 17.0, 0.25, false, "EUR"),
            null,
        )
        assertTrue("électricité française peu carbonée", electric.co2Kg < 1.5)
    }

    @Test
    fun `weather forecast is read at the passing hour for each point`() {
        val body = """
            [{"hourly":{"time":[1000,4600,8200],"temperature_2m":[10.0,11.5,12.0],"weather_code":[0,61,3]}},
             {"hourly":{"time":[1000,4600,8200],"temperature_2m":[5.0,4.0,3.0],"weather_code":[71,71,71]}}]
        """.trimIndent()
        val weather = WeatherRepository(OkHttpClient()).parse(
            body,
            listOf(GeoPoint(45.0, 4.0) to 4_700L, GeoPoint(45.5, 5.0) to 8_000L),
        )
        assertEquals(Sky.RAIN, weather.points[0].sky)
        assertEquals(11.5, weather.points[0].temperatureC!!, 0.01)
        assertEquals(Sky.SNOW, weather.worst?.sky)
        assertEquals(3.0, weather.arrival?.temperatureC!!, 0.01)
    }

    @Test
    fun `single point forecast and calm weather`() {
        val body = """{"hourly":{"time":[1000],"temperature_2m":[20.0],"weather_code":[1]}}"""
        val weather = WeatherRepository(OkHttpClient()).parse(body, listOf(GeoPoint(45.0, 4.0) to 1_200L))
        assertEquals(Sky.CLEAR, weather.arrival?.sky)
        assertNull("rien à signaler", weather.worst)
    }

    @Test
    fun `wmo codes map to driving conditions`() {
        assertEquals(Sky.FOG, WeatherRepository.skyOf(45))
        assertEquals(Sky.ICE, WeatherRepository.skyOf(66))
        assertEquals(Sky.STORM, WeatherRepository.skyOf(95))
    }

    @Test
    fun `route download lists only missing regions crossed by the trip`() {
        val idf = listOf(48.1, 1.4, 49.3, 3.6)
        val ara = listOf(44.1, 2.0, 46.8, 7.2)
        val bzh = listOf(47.2, -5.2, 48.9, -1.0)
        val maps = listOf(
            MapInfo("ile-de-france", "IDF", "idf.pmtiles", 100, idf),
            MapInfo("auvergne-rhone-alpes", "ARA", "ara.pmtiles", 200, ara),
            MapInfo("bretagne", "BZH", "bzh.pmtiles", 300, bzh),
        )
        val packs = listOf(
            PackInfo("ile-de-france", "IDF", "idf.json.gz", 10, bbox = idf),
            PackInfo("auvergne-rhone-alpes", "ARA", "ara.json.gz", 20, bbox = ara),
        )
        val trip = listOf(GeoPoint(48.85, 2.35), GeoPoint(47.0, 3.5), GeoPoint(45.76, 4.84))
        val missing = RouteDownloads.missing(trip, maps, listOf(maps[0]), packs, emptyList())
        assertEquals(listOf("auvergne-rhone-alpes"), missing.maps.map { it.region })
        assertEquals(listOf("ile-de-france", "auvergne-rhone-alpes"), missing.packs.map { it.region })
        assertEquals(2, missing.regions)
        assertEquals(230L, missing.bytes)
    }

    @Test
    fun `active trips saved before multi stops are still resumed with their stop`() {
        val json = Json { ignoreUnknownKeys = true }
        val stop = place("Station", 48.0, 2.0)
        val old = ActiveTrip(place("Lyon", 45.7, 4.8), stop = stop, startedEpochMs = 1)
        val decoded = json.decodeFromString(ActiveTrip.serializer(), json.encodeToString(ActiveTrip.serializer(), old))
        assertEquals(listOf(stop), decoded.allStops)
    }

    @Test
    fun `optional features are shown by default and can be hidden`() {
        val settings = AppSettings()
        assertTrue(OptionalFeature.entries.all { settings.shows(it) })
        val hidden = settings.copy(hiddenFeatures = setOf(OptionalFeature.WEATHER.name))
        assertFalse(hidden.shows(OptionalFeature.WEATHER))
        assertTrue(hidden.shows(OptionalFeature.CO2))
        assertTrue(settings.copy(vehicleType = VehicleType.ELECTRIC).electric)
        assertFalse(settings.electric)
    }
}
