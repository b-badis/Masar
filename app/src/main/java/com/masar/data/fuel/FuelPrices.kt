package com.masar.data.fuel

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Carburants publiés par prix-carburants.gouv.fr ; [field] est le préfixe des colonnes de l'API. */
enum class FuelType(val field: String) {
    GAZOLE("gazole"),
    E10("e10"),
    SP95("sp95"),
    SP98("sp98"),
    E85("e85"),
    GPLC("gplc"),
}

/** Prix d'une station : euros par litre et date de mise à jour, par carburant. */
data class StationPrices(val location: GeoPoint, val prices: Map<FuelType, Double>, val updated: Map<FuelType, Instant>)

/** Étiquettes ajoutées aux stations OpenStreetMap : « fuel:price:GAZOLE » = « 1.729 », « fuel:updated:GAZOLE ». */
fun Poi.fuelPrice(type: FuelType): Double? = tags[PRICE_TAG + type.name]?.toDoubleOrNull()

fun Poi.fuelUpdated(type: FuelType): Instant? = tags[UPDATED_TAG + type.name]?.let {
    runCatching { Instant.parse(it) }.getOrNull()
}

private const val PRICE_TAG = "fuel:price:"
private const val UPDATED_TAG = "fuel:updated:"

/**
 * Prix des carburants en France (FEATURES N4) : flux officiel instantané (data.economie.gouv.fr, Licence Ouverte),
 * sans clé. Chaque station OpenStreetMap reçoit les prix de la station officielle la plus proche (120 m au plus).
 */
class FuelPriceRepository(
    client: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: Clock = Clock.systemUTC(),
    private val base: HttpUrl = DEFAULT_BASE,
) {
    private val client = client.newBuilder().callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val cache = mutableMapOf<String, Pair<Instant, List<StationPrices>>>()

    /** Ajoute les prix aux stations-service de [pois] ; les autres lieux sont rendus tels quels. */
    suspend fun enrich(pois: List<Poi>): List<Poi> = withContext(io) {
        val stations = pois.filter { it.category == PoiCategory.FUEL && inFrance(it.location) }
        if (stations.isEmpty()) return@withContext pois
        val official = fetch(stations.map { it.location }) ?: return@withContext pois
        pois.map { poi ->
            if (poi.category != PoiCategory.FUEL) return@map poi
            val match = official.minByOrNull { GeoMath.distanceMeters(it.location, poi.location) }
                ?.takeIf { GeoMath.distanceMeters(it.location, poi.location) <= MATCH_METERS }
                ?: return@map poi
            poi.copy(
                tags =
                poi.tags +
                    match.prices.map { (type, price) -> PRICE_TAG + type.name to "%.3f".format(Locale.ROOT, price) } +
                    match.updated.map { (type, time) -> UPDATED_TAG + type.name to time.toString() },
            )
        }
    }

    /**
     * Prix médian de [type] dans les stations à environ 8 km de [point] (prix officiels du jour) ;
     * null hors de France ou si aucune station ne le vend.
     */
    suspend fun medianPriceNear(point: GeoPoint, type: FuelType): Double? = withContext(io) {
        if (!inFrance(point)) return@withContext null
        val around = listOf(
            GeoPoint(point.latitude - NEAR_DEG, point.longitude - NEAR_DEG),
            GeoPoint(point.latitude + NEAR_DEG, point.longitude + NEAR_DEG),
        )
        val prices = fetch(around)?.mapNotNull { it.prices[type] }?.sorted().orEmpty()
        if (prices.isEmpty()) null else prices[prices.size / 2]
    }

    private suspend fun fetch(points: List<GeoPoint>): List<StationPrices>? {
        val south = points.minOf { it.latitude } - MARGIN
        val north = points.maxOf { it.latitude } + MARGIN
        val west = points.minOf { it.longitude } - MARGIN
        val east = points.maxOf { it.longitude } + MARGIN
        if ((north - south) * (east - west) > MAX_AREA_DEG2) return null
        val key = listOf(south, west, north, east).joinToString { "%.2f".format(Locale.ROOT, it) }
        val now = clock.instant()
        mutex.withLock {
            cache[key]?.takeIf { now.epochSecond - it.first.epochSecond < TTL_S }?.let { return it.second }
        }
        val select = (
            listOf("geom") + FuelType.entries.flatMap {
                listOf("${it.field}_prix", "${it.field}_maj")
            }
            ).joinToString(",")
        val url = base.newBuilder()
            .addQueryParameter("select", select)
            .addQueryParameter("where", "in_bbox(geom, ${f(south)}, ${f(west)}, ${f(north)}, ${f(east)})")
            .build()
        val stations = download(url)?.let { text -> runCatching { parse(text) }.getOrNull() } ?: return null
        mutex.withLock { cache[key] = now to stations }
        return stations
    }

    private fun download(url: HttpUrl): String? = try {
        client.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    } catch (ignored: IOException) {
        null
    }

    private fun f(value: Double) = "%.5f".format(Locale.ROOT, value)

    fun parse(text: String): List<StationPrices> = json.parseToJsonElement(text).jsonArray.mapNotNull(::station)

    private fun station(element: JsonElement): StationPrices? {
        val row = element.jsonObject
        val location = point(row["geom"])
        val prices = FuelType.entries.mapNotNull { type ->
            row["${type.field}_prix"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0 }?.let { type to it }
        }.toMap()
        if (location == null || prices.isEmpty()) return null
        val updated = FuelType.entries.mapNotNull { type ->
            row["${type.field}_maj"]?.jsonPrimitive?.contentOrNull
                ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() }
                ?.let { type to it }
        }.toMap()
        return StationPrices(location, prices, updated)
    }

    private fun point(element: JsonElement?): GeoPoint? {
        val geom = element as? kotlinx.serialization.json.JsonObject
        val lat = geom?.get("lat")?.jsonPrimitive?.doubleOrNull
        val lon = geom?.get("lon")?.jsonPrimitive?.doubleOrNull
        return if (lat == null || lon == null) null else runCatching { GeoPoint(lat, lon) }.getOrNull()
    }

    private fun inFrance(p: GeoPoint) = p.latitude in FRANCE_LAT && p.longitude in FRANCE_LON

    companion object {
        private const val CALL_TIMEOUT_S = 20L
        private const val MATCH_METERS = 120.0
        private const val MARGIN = 0.01
        private const val NEAR_DEG = 0.07
        private const val MAX_AREA_DEG2 = 9.0
        private const val TTL_S = 600L
        private val FRANCE_LAT = 41.0..51.5
        private val FRANCE_LON = -5.5..10.0
        val DEFAULT_BASE = (
            "https://data.economie.gouv.fr/api/explore/v2.1/catalog/datasets/" +
                "prix-des-carburants-en-france-flux-instantane-v2/exports/json"
            ).toHttpUrl()
    }
}
