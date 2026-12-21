package com.masar.data.search

import com.masar.core.geo.GeoPoint
import com.masar.core.network.execute
import java.io.IOException
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Recherche TomTom (avec la clé enregistrée dans Masar, sinon rien) : lieux, commerces, cliniques, salles de
 * sport et adresses, en France comme en Tunisie, au plus près de moi. La clé reste sur le téléphone et n'est
 * envoyée qu'à TomTom ; chaque recherche compte dans le quota gratuit de la clé.
 */
class TomTomPlaceSource(
    private val client: OkHttpClient,
    private val key: () -> String?,
    private val language: () -> String,
    private val baseUrl: HttpUrl = "https://api.tomtom.com/search/2/search/".toHttpUrl(),
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        // Sans clé, la source est absente (comptée comme indisponible, pas comme « aucun résultat »).
        val apiKey = key()?.trim()?.takeIf { it.isNotEmpty() } ?: throw IOException("TomTom : pas de clé")
        val url = baseUrl.newBuilder()
            .addPathSegment("$query.json")
            .addQueryParameter("key", apiKey)
            .addQueryParameter("limit", "8")
            .addQueryParameter("typeahead", "true")
            .addQueryParameter("language", tomTomLanguage(language()))
            .apply {
                near?.let {
                    addQueryParameter("lat", it.latitude.toString())
                    addQueryParameter("lon", it.longitude.toString())
                }
            }
            .build()
        val response = client.execute(Request.Builder().url(url).build())
        if (!response.isSuccessful) throw IOException("TomTom recherche : HTTP ${response.code}")
        return parse(response.body)
    }

    internal fun parse(body: String): List<Place> =
        SearchJson.decodeFromString<Response>(body).results.mapNotNull { it.toPlace() }

    @Serializable
    internal data class Response(val results: List<Result> = emptyList())

    @Serializable
    internal data class Result(
        val type: String? = null,
        val poi: Poi? = null,
        val address: Address = Address(),
        val position: Position? = null,
    ) {
        fun toPlace(): Place? {
            val at = position ?: return null
            val a = address
            val street = listOfNotNull(a.streetNumber, a.streetName).joinToString(" ").ifBlank { null }
            val town = listOfNotNull(a.postalCode, a.municipality).joinToString(" ").ifBlank { null }
            val name = poi?.name ?: street ?: a.municipality ?: a.freeformAddress ?: return null
            // « Salle de sport · 12 rue X, 1002 Tunis » : la catégorie aide à reconnaître le lieu.
            val category = poi?.categories?.firstOrNull()?.replaceFirstChar { it.uppercase() }
            val place = listOfNotNull(street.takeIf { it != name }, town).joinToString(", ").ifBlank { null }
            val kind = when {
                poi != null -> PlaceKind.POI
                type == "Street" -> PlaceKind.STREET
                type == "Geography" -> PlaceKind.CITY
                else -> PlaceKind.ADDRESS
            }
            return runCatching {
                Place.of(name, listOfNotNull(category, place).joinToString(" · "), GeoPoint(at.lat, at.lon), kind)
            }.getOrNull()
        }
    }

    @Serializable
    internal data class Poi(val name: String? = null, val categories: List<String> = emptyList())

    @Serializable
    internal data class Address(
        val streetNumber: String? = null,
        val streetName: String? = null,
        val municipality: String? = null,
        val postalCode: String? = null,
        val freeformAddress: String? = null,
    )

    @Serializable
    internal data class Position(val lat: Double, val lon: Double)

    private companion object {
        /** Langue des noms et catégories : arabe, anglais, sinon français. */
        fun tomTomLanguage(code: String) = when (code) {
            "ar" -> "ar"
            "en" -> "en-GB"
            else -> "fr-FR"
        }
    }
}
