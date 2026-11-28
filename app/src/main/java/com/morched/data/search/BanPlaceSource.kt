package com.morched.data.search

import com.morched.core.geo.GeoPoint
import com.morched.core.network.execute
import java.io.IOException
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Base Adresse Nationale (Géoplateforme IGN) : adresses françaises, gratuite et sans clé. */
class BanPlaceSource(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://data.geopf.fr/geocodage/search".toHttpUrl(),
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "5")
            .addQueryParameter("autocomplete", "1")
            .apply {
                near?.let {
                    addQueryParameter("lat", it.latitude.toString())
                    addQueryParameter("lon", it.longitude.toString())
                }
            }
            .build()
        val response = client.execute(Request.Builder().url(url).build())
        if (!response.isSuccessful) throw IOException("BAN : HTTP ${response.code}")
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
            val label = properties.label ?: return null
            val kind = when (properties.type) {
                "street" -> PlaceKind.STREET
                "municipality", "locality" -> PlaceKind.CITY
                else -> PlaceKind.ADDRESS
            }
            val name = properties.name ?: label
            val address = listOfNotNull(properties.postcode, properties.city).joinToString(" ")
            return runCatching {
                Place.of(name, address, GeoPoint(latitude = coordinates[1], longitude = coordinates[0]), kind)
            }.getOrNull()
        }
    }

    @Serializable
    internal data class Geometry(val coordinates: List<Double> = emptyList())

    @Serializable
    internal data class Properties(
        val label: String? = null,
        val name: String? = null,
        val postcode: String? = null,
        val city: String? = null,
        val type: String? = null,
    )
}
