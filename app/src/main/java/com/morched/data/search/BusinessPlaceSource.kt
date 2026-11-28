package com.morched.data.search

import com.morched.core.geo.GeoPoint
import com.morched.core.network.execute
import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** API Recherche d'entreprises (api.gouv.fr) : entreprises françaises par nom, gratuite et sans clé. */
class BusinessPlaceSource(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://recherche-entreprises.api.gouv.fr/search".toHttpUrl(),
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("per_page", "5")
            .addQueryParameter("etat_administratif", "A")
            .build()
        val response = client.execute(Request.Builder().url(url).build())
        if (!response.isSuccessful) throw IOException("Entreprises : HTTP ${response.code}")
        return parse(response.body)
    }

    internal fun parse(body: String): List<Place> =
        SearchJson.decodeFromString<Results>(body).results.mapNotNull { it.toPlace() }

    @Serializable
    internal data class Results(val results: List<Company> = emptyList())

    @Serializable
    internal data class Company(
        @SerialName("nom_complet") val name: String? = null,
        val siege: Establishment? = null,
        @SerialName("matching_etablissements") val matching: List<Establishment> = emptyList(),
    ) {
        fun toPlace(): Place? {
            val establishment = matching.firstOrNull { it.point() != null } ?: siege ?: return null
            val point = establishment.point() ?: return null
            val label = name ?: return null
            return Place.of(label, establishment.address.orEmpty(), point, PlaceKind.BUSINESS)
        }
    }

    @Serializable
    internal data class Establishment(
        @SerialName("adresse") val address: String? = null,
        val latitude: String? = null,
        val longitude: String? = null,
    ) {
        fun point(): GeoPoint? {
            val lat = latitude?.toDoubleOrNull() ?: return null
            val lon = longitude?.toDoubleOrNull() ?: return null
            return runCatching { GeoPoint(latitude = lat, longitude = lon) }.getOrNull()
        }
    }
}
