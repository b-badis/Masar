package com.masar.data.places

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.core.network.execute
import com.masar.data.offline.OfflinePack
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lieux OpenStreetMap via l'API Overpass (gratuite, sans clé, usage raisonnable).
 * Deux formes de recherche : autour d'un point, ou dans un couloir autour d'une ligne (le trajet à venir).
 */
class PlacesRepository(
    client: OkHttpClient,
    /** Serveurs Overpass publics, essayés dans l'ordre : le premier est souvent surchargé (erreurs 429 / 502 / 504). */
    private val endpoints: List<HttpUrl> = DEFAULT_ENDPOINTS,
    /** Pack hors ligne couvrant un point, prioritaire sur le service en ligne (instantané, sans réseau). */
    private val offlinePack: suspend (GeoPoint) -> OfflinePack? = { null },
) {
    /** Overpass peut être lent quand il est chargé : délais plus longs que pour les autres services. */
    private val client = client.newBuilder()
        .readTimeout(OVERPASS_READ_TIMEOUT_S, TimeUnit.SECONDS)
        .callTimeout(OVERPASS_CALL_TIMEOUT_S, TimeUnit.SECONDS)
        .build()

    /** Pack couvrant chaque point de [line], ou null si un point n'est couvert par aucun pack. */
    private suspend fun offlineAlong(line: List<GeoPoint>): List<OfflinePack>? {
        val packs = mutableListOf<OfflinePack>()
        for (point in line) {
            val pack = packs.lastOrNull()?.takeIf { it.covers(point) } ?: offlinePack(point) ?: return null
            packs += pack
        }
        return packs
    }

    suspend fun around(category: PoiCategory, center: GeoPoint, radiusMeters: Int): Outcome<List<Poi>> {
        offlinePack(center)?.let { return Outcome.Success(it.around(category, center, radiusMeters)) }
        return query(category, around = "around:$radiusMeters,${center.latitude.fmt()},${center.longitude.fmt()}")
    }

    /** Lieux à moins de [radiusMeters] de la ligne [line] (points du trajet, dans l'ordre). */
    suspend fun alongLine(category: PoiCategory, line: List<GeoPoint>, radiusMeters: Int): Outcome<List<Poi>> {
        if (line.isEmpty()) return Outcome.Success(emptyList())
        // Hors ligne si chaque point du trajet est couvert par un pack (un trajet peut traverser plusieurs régions).
        offlineAlong(line)?.let { packs ->
            return Outcome.Success(
                line.zip(packs).flatMap { (point, pack) ->
                    pack.around(category, point, radiusMeters)
                }.distinctBy { it.id },
            )
        }
        val coordinates = line.joinToString(",") { "${it.latitude.fmt()},${it.longitude.fmt()}" }
        return query(category, around = "around:$radiusMeters,$coordinates")
    }

    /**
     * Radars répertoriés dans OpenStreetMap le long du trajet. Usage interne uniquement : ils servent à
     * construire des zones de danger et ne sont jamais affichés ni annoncés à leur position exacte.
     */
    suspend fun speedCamerasAlong(line: List<GeoPoint>): List<GeoPoint> {
        if (line.isEmpty()) return emptyList()
        val packs = offlineAlong(line)
        if (packs != null && line.size >= 2) {
            // Hors ligne : points des packs traversés à moins de 40 m du trajet (projection fine : DangerZones).
            val geometry = RouteGeometry(line)
            return packs.distinct().flatMap { it.cameras() }.distinct()
                .filter { geometry.project(it).offRouteMeters <= OFFLINE_CAMERA_METERS }
        }
        val coordinates = line.joinToString(",") { "${it.latitude.fmt()},${it.longitude.fmt()}" }
        val body = "[out:json][timeout:25];" +
            "node[highway=speed_camera](around:$CAMERA_RADIUS_M,$coordinates);out $MAX_CAMERAS;"
        return (queryBody(body, PoiCategory.FUEL) as? Outcome.Success)?.value?.map { it.location }.orEmpty()
    }

    private suspend fun query(category: PoiCategory, around: String): Outcome<List<Poi>> {
        val body = buildString {
            append("[out:json][timeout:15];(")
            category.overpassFilters.forEach { filter ->
                append("node").append(filter).append("(").append(around).append(");")
                append("way").append(filter).append("(").append(around).append(");")
            }
            append(");out center tags ").append(MAX_RESULTS).append(";")
        }
        return queryBody(body, category)
    }

    private suspend fun queryBody(body: String, category: PoiCategory): Outcome<List<Poi>> {
        var lastError: AppError = AppError.Network
        for (endpoint in endpoints) {
            when (val result = queryOnce(endpoint, body, category)) {
                is Outcome.Success -> return result
                is Outcome.Failure -> {
                    lastError = result.error
                    // Réponse illisible : inutile d'insister ailleurs. Surcharge ou réseau : serveur suivant.
                    if (result.error == AppError.InvalidData) return result
                }
            }
        }
        return Outcome.Failure(lastError)
    }

    private suspend fun queryOnce(endpoint: HttpUrl, body: String, category: PoiCategory): Outcome<List<Poi>> = try {
        val response = client.execute(
            Request.Builder().url(endpoint).post(FormBody.Builder().add("data", body).build()).build(),
        )
        if (!response.isSuccessful) {
            Outcome.Failure(AppError.Service(response.code))
        } else {
            Outcome.Success(parse(response.body, category))
        }
    } catch (ignored: IOException) {
        Outcome.Failure(AppError.Network)
    } catch (ignored: SerializationException) {
        Outcome.Failure(AppError.InvalidData)
    } catch (ignored: IllegalArgumentException) {
        Outcome.Failure(AppError.InvalidData)
    }

    internal fun parse(body: String, category: PoiCategory): List<Poi> =
        json.decodeFromString(OverpassResponse.serializer(), body).elements.mapNotNull { element ->
            val lat = element.lat ?: element.center?.lat ?: return@mapNotNull null
            val lon = element.lon ?: element.center?.lon ?: return@mapNotNull null
            runCatching {
                Poi(
                    id = element.id,
                    category = category,
                    name = element.tags["name"] ?: element.tags["brand"],
                    location = GeoPoint(lat, lon),
                    tags = element.tags,
                )
            }.getOrNull()
        }

    @Serializable
    internal data class OverpassResponse(val elements: List<Element> = emptyList())

    @Serializable
    internal data class Element(
        val id: Long = 0,
        val lat: Double? = null,
        val lon: Double? = null,
        val center: Center? = null,
        val tags: Map<String, String> = emptyMap(),
    )

    @Serializable
    internal data class Center(val lat: Double, val lon: Double)

    companion object {
        val DEFAULT_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter".toHttpUrl(),
            "https://overpass.kumi.systems/api/interpreter".toHttpUrl(),
            "https://overpass.private.coffee/api/interpreter".toHttpUrl(),
        )
        private const val MAX_RESULTS = 60
        private const val OVERPASS_READ_TIMEOUT_S = 30L
        private const val OVERPASS_CALL_TIMEOUT_S = 40L
        private const val OFFLINE_CAMERA_METERS = 40.0
        private const val MAX_CAMERAS = 500
        private const val CAMERA_RADIUS_M = 30
        private val json = Json { ignoreUnknownKeys = true }

        private fun Double.fmt(): String = String.format(Locale.ROOT, "%.5f", this)
    }
}
