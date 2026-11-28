package com.masar.data.offline

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.places.PlacesRepository
import com.masar.data.places.PoiCategory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePackTest {

    private val pack = OfflinePack.parse(
        """
        {"version":1,"region":"test","generated":"2026-11-23T03:00:00Z","bbox":[48.80,2.20,48.92,2.47],
         "pois":[
           ["PARKING",48.8600,2.3400,"Parking Louvre",{"fee":"yes","capacity":"600"}],
           ["PARKING",48.8800,2.3400,"Loin",{}],
           ["MOSQUE",48.8420,2.3550,"Grande Mosquée",{}],
           ["UNKNOWN",48.86,2.34,"ignoré",{}]
         ],
         "cameras":[[48.85,2.30]],
         "parkingZones":[
           {"city":"Paris","zone":"1","eurosPerHour":6.0,"name":"1er","ring":[[48.85,2.33],[48.85,2.35],[48.87,2.35],[48.87,2.33]]},
           {"city":"Paris","zone":"2","eurosPerHour":4.0,"name":"12e","ring":[[48.85,2.355],[48.85,2.37],[48.87,2.37],[48.87,2.355]]}
         ]}
        """.trimIndent(),
    )

    @Test
    fun `pack is parsed and unknown categories are dropped`() {
        assertEquals("test", pack.region)
        assertEquals(3, pack.poiCount)
        assertEquals(1, pack.cameras().size)
        assertEquals(2, pack.parkingZones.size)
        assertTrue(pack.covers(GeoPoint(48.86, 2.34)))
        assertFalse(pack.covers(GeoPoint(36.8, 10.18)))
    }

    @Test
    fun `around returns only the category within the radius`() {
        val parkings = pack.around(PoiCategory.PARKING, GeoPoint(48.8605, 2.3405), 500)
        assertEquals(listOf("Parking Louvre"), parkings.map { it.name })
        assertEquals("600", parkings.single().tags["capacity"])
        assertEquals(
            listOf("Grande Mosquée"),
            pack.around(PoiCategory.MOSQUE, GeoPoint(48.842, 2.355), 200).map {
                it.name
            },
        )
    }

    @Test
    fun `street parking finds the zone and a cheaper neighbour`() {
        val info = pack.streetParking(GeoPoint(48.86, 2.345))
        assertNotNull(info)
        assertEquals("1", info!!.zone.zone)
        assertEquals("2", info.cheaper?.zone)
        assertTrue((info.cheaperDistanceMeters ?: 0.0) in 500.0..1_000.0)
        assertNull(pack.streetParking(GeoPoint(48.90, 2.40)))
    }

    @Test
    fun `cheapest zone has no cheaper neighbour`() {
        val info = pack.streetParking(GeoPoint(48.86, 2.36))
        assertEquals("2", info?.zone?.zone)
        assertNull(info?.cheaper)
    }

    @Test
    fun `places use the offline pack without any network`() = runTest {
        val repository = PlacesRepository(OkHttpClient(), endpoints = emptyList(), offlinePack = { pack })
        val result = repository.around(PoiCategory.PARKING, GeoPoint(48.86, 2.34), 300)
        assertEquals(listOf("Parking Louvre"), (result as Outcome.Success).value.map { it.name })
    }
}
