package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.data.offline.Departements
import com.masar.data.offline.PackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineRegionsTest {

    private val labels = mapOf(
        "ile-de-france" to "Île-de-France",
        "nouvelle-aquitaine" to "Nouvelle-Aquitaine",
        "auvergne-rhone-alpes" to "Auvergne-Rhône-Alpes",
        "corse" to "Corse",
        "tunisia" to "Tunisie",
    )

    @Test
    fun `map search finds a region by department, number, city or postcode`() {
        assertEquals(setOf("nouvelle-aquitaine"), Departements.matchingRegions("gironde", labels))
        assertEquals(setOf("nouvelle-aquitaine"), Departements.matchingRegions("33", labels))
        assertEquals(setOf("auvergne-rhone-alpes"), Departements.matchingRegions("Lyon", labels))
        assertEquals(setOf("auvergne-rhone-alpes"), Departements.matchingRegions("69003", labels))
        assertEquals(setOf("corse"), Departements.matchingRegions("20090", labels))
        assertEquals(setOf("auvergne-rhone-alpes"), Departements.matchingRegions("rhone alpes", labels))
        assertEquals(setOf("tunisia"), Departements.matchingRegions("Tunisie", labels))
        assertEquals(labels.keys, Departements.matchingRegions("", labels))
        assertEquals(96, Departements.all.size)
    }

    @Test
    fun `only packs around the point are read`() {
        val bretagne = PackInfo("bretagne", "Bretagne", "pack-bretagne.json.gz", bbox = listOf(47.2, -5.2, 48.9, -1.0))
        val legacy = PackInfo("ile-de-france", "Île-de-France", "pack-ile-de-france.json.gz")
        assertTrue(bretagne.mayCover(GeoPoint(48.11, -1.68))) // Rennes
        assertFalse(bretagne.mayCover(GeoPoint(48.85, 2.35))) // Paris
        assertTrue(legacy.mayCover(GeoPoint(43.3, 5.4))) // ancien pack sans emprise : lu pour vérifier
    }
}
