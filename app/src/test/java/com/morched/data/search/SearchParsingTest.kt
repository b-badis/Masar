package com.morched.data.search

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchParsingTest {

    private val client = OkHttpClient()

    @Test
    fun `BAN feature collection is parsed`() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","geometry":{"type":"Point","coordinates":[2.3371,48.8606]},
               "properties":{"label":"8 Rue de Rivoli 75004 Paris","name":"8 Rue de Rivoli","postcode":"75004",
               "city":"Paris","type":"housenumber","score":0.97}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[2.35,48.85]},
               "properties":{"label":"Paris","name":"Paris","type":"municipality"}},
              {"type":"Feature","properties":{"label":"Sans géométrie"}}
            ]}
        """.trimIndent()
        val places = BanPlaceSource(client).parse(json)
        assertEquals(2, places.size)
        assertEquals("8 Rue de Rivoli", places[0].name)
        assertEquals("75004 Paris", places[0].address)
        assertEquals(48.8606, places[0].location.latitude, 1e-6)
        assertEquals(PlaceKind.CITY, places[1].kind)
    }

    @Test
    fun `Photon features are parsed with their kind`() {
        val json = """
            {"features":[
              {"geometry":{"coordinates":[10.1706,36.7977]},"properties":{"name":"Mosquée Zitouna",
               "street":"Rue Jamaa Ezzitouna","city":"Tunis","country":"Tunisie","osm_key":"amenity"}},
              {"geometry":{"coordinates":[10.18,36.8]},"properties":{"housenumber":"12","street":"Avenue Habib Bourguiba",
               "city":"Tunis","osm_key":"place","osm_value":"house"}}
            ]}
        """.trimIndent()
        val places = PhotonPlaceSource(client, language = { "fr" }).parse(json)
        assertEquals(2, places.size)
        assertEquals("Mosquée Zitouna", places[0].name)
        assertEquals(PlaceKind.POI, places[0].kind)
        assertEquals("Rue Jamaa Ezzitouna, Tunis, Tunisie", places[0].address)
        assertEquals("12 Avenue Habib Bourguiba", places[1].name)
    }

    @Test
    fun `business results use the matching establishment coordinates`() {
        val json = """
            {"results":[
              {"nom_complet":"BOULANGERIE DUPONT","siege":{"adresse":"1 RUE A 69001 LYON","latitude":"45.76","longitude":"4.83"},
               "matching_etablissements":[{"adresse":"5 RUE B 69002 LYON","latitude":"45.75","longitude":"4.82"}]},
              {"nom_complet":"SANS COORDONNEES","siege":{"adresse":"?"}}
            ],"total_results":2}
        """.trimIndent()
        val places = BusinessPlaceSource(client).parse(json)
        assertEquals(1, places.size)
        assertEquals("5 RUE B 69002 LYON", places[0].address)
        assertEquals(45.75, places[0].location.latitude, 1e-6)
        assertEquals(PlaceKind.BUSINESS, places[0].kind)
    }
}
