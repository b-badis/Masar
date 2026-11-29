@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.data.backup.Backup
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.prayer.MosqueSchedule
import com.masar.data.prayer.MosqueTime
import com.masar.data.prayer.Prayer
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.trips.TripRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UxBatchDTest {

    @Test
    fun `backup survives a round trip`() {
        val backup = Backup(
            home = Place.of("Maison", "Montreuil", GeoPoint(48.86, 2.44), PlaceKind.FAVORITE),
            history = listOf(Place.of("Gare de Lyon", "Paris 12e", GeoPoint(48.844, 2.374), PlaceKind.HISTORY)),
            avoidTolls = true,
            mosques = listOf(
                MosqueSchedule(
                    "Al-Fath",
                    48.89,
                    2.35,
                    mapOf(Prayer.ASR to MosqueTime(offsetMinutes = 10)),
                    jumua = "13:30",
                ),
            ),
            trips = listOf(TripRecord(1_700_000_000_000, 1_500, 12_000.0, "Travail", 48.892, 2.238)),
        )
        assertEquals(backup, Backup.decode(backup.encode()))
        assertNull(Backup.decode("{\"pas\":\"une sauvegarde\",\"version\":99}"))
        assertNull(Backup.decode("pas du json"))
    }

    @Test
    fun `parkings too low for the vehicle are left out`() {
        fun parking(height: String?) = Poi(
            1,
            PoiCategory.PARKING,
            null,
            GeoPoint(48.0, 2.0),
            listOfNotNull(
                height?.let {
                    "maxheight" to
                        it
                },
            ).toMap(),
        )
        assertEquals(1.9, parking("1.90").maxHeightMeters!!, 1e-9)
        assertEquals(2.1, parking("2,1 m").maxHeightMeters!!, 1e-9)
        assertTrue(parking("1.90").fitsHeight(null))
        assertFalse(parking("1.90").fitsHeight(2.2))
        assertTrue(parking("2.30").fitsHeight(2.2))
        assertTrue(parking(null).fitsHeight(2.5)) // hauteur inconnue : gardé
    }
}
