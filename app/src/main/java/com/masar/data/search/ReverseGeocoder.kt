package com.masar.data.search

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.network.execute
import java.io.IOException
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Adresse d'un point touché sur la carte : Base Adresse Nationale en France (précise au numéro), Photon
 * (OpenStreetMap) ailleurs ou si l'adresse BAN la plus proche est trop loin. Null hors ligne.
 */
class ReverseGeocoder(
    private val client: OkHttpClient,
    private val language: () -> String,
    private val banUrl: HttpUrl = "https://data.geopf.fr/geocodage/reverse".toHttpUrl(),
    private val photonUrl: HttpUrl = "https://photon.komoot.io/reverse".toHttpUrl(),
) {
    private val ban = BanPlaceSource(client)
    private val photon = PhotonPlaceSource(client, language)

    suspend fun placeAt(point: GeoPoint, tunisia: Boolean): Place? {
        val fromBan = if (tunisia) null else first(banUrl, point, ban::parse)
        if (fromBan != null && GeoMath.distanceMeters(fromBan.location, point) <= MAX_ADDRESS_DISTANCE_M) return fromBan
        return first(photonUrl.newBuilder().addQueryParameter("lang", language()).build(), point, photon::parse)
            ?: fromBan
    }

    private suspend fun first(url: HttpUrl, point: GeoPoint, parse: (String) -> List<Place>): Place? = try {
        val request = url.newBuilder()
            .addQueryParameter("lat", point.latitude.toString())
            .addQueryParameter("lon", point.longitude.toString())
            .addQueryParameter("limit", "1")
            .build()
        val response = client.execute(Request.Builder().url(request).build())
        if (response.isSuccessful) parse(response.body).firstOrNull() else null
    } catch (ignored: IOException) {
        null
    } catch (ignored: SerializationException) {
        null
    } catch (ignored: IllegalArgumentException) {
        null
    }

    private companion object {
        const val MAX_ADDRESS_DISTANCE_M = 80.0
    }
}
