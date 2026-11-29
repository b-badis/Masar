package com.masar.data.parking

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Tarifs des parkings de Paris en direct (Open Data Paris, « stationnement-en-ouvrage ») : utile quand les
 * données hors ligne ne sont pas installées ou pas à jour. Mêmes règles que les packs : rattachement au parking
 * OpenStreetMap à moins de 80 m, sinon ajout ; parkings réservés aux abonnés ignorés.
 */
class ParisParkingPrices(
    client: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val base: HttpUrl = DEFAULT_BASE,
) {
    private val client = client.newBuilder().callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun enrich(parkings: List<Poi>, center: GeoPoint, radiusMeters: Int): List<Poi> = withContext(io) {
        if (!inParis(center)) return@withContext parkings
        val official = fetch(center, radiusMeters) ?: return@withContext parkings
        merge(parkings, official, center, radiusMeters)
    }

    internal fun merge(parkings: List<Poi>, official: List<Poi>, center: GeoPoint, radiusMeters: Int): List<Poi> {
        val result = parkings.toMutableList()
        official.forEach { park ->
            val index = result.indices
                .filter { result[it].category == PoiCategory.PARKING }
                .minByOrNull { GeoMath.distanceMeters(result[it].location, park.location) }
            val near = index?.takeIf { GeoMath.distanceMeters(result[it].location, park.location) <= MATCH_METERS }
            if (near != null) {
                val poi = result[near]
                result[near] =
                    poi.copy(
                        name = poi.name ?: park.name,
                        tags =
                        park.tags + poi.tags.filterKeys { !it.startsWith("price:") },
                    )
            } else if (GeoMath.distanceMeters(center, park.location) <= radiusMeters) {
                result += park
            }
        }
        return result
    }

    private fun fetch(center: GeoPoint, radiusMeters: Int): List<Poi>? {
        val url = base.newBuilder()
            .addQueryParameter(
                "select",
                "nom,tarif_1h,tarif_2h,tarif_24h,nb_places,hauteur_max,type_usagers,url,geo_point_2d",
            )
            .addQueryParameter(
                "where",
                "within_distance(geo_point_2d, geom'POINT(${f(
                    center.longitude,
                )} ${f(center.latitude)})', ${radiusMeters}m)",
            )
            .addQueryParameter("limit", "100")
            .build()
        val text = try {
            client.newCall(Request.Builder().url(url).build()).execute().use {
                if (it.isSuccessful) it.body?.string() else null
            }
        } catch (ignored: IOException) {
            null
        } ?: return null
        return try {
            json.parseToJsonElement(text).jsonObject["results"]?.jsonArray.orEmpty().mapNotNull(::parking)
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }

    internal fun parking(element: JsonElement): Poi? {
        val row = element.jsonObject
        if (row.text("type_usagers")?.lowercase(Locale.ROOT)?.startsWith("abonn") == true) return null
        val location = point(row["geo_point_2d"])
        val tags = tags(row)
        if (location == null || tags.keys.none { it.startsWith("price:") }) return null
        val name = row.text("nom")
        val allTags = tags + listOfNotNull(name?.let { "name" to it })
        return Poi(
            ID_BASE + "${location.latitude},${location.longitude}".hashCode(),
            PoiCategory.PARKING,
            name,
            location,
            allTags,
        )
    }

    private fun tags(row: JsonObject): Map<String, String> = buildMap {
        row.number("tarif_1h")?.let { put("price:1h", money(it)) }
        row.number("tarif_2h")?.let { put("price:2h", money(it)) }
        row.number("tarif_24h")?.let { put("price:24h", money(it)) }
        row.number("nb_places")?.let { put("capacity", it.toInt().toString()) }
        row.number("hauteur_max")?.takeIf { it > MIN_HEIGHT_CM }?.let { put("maxheight", money(it / CM_PER_M)) }
        row.text("url")?.takeIf { it.startsWith("http") }?.let { put("website", it) }
        if (keys.any { it.startsWith("price:") }) put("fee", "yes")
    }

    private fun point(element: JsonElement?): GeoPoint? {
        val point = element as? JsonObject
        val lat = point?.get("lat")?.jsonPrimitive?.doubleOrNull
        val lon = point?.get("lon")?.jsonPrimitive?.doubleOrNull
        return if (lat == null || lon == null) null else runCatching { GeoPoint(lat, lon) }.getOrNull()
    }

    private fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.contentOrNull?.takeIf {
        it.isNotBlank() &&
            it != "None"
    }
    private fun JsonObject.number(name: String) = get(name)?.jsonPrimitive?.doubleOrNull
    private fun money(value: Double) = "%.2f".format(Locale.ROOT, value)

    private fun inParis(p: GeoPoint) = p.latitude in PARIS_LAT && p.longitude in PARIS_LON

    private fun f(value: Double) = "%.5f".format(Locale.ROOT, value)

    private companion object {
        const val CALL_TIMEOUT_S = 15L
        const val MATCH_METERS = 80.0
        const val MIN_HEIGHT_CM = 100.0
        const val CM_PER_M = 100.0
        const val ID_BASE = 7_000_000_000_000L
        val PARIS_LAT = 48.80..48.92
        val PARIS_LON = 2.22..2.48
        val DEFAULT_BASE = (
            "https://opendata.paris.fr/api/explore/v2.1/catalog/datasets/" +
                "stationnement-en-ouvrage/records"
            ).toHttpUrl()
    }
}
