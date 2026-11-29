@file:Suppress("MaxLineLength")

package com.masar.data.routing

import org.junit.Assert.assertEquals
import org.junit.Test

class StreetNamesTest {

    private val tunisia =
        listOf("A1", "TAH 1", "ط س 1", "الطريق السريعة تونس", "سوسة", "صفاقس", "الطريق السريعة تونس - سوسة - صفاقس")

    @Test
    fun `one latin name is kept`() {
        assertEquals("A1", StreetNames.preferred(tunisia))
        assertEquals(
            "Serrez à gauche dans A1.",
            StreetNames.clean(
                "Serrez à gauche dans A1/TAH 1/ط س 1/الطريق السريعة تونس/سوسة/صفاقس/الطريق السريعة تونس - سوسة - صفاقس.",
                tunisia,
            ),
        )
    }

    @Test
    fun `arabic only names stay as they are`() = assertEquals("شارع غانا", StreetNames.preferred(listOf("شارع غانا")))

    @Test
    fun `first exit agreement`() = assertEquals(
        "Entrez dans le rond-point et prenez la 1re sortie.",
        StreetNames.clean("Entrez dans le rond-point et prenez la 1er sortie.", emptyList()),
    )
}
