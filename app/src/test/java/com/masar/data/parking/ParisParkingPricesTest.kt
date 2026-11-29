@file:Suppress("MaxLineLength")

package com.masar.data.parking

import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParisParkingPricesTest {

    private val prices = ParisParkingPrices(OkHttpClient())
    private fun row(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `official rates are attached to the nearby osm parking or added`() {
        val official = listOfNotNull(
            prices.parking(
                row(
                    """{"nom":"QUAI BRANLY","tarif_1h":4.8,"tarif_2h":9.6,"tarif_24h":36.2,"nb_places":543,"hauteur_max":190,"type_usagers":"tous","geo_point_2d":{"lat":48.8614,"lon":2.2990}}""",
                ),
            ),
            prices.parking(
                row(
                    """{"nom":"SUFFREN","tarif_1h":null,"type_usagers":"abonnés","geo_point_2d":{"lat":48.852,"lon":2.3018}}""",
                ),
            ),
            prices.parking(
                row(
                    """{"nom":"GRENELLE","tarif_1h":4.2,"type_usagers":"tous","geo_point_2d":{"lat":48.8550,"lon":2.2920}}""",
                ),
            ),
        )
        assertEquals(2, official.size) // le parking réservé aux abonnés est ignoré
        val osm = Poi(1, PoiCategory.PARKING, null, GeoPoint(48.8618, 2.2992), mapOf("fee" to "yes"))
        val merged = prices.merge(listOf(osm), official, GeoPoint(48.858, 2.294), 800)
        assertEquals(2, merged.size)
        assertEquals("QUAI BRANLY", merged[0].name)
        assertEquals(4.8, merged[0].hourlyPrice!!, 1e-9)
        assertEquals("1.90", merged[0].maxHeight)
        assertEquals(4.2, merged[1].hourlyPrice!!, 1e-9)
        assertNull(prices.parking(row("""{"nom":"X","type_usagers":"tous","geo_point_2d":{"lat":48.85,"lon":2.3}}""")))
    }
}
