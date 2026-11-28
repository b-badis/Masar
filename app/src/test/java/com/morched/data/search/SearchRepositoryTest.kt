package com.morched.data.search

import com.morched.core.common.AppError
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint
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
}
