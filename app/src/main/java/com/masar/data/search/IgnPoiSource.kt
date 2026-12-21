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
 * Lieux nommés de l'IGN (Géoplateforme, index « poi » de la BD TOPO) : gymnases, piscines, hôpitaux, centres
 * médicaux, écoles, mairies, stades… en France, au plus près de moi. Gratuit, sans clé, même service que les
 * adresses (BAN).
 */
class IgnPoiSource(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://data.geopf.fr/geocodage/search".toHttpUrl(),
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("index", "poi")
            .addQueryParameter("limit", "7")
            .apply {
                near?.let {
                    addQueryParameter("lat", it.latitude.toString())
                    addQueryParameter("lon", it.longitude.toString())
                }
            }
            .build()
        val response = client.execute(Request.Builder().url(url).build())
        if (!response.isSuccessful) throw IOException("IGN lieux : HTTP ${response.code}")
        return parse(response.body)
    }

    internal fun parse(body: String): List<Place> =
        SearchJson.decodeFromString<FeatureCollection>(body).features.mapNotNull { it.toPlace() }

    @Serializable
    internal data class FeatureCollection(val features: List<Feature> = emptyList())

    @Serializable
    internal data class Feature(val geometry: Geometry? = null, val properties: Properties = Properties()) {
        fun toPlace(): Place? {
            val coordinates = geometry?.coordinates ?: return null
            if (coordinates.size < 2) return null
            val p = properties
            val name = p.toponym ?: p.name.firstOrNull() ?: return null
            // « Complexe sportif couvert · 91000 Évry-Courcouronnes » : la catégorie aide à choisir.
            val category = p.category.firstOrNull { it != GENERIC_CATEGORY }
                ?.replaceFirstChar { it.uppercase() }
            val town = listOfNotNull(p.postcode.firstOrNull(), p.city.firstOrNull()).joinToString(" ").ifBlank { null }
            val address = listOfNotNull(category, town).joinToString(" · ")
            return runCatching {
                Place.of(name, address, GeoPoint(latitude = coordinates[1], longitude = coordinates[0]), PlaceKind.POI)
            }.getOrNull()
        }
    }

    @Serializable
    internal data class Geometry(val coordinates: List<Double> = emptyList())

    @Serializable
    internal data class Properties(
        val toponym: String? = null,
        val name: List<String> = emptyList(),
        val category: List<String> = emptyList(),
        val postcode: List<String> = emptyList(),
        val city: List<String> = emptyList(),
    )

    private companion object {
        const val GENERIC_CATEGORY = "zone d'activité ou d'intérêt"
    }
}
