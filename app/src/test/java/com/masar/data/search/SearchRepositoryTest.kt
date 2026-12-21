package com.masar.data.search

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRepositoryTest {

    private fun place(name: String, lat: Double, lon: Double = 2.0) =
        Place.of(name, "", GeoPoint(lat, lon), PlaceKind.ADDRESS)

    private class FakeSource(private val result: () -> List<Place>) : PlaceSource {
        override suspend fun search(query: String, near: GeoPoint?) = result()
    }

    @Test
    fun `results are interleaved and duplicates removed`() {
        val merged = SearchRepository.merge(
            listOf(
                listOf(place("Gare de Lyon", 48.844), place("Lyon", 45.76)),
                listOf(place("gare de lyon", 48.8441), place("Café de Lyon", 48.85)),
            ),
        )
        assertEquals(listOf("Gare de Lyon", "Lyon", "Café de Lyon"), merged.map { it.name })
    }

    @Test
    fun `normalization ignores accents and case`() {
        assertEquals("mosquee", SearchRepository.normalize(" Mosquée "))
    }

    @Test
    fun `a failing source is ignored`() = runTest {
        val repository = SearchRepository(
            listOf(FakeSource { throw IOException("hors ligne") }, FakeSource { listOf(place("Tunis", 36.8)) }),
        )
        val result = repository.search("tunis", near = null)
        assertEquals(listOf("Tunis"), (result as Outcome.Success).value.map { it.name })
    }

    @Test
    fun `network error when every source fails`() = runTest {
        val repository = SearchRepository(listOf(FakeSource { throw IOException("hors ligne") }))
        assertEquals(Outcome.Failure(AppError.Network), repository.search("tunis", near = null))
    }

    @Test
    fun `a nearby place with the right name beats a far namesake`() {
        val here = GeoPoint(48.63, 2.44)
        val ranked = SearchRepository.rank(
            "gymnase",
            listOf(
                listOf(place("Gymnase", 48.70, 2.00), place("Rue du Gymnase", 48.55, 2.65)),
                listOf(
                    Place.of("Gymnase Carpentier", "Complexe sportif couvert", GeoPoint(48.638, 2.434), PlaceKind.POI),
                ),
                listOf(Place.of("LE GYMNASE", "Saint-Julien", GeoPoint(47.27, -1.46), PlaceKind.BUSINESS)),
            ),
            here,
        )
        assertEquals("Gymnase Carpentier", ranked.first().name)
        assertEquals("LE GYMNASE", ranked.last().name)
    }

    @Test
    fun `every typed word must match to come first`() {
        val ranked = SearchRepository.rank(
            "centre medical evry",
            listOf(
                listOf(place("Centre Médical", 48.0)),
                listOf(Place.of("Centre Médical des Mazières", "91000 Évry", GeoPoint(48.63, 2.44), PlaceKind.POI)),
            ),
            near = null,
        )
        assertEquals("Centre Médical des Mazières", ranked.first().name)
    }

    @Test
    fun `places at the other end of the world are dropped when something is near`() {
        val here = GeoPoint(48.63, 2.44)
        val ranked = SearchRepository.rank(
            "centre medical",
            listOf(listOf(place("Centre Médical", -21.0, 55.5), place("Centre médical", 48.6, 2.4))),
            here,
        )
        assertEquals(1, ranked.size)
    }

    @Test
    fun `the same place from two sources is shown once`() {
        val ranked = SearchRepository.rank(
            "piscine",
            listOf(
                listOf(Place.of("Piscine J. Taris", "Piscine", GeoPoint(48.6300, 2.4400), PlaceKind.POI)),
                listOf(Place.of("Piscine J. Taris", "Évry", GeoPoint(48.6310, 2.4410), PlaceKind.POI)),
            ),
            near = null,
        )
        assertEquals(1, ranked.size)
    }

    @Test
    fun `IGN named places are read with their category and town`() {
        val body = """
            {"features":[{"geometry":{"coordinates":[2.43406,48.638641]},"properties":{
            "name":["Gymnase Carpentier"],"toponym":"Gymnase Carpentier",
            "category":["complexe sportif couvert","zone d'activité ou d'intérêt"],
            "postcode":["91000","91080"],"city":["Évry-Courcouronnes"]}}]}
        """.trimIndent()
        val place = IgnPoiSource(okhttp3.OkHttpClient()).parse(body).single()
        assertEquals("Gymnase Carpentier", place.name)
        assertEquals("Complexe sportif couvert · 91000 Évry-Courcouronnes", place.address)
        assertEquals(PlaceKind.POI, place.kind)
    }

    @Test
    fun `a source that never answers is skipped`() = runTest {
        val slow = object : PlaceSource {
            override suspend fun search(query: String, near: GeoPoint?): List<Place> {
                kotlinx.coroutines.delay(60_000)
                return emptyList()
            }
        }
        val repository = SearchRepository(listOf(slow, FakeSource { listOf(place("Tunis", 36.8)) }), timeoutMs = 100)
        val result = repository.search("tunis", near = null)
        assertEquals(listOf("Tunis"), (result as Outcome.Success).value.map { it.name })
    }

    @Test
    fun `TomTom places are read with their category, street and town`() {
        val body = """
            {"results":[
              {"type":"POI","poi":{"name":"Clinique Test","categories":["hospital"]},
               "address":{"streetNumber":"12","streetName":"Rue Imaginaire","postalCode":"1002",
               "municipality":"Tunis"},"position":{"lat":36.81,"lon":10.18}},
              {"type":"Street","address":{"streetName":"Avenue Inventée","municipality":"Sousse"},
               "position":{"lat":35.82,"lon":10.63}},
              {"type":"POI","poi":{"name":"Sans position"},"address":{}}
            ]}
        """.trimIndent()
        val source = TomTomPlaceSource(okhttp3.OkHttpClient(), key = { "x" }, language = { "fr" })
        val places = source.parse(body)
        assertEquals(listOf("Clinique Test", "Avenue Inventée"), places.map { it.name })
        assertEquals("Hospital · 12 Rue Imaginaire, 1002 Tunis", places[0].address)
        assertEquals(PlaceKind.POI, places[0].kind)
        assertEquals(PlaceKind.STREET, places[1].kind)
    }

    @Test
    fun `without a TomTom key the source is simply absent`() = runTest {
        val tomTom = TomTomPlaceSource(okhttp3.OkHttpClient(), key = { "" }, language = { "fr" })
        val repository = SearchRepository(listOf(tomTom, FakeSource { listOf(place("Tunis", 36.8)) }))
        assertEquals(listOf("Tunis"), (repository.search("tunis", null) as Outcome.Success).value.map { it.name })
        assertEquals(Outcome.Failure(AppError.Network), SearchRepository(listOf(tomTom)).search("tunis", null))
    }
}
