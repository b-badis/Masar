package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.data.offline.OfflinePack
import com.masar.data.search.OfflinePlaceSource
import com.masar.data.search.PlaceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recherche de lieux nommés dans les packs hors ligne (données inventées). */
class OfflinePlaceSearchTest {

    private val pack = OfflinePack.parse(
        """
        {"version":1,"region":"test","generated":"2026-12-01T00:00:00Z","bbox":[48.0,2.0,49.0,3.0],
         "pois":[["PHARMACY",48.501,2.501,"Pharmacie du Lac",{"addr:street":"Rue Verte","addr:city":"Villetest"}],
                 ["PHARMACY",48.900,2.900,"Pharmacie Lointaine",{}],
                 ["FUEL",48.502,2.502,"",{}]],
         "places":[[48.510,2.510,"Gymnase Jean Moulin","sport","Villetest"],
                   [48.700,2.700,"Gymnase Jean Moulin","sport","Autreville"],
                   [48.505,2.505,"Centre aquatique des Prés","pool",""],
                   [48.520,2.520,"Maison de santé Pasteur","health","Villetest"],
                   [48.530,2.530,"Lycée Victor Hugo","school","Villetest"]]}
        """.trimIndent(),
    )
    private val here = GeoPoint(48.5, 2.5)
    private val labels = mapOf("sport" to "Gymnase · complexe sportif", "pool" to "Piscine", "PHARMACY" to "Pharmacie")
    private val source = OfflinePlaceSource({ listOf(pack) }, { labels[it].orEmpty() }, Dispatchers.Unconfined)

    private fun search(query: String, near: GeoPoint? = here) = runBlocking { source.search(query, near) }

    @Test
    fun namedPlacesFoundNearestFirst() {
        val found = search("gymnase jean moulin")
        assertEquals(listOf("Villetest", "Autreville"), found.map { it.address.substringAfterLast(" · ") })
        assertTrue(found.all { it.kind == PlaceKind.POI })
    }

    @Test
    fun kindLabelFindsPlacesWithoutTheWordInTheirName() {
        assertEquals("Centre aquatique des Prés", search("piscine").first().name)
    }

    @Test
    fun accentsAndWordStartsAreEnough() {
        assertEquals("Lycée Victor Hugo", search("lycee vict").first().name)
        assertEquals("Maison de santé Pasteur", search("sante pasteur").first().name)
    }

    @Test
    fun poisOfThePackAreSearchableWithTheirAddress() {
        val found = search("pharmacie")
        assertEquals(listOf("Pharmacie du Lac", "Pharmacie Lointaine"), found.map { it.name })
        assertEquals("Pharmacie · Rue Verte, Villetest", found.first().address)
    }

    @Test
    fun cityAloneOrUnknownWordsGiveNothing() {
        assertTrue(search("villetest").isEmpty())
        assertTrue(search("zzz inconnu").isEmpty())
    }

    @Test
    fun noPositionOrNoPackGivesNothing() {
        assertTrue(search("gymnase", near = null).isEmpty())
        val empty = OfflinePlaceSource({ emptyList() }, { "" }, Dispatchers.Unconfined)
        assertTrue(runBlocking { empty.search("gymnase", here) }.isEmpty())
    }

    @Test
    fun oldPacksWithoutPlacesStillParse() {
        val old = OfflinePack.parse("""{"region":"old","pois":[["FUEL",48.5,2.5,"Station X",{}]]}""")
        assertEquals(1, old.names.size)
        assertEquals(1, old.poiCount)
    }
}
