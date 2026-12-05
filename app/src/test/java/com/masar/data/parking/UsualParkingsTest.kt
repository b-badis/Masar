package com.masar.data.parking

import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parking habituel, sur des lieux inventés. */
class UsualParkingsTest {
    private val m = 1 / 111_320.0
    private val office = GeoPoint(43.0, 5.0)
    private val parkingA = GeoPoint(43.0 + 200 * m, 5.0)
    private val parkingB = GeoPoint(43.0 - 250 * m, 5.0)

    private fun visits(vararg parkings: GeoPoint, destination: GeoPoint = office) =
        parkings.foldIndexed(emptyList<ParkingVisit>()) { i, acc, p ->
            UsualParkings.record(
                acc,
                destination,
                p,
                "P$i",
                i * 1000L,
            )
        }

    @Test
    fun `one visit is not yet a habit`() {
        assertNull(UsualParkings.usualFor(visits(parkingA), office))
    }

    @Test
    fun `two visits to the same car park make it usual even from another entrance`() {
        // Deuxième fois garé à 30 m de la première place, destination saisie à 100 m de la première.
        val near = GeoPoint(parkingA.latitude + 30 * m, parkingA.longitude)
        val list = UsualParkings.record(visits(parkingA), GeoPoint(office.latitude + 100 * m, 5.0), near, null, 5_000)
        val usual = UsualParkings.usualFor(list, office)!!
        assertEquals(2, usual.count)
        assertEquals("P0", usual.name)
    }

    @Test
    fun `the most used car park wins`() {
        val list = visits(parkingA, parkingB, parkingB, parkingA, parkingB)
        assertEquals(3, UsualParkings.usualFor(list, office)!!.count)
        assertEquals(parkingB.latitude, UsualParkings.usualFor(list, office)!!.parkingLat, 1e-9)
    }

    @Test
    fun `other destinations and far car parks are ignored`() {
        val elsewhere = GeoPoint(43.1, 5.1)
        assertNull(UsualParkings.usualFor(visits(parkingA, parkingA), elsewhere))
        val far = GeoPoint(43.0 + 1_500 * m, 5.0)
        assertTrue(visits(far, far).isEmpty())
    }

    @Test
    fun `usual car park goes first, with its map data when known`() {
        val usual = UsualParkings.usualFor(visits(parkingA, parkingA), office)
        val known = RankedPoi(Poi(7, PoiCategory.PARKING, "Parking du port", parkingA, emptyMap()), 200.0)
        val other = RankedPoi(Poi(8, PoiCategory.PARKING, "Parking gare", parkingB, emptyMap()), 250.0)
        val sorted = UsualParkings.withUsual(listOf(other, known), usual, office)
        assertEquals(listOf(7L, 8L), sorted.map { it.poi.id })
        assertTrue(sorted[0].usual)
        assertFalse(sorted[1].usual)
    }

    @Test
    fun `usual car park is proposed without network`() {
        val usual = UsualParkings.usualFor(visits(parkingA, parkingA), office)
        val sorted = UsualParkings.withUsual(emptyList(), usual, office)
        assertEquals(1, sorted.size)
        assertTrue(sorted[0].usual)
        assertEquals(200.0, sorted[0].distanceMeters, 1.0)
        assertEquals(sorted, UsualParkings.withUsual(sorted, null, office))
    }

    @Test
    fun `the list keeps at most 100 entries, oldest dropped`() {
        var list = emptyList<ParkingVisit>()
        repeat(120) { i ->
            list =
                UsualParkings.record(
                    list,
                    GeoPoint(40.0 + i * 0.01, 5.0),
                    GeoPoint(40.0 + i * 0.01, 5.0),
                    null,
                    i.toLong(),
                )
        }
        assertEquals(UsualParkings.MAX_ENTRIES, list.size)
        assertEquals(119L, list.first().lastEpochMs)
    }
}
