@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.data.search.LocalMatcher
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.trips.LaunchSuggester
import com.masar.data.trips.TripRecord
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UxBatchATest {

    private val paris = ZoneId.of("Europe/Paris")
    private val home = Place.of("Maison", "12 rue des Lilas, Montreuil", GeoPoint(48.86, 2.44), PlaceKind.FAVORITE)
    private val work = Place.of("Travail", "La Défense", GeoPoint(48.892, 2.238), PlaceKind.FAVORITE)
    private val mosque = Place.of(
        "Grande Mosquée de Paris",
        "2 bis Place du Puits de l'Ermite",
        GeoPoint(48.842, 2.355),
        PlaceKind.HISTORY,
    )
    private val bakery = Place.of(
        "Boulangerie Utopie",
        "20 rue Jean-Pierre Timbaud",
        GeoPoint(48.866, 2.37),
        PlaceKind.HISTORY,
    )

    @Test
    fun `my places match with typos and without accents`() {
        val places = listOf(home, work, mosque, bakery)
        assertEquals(listOf(mosque), LocalMatcher.match("mosqué", places))
        assertEquals(listOf(mosque), LocalMatcher.match("grande mosqee", places))
        assertEquals(listOf(bakery), LocalMatcher.match("boulangerei", places))
        assertEquals(listOf(home), LocalMatcher.match("lilas", places))
        assertTrue(LocalMatcher.match("pharmacie", places).isEmpty())
    }

    @Test
    fun `most visited place first`() {
        val other = Place.of("Mosquée Al-Fath", "Paris 18e", GeoPoint(48.89, 2.35), PlaceKind.HISTORY)
        val result = LocalMatcher.match("mosquee", listOf(mosque, other), mapOf(other.name to 5, mosque.name to 1))
        assertEquals(listOf(other, mosque), result)
    }

    private fun trip(day: Int, hour: Int, place: Place) = TripRecord(
        ZonedDateTime.of(2026, 11, day, hour, 10, 0, 0, paris).toInstant().toEpochMilli(),
        1_500,
        12_000.0,
        place.name,
        place.location.latitude,
        place.location.longitude,
    )

    @Test
    fun `usual destination at this time of day`() {
        // Lundi 23 et mardi 24 novembre vers 19 h : la mosquée.
        val trips = listOf(trip(23, 19, mosque), trip(24, 19, mosque), trip(24, 8, work))
        val wednesdayEvening = ZonedDateTime.of(2026, 11, 25, 19, 30, 0, 0, paris)
        assertEquals(
            "Grande Mosquée de Paris",
            LaunchSuggester.suggest(wednesdayEvening, trips, home, work, GeoPoint(48.86, 2.44), paris)?.name,
        )
    }

    @Test
    fun `work in the morning, home in the evening, nothing when already there`() {
        val mondayMorning = ZonedDateTime.of(2026, 11, 30, 8, 0, 0, 0, paris)
        assertEquals(work, LaunchSuggester.suggest(mondayMorning, emptyList(), home, work, home.location, paris))
        val evening = ZonedDateTime.of(2026, 11, 30, 18, 0, 0, 0, paris)
        assertEquals(home, LaunchSuggester.suggest(evening, emptyList(), home, work, work.location, paris))
        assertNull(LaunchSuggester.suggest(evening, emptyList(), home, work, home.location, paris))
        assertNull(
            LaunchSuggester.suggest(
                ZonedDateTime.of(2026, 11, 30, 13, 0, 0, 0, paris),
                emptyList(),
                home,
                work,
                null,
                paris,
            ),
        )
    }
}
