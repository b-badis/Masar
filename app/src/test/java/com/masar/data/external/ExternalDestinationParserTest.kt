package com.masar.data.external

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalDestinationParserTest {

    private fun coords(d: ExternalDestination?) = d as ExternalDestination.Coordinates
    private fun query(d: ExternalDestination?) = (d as ExternalDestination.Query).text

    @Test
    fun `geo uri with coordinates and label`() {
        val d = coords(ExternalDestinationParser.fromUri("geo:48.8584,2.2945?q=48.8584,2.2945(Tour Eiffel)"))
        assertEquals(48.8584, d.point.latitude, 1e-9)
        assertEquals("Tour Eiffel", d.label)
    }

    @Test
    fun `geo uri with only an address`() {
        assertEquals(
            "12 rue de Rivoli, Paris",
            query(ExternalDestinationParser.fromUri("geo:0,0?q=12%20rue%20de%20Rivoli%2C%20Paris")),
        )
    }

    @Test
    fun `google navigation and maps links`() {
        assertEquals(
            36.8,
            coords(ExternalDestinationParser.fromUri("google.navigation:q=36.8,10.18")).point.latitude,
            1e-9,
        )
        assertEquals(
            "Gare de Lyon",
            query(
                ExternalDestinationParser.fromUri("https://www.google.com/maps/search/?api=1&query=x&q=Gare+de+Lyon"),
            ),
        )
        val place = coords(
            ExternalDestinationParser.fromUri(
                "https://www.google.com/maps/place/Mosqu%C3%A9e+de+Paris/@48.8419,2.3552,17z",
            ),
        )
        assertEquals("Mosquée de Paris", place.label)
        assertEquals(2.3552, place.point.longitude, 1e-9)
    }

    @Test
    fun `short links are flagged for resolution`() {
        assertTrue(ExternalDestinationParser.fromUri("https://maps.app.goo.gl/abc123") is ExternalDestination.ShortLink)
    }

    @Test
    fun `address is extracted from a shared Doctolib-like text`() {
        val text = """
            Votre rendez-vous avec Dr Martin
            Mardi 8 décembre à 14:30
            Cabinet médical
            12 rue des Lilas
            69003 Lyon
        """.trimIndent()
        assertEquals("12 rue des Lilas, 69003 Lyon", query(ExternalDestinationParser.fromSharedText(text)))
    }

    @Test
    fun `tunisian address with 4 digit postal code`() {
        assertEquals(
            "15 avenue Habib Bourguiba, 1000 Tunis",
            query(ExternalDestinationParser.fromSharedText("15 avenue Habib Bourguiba\n1000 Tunis")),
        )
    }

    @Test
    fun `shared map url inside a message`() {
        val text = "Rejoins-moi ici : https://maps.google.com/?q=36.8065,10.1815 à 18h"
        assertEquals(10.1815, coords(ExternalDestinationParser.fromSharedText(text)).point.longitude, 1e-9)
    }

    @Test
    fun `clipboard heuristics`() {
        assertTrue(ExternalDestinationParser.looksLikeAddress("8 rue de Rivoli 75004 Paris"))
        assertTrue(ExternalDestinationParser.looksLikeAddress("12 avenue Jean Jaurès"))
        assertFalse(ExternalDestinationParser.looksLikeAddress("Code de vérification : 123456"))
        assertFalse(ExternalDestinationParser.looksLikeAddress("Bonjour, à demain !"))
    }

    @Test
    fun `garbage gives null`() {
        assertNull(ExternalDestinationParser.fromUri("mailto:test@example.com"))
        assertNull(ExternalDestinationParser.fromSharedText("   "))
        assertNull(ExternalDestinationParser.fromUri("geo:abc"))
    }

    @Test
    fun `short links are recognised by their exact host only`() {
        assertTrue(ExternalDestinationParser.isShortLink("https://maps.app.goo.gl/AbC123"))
        assertTrue(ExternalDestinationParser.isShortLink("https://goo.gl/maps/xyz"))
        // Adresse piégée qui cite le domaine ailleurs : pas un lien court, rien n'est appelé.
        assertFalse(ExternalDestinationParser.isShortLink("https://site.exemple/?maps.app.goo.gl"))
        assertFalse(ExternalDestinationParser.isShortLink("https://maps.app.goo.gl.site.exemple/a"))
        assertFalse(ExternalDestinationParser.isShortLink("https://goo.gl/autre"))
        assertFalse(ExternalDestinationParser.isShortLink("javascript:maps.app.goo.gl"))
    }
}
