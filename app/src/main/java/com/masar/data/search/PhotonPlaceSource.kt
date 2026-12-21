package com.masar.data.search

import com.masar.core.geo.GeoPoint
import com.masar.core.network.execute
import java.io.IOException
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Photon (OpenStreetMap) : commerces, lieux et adresses en France et en Tunisie, sans clé. */
class PhotonPlaceSource(
    private val client: OkHttpClient,
    private val language: () -> String,
    private val baseUrl: HttpUrl = "https://photon.komoot.io/api/".toHttpUrl(),
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "8")
            .addQueryParameter("lang", language())
            .apply {
                near?.let {
                    addQueryParameter("lat", it.latitude.toString())
                    addQueryParameter("lon", it.longitude.toString())
                }
            }
            .build()
        // Serveur public parfois saturé : un second essai rattrape la plupart des échecs passagers.
        val request = Request.Builder().url(url).build()
        val response = runCatching { client.execute(request) }
            .recoverCatching { first -> if (first is IOException) client.execute(request) else throw first }
            .getOrThrow()
        if (!response.isSuccessful) throw IOException("Photon : HTTP ${response.code}")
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
            val streetLine = listOfNotNull(p.housenumber, p.street).joinToString(" ").ifBlank { null }
            val name = p.name ?: streetLine ?: p.city ?: return null
            val address = listOfNotNull(
                streetLine.takeIf { it != name },
                listOfNotNull(p.postcode, p.city).joinToString(" ").ifBlank { null },
                p.country,
            ).joinToString(", ")
            val kind = when {
                p.osmKey == "place" -> PlaceKind.CITY
                p.osmKey == "highway" -> PlaceKind.STREET
                p.osmKey in POI_KEYS -> PlaceKind.POI
                else -> PlaceKind.ADDRESS
            }
            return runCatching {
                Place.of(name, address, GeoPoint(latitude = coordinates[1], longitude = coordinates[0]), kind)
            }.getOrNull()
        }
    }

    @Serializable
    internal data class Geometry(val coordinates: List<Double> = emptyList())

    @Serializable
    internal data class Properties(
        val name: String? = null,
        val housenumber: String? = null,
        val street: String? = null,
        val postcode: String? = null,
        val city: String? = null,
        val country: String? = null,
        @kotlinx.serialization.SerialName("osm_key") val osmKey: String? = null,
    )

    private companion object {
        val POI_KEYS = setOf("amenity", "shop", "tourism", "leisure", "office", "craft", "healthcare", "building")
    }
}
