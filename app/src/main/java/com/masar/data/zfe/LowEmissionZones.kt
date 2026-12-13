package com.masar.data.zfe

import android.content.Context
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Vignette Crit'Air de la voiture : 0 (électrique, hydrogène) à 5, ou non classée (véhicules anciens).
 * Plus le rang est élevé, plus la voiture est polluante.
 */
enum class CritAir(val rank: Int) {
    ZERO(0),
    ONE(1),
    TWO(2),
    THREE(3),
    FOUR(4),
    FIVE(5),
    UNCLASSIFIED(6),
}

/** Période d'une zone à faibles émissions (Base nationale des ZFE, transport.data.gouv.fr). */
data class LowEmissionZone(
    val id: String,
    val name: String?,
    /** Rang Crit'Air à partir duquel les voitures sont interdites (V3 → Crit'Air 3, 4, 5 et non classées). */
    val forbiddenFromRank: Int,
    /** Horaires d'interdiction tels que publiés (« 24/7 », « Mo-Fr 08:00-20:00 »…). */
    val hours: String?,
    val start: LocalDate?,
    val end: LocalDate?,
    val infoUrl: String?,
    /** Anneaux des polygones (contour et trous) : un point est dedans s'il est entouré un nombre impair de fois. */
    val rings: List<List<GeoPoint>>,
) {
    private val minLat = rings.minOf { r -> r.minOf { it.latitude } }
    private val maxLat = rings.maxOf { r -> r.maxOf { it.latitude } }
    private val minLon = rings.minOf { r -> r.minOf { it.longitude } }
    private val maxLon = rings.maxOf { r -> r.maxOf { it.longitude } }

    /** Longueur totale des contours (m) : le serveur d'itinéraires ne contourne que les petites zones. */
    val perimeterMeters: Double = rings.sumOf { ring ->
        ring.zipWithNext { a, b -> com.masar.core.geo.GeoMath.distanceMeters(a, b) }.sum()
    }

    /** Assez petite pour être contournée par le serveur d'itinéraires (limite d'environ 10 km de contour). */
    val avoidable: Boolean get() = perimeterMeters <= MAX_AVOID_PERIMETER_M

    fun isActive(day: LocalDate): Boolean =
        (start == null || !day.isBefore(start)) && (end == null || !day.isAfter(end))

    fun forbids(vehicle: CritAir): Boolean = vehicle.rank >= forbiddenFromRank

    /**
     * Interdiction en vigueur à [at] : période de validité, puis horaires publiés (« Mo-Fr 08:00-20:00 »).
     * Horaires illisibles : on considère la zone active (prudence).
     */
    fun activeAt(at: LocalDateTime): Boolean =
        isActive(at.toLocalDate()) && (isAllDay || com.masar.data.places.OpeningHours.isOpen(hours, at) != false)

    val isAllDay: Boolean get() = hours.isNullOrBlank() ||
        hours == "24/7" ||
        hours.contains("00:00-00:00") ||
        hours.contains("00:00-24:00")

    operator fun contains(point: GeoPoint): Boolean {
        if (point.latitude !in minLat..maxLat || point.longitude !in minLon..maxLon) return false
        var inside = false
        rings.forEach { ring -> if (ring.encloses(point)) inside = !inside }
        return inside
    }
}

private const val MAX_AVOID_PERIMETER_M = 9_500.0

/** La voiture n'a pas le droit d'entrer dans [zone] (à ces [hours]) : le trajet la traverse. */
data class ZfeWarning(val zone: LowEmissionZone, val vehicle: CritAir, val destinationInside: Boolean)

/** Entrée dans une ZFE interdite, à [alongMeters] du début de l'itinéraire du guidage. */
data class ZfeEntry(val zone: LowEmissionZone, val alongMeters: Double)

object LowEmissionZoneCheck {
    private const val STEP_M = 250.0
    private const val ENTRY_STEP_M = 100.0

    /**
     * Première zone interdite à la vignette [vehicle] que traverse le trajet, active aujourd'hui et, quand
     * [during] est donné (départ, arrivée), en vigueur à l'un de ces moments (zones limitées aux heures de jour).
     */
    fun check(
        zones: List<LowEmissionZone>,
        route: RouteGeometry,
        vehicle: CritAir,
        today: LocalDate,
        during: List<LocalDateTime> = emptyList(),
    ): ZfeWarning? {
        val relevant = zones.filter { z ->
            z.isActive(today) && z.forbids(vehicle) && (during.isEmpty() || during.any { z.activeAt(it) })
        }
        if (relevant.isEmpty()) return null
        val samples = route.sample(0.0, route.lengthMeters, STEP_M) + route.points.last()
        val zone = relevant.firstOrNull { z -> samples.any { it in z } } ?: return null
        return ZfeWarning(zone, vehicle, route.points.last() in zone)
    }

    /** Une ZFE active aujourd'hui sur le trajet, quelle que soit la vignette (vignette pas encore indiquée). */
    fun anyCrossed(zones: List<LowEmissionZone>, route: RouteGeometry, today: LocalDate): LowEmissionZone? {
        val active = zones.filter { it.isActive(today) }
        if (active.isEmpty()) return null
        val samples = route.sample(0.0, route.lengthMeters, STEP_M) + route.points.last()
        return active.firstOrNull { z -> samples.any { it in z } }
    }

    /**
     * Guidage : où l'itinéraire entre dans une zone interdite à [vehicle] et en vigueur à [at]. Une zone où
     * l'on se trouve déjà au départ est ignorée (trop tard pour prévenir, le conducteur le sait).
     */
    fun entry(zones: List<LowEmissionZone>, route: RouteGeometry, vehicle: CritAir, at: LocalDateTime): ZfeEntry? {
        val start = route.points.firstOrNull() ?: return null
        val relevant = zones.filter { it.forbids(vehicle) && it.activeAt(at) && start !in it }
        if (relevant.isEmpty()) return null
        route.sample(0.0, route.lengthMeters, ENTRY_STEP_M).forEachIndexed { i, point ->
            relevant.firstOrNull { point in it }?.let { return ZfeEntry(it, i * ENTRY_STEP_M) }
        }
        return null
    }
}

/** Lecture du GeoJSON de la Base nationale des ZFE (aires). Logique pure, testée unitairement. */
object LowEmissionZoneParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<LowEmissionZone> = try {
        json.parseToJsonElement(text).jsonObject["features"]?.jsonArray.orEmpty().mapNotNull { feature ->
            runCatching { zone(feature.jsonObject) }.getOrNull()
        }
    } catch (ignored: SerializationException) {
        emptyList()
    } catch (ignored: IllegalArgumentException) {
        emptyList()
    }

    private fun zone(feature: JsonObject): LowEmissionZone? {
        val props = feature["properties"]?.jsonObject ?: return null
        fun text(key: String) = props[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val rank = rank(text("vp_critair")) ?: return null
        val rings = rings(feature["geometry"]?.jsonObject ?: return null).takeIf { it.isNotEmpty() } ?: return null
        return LowEmissionZone(
            id = text("id") ?: "",
            name = text("nom"),
            forbiddenFromRank = rank,
            hours = text("vp_horaires"),
            start = text("date_debut")?.let(::date),
            end = text("date_fin")?.let(::date),
            infoUrl = text("url_site_information") ?: text("url_arrete"),
            rings = rings,
        )
    }

    /** « V3 » → 3, « NC » (non classés seulement) → 6. */
    fun rank(value: String?): Int? = when (val v = value?.trim()?.uppercase()) {
        null -> null
        "NC" -> CritAir.UNCLASSIFIED.rank
        else -> v.removePrefix("V").toIntOrNull()?.takeIf { it in 1..CritAir.FIVE.rank }
    }

    private fun date(value: String): LocalDate? = runCatching { LocalDate.parse(value.take(DATE_LENGTH)) }.getOrNull()

    private fun rings(geometry: JsonObject): List<List<GeoPoint>> {
        val coordinates = geometry["coordinates"] as? JsonArray ?: return emptyList()
        val polygons = when (geometry["type"]?.jsonPrimitive?.contentOrNull) {
            "Polygon" -> listOf(coordinates)
            "MultiPolygon" -> coordinates.map { it.jsonArray }
            else -> return emptyList()
        }
        return polygons.flatMap { polygon ->
            polygon.map { ring ->
                ring.jsonArray.mapNotNull { pair ->
                    val p = pair.jsonArray
                    val lon = p.getOrNull(0)?.jsonPrimitive?.doubleOrNull
                    val lat = p.getOrNull(1)?.jsonPrimitive?.doubleOrNull
                    if (lon != null && lat != null) GeoPoint(lat, lon) else null
                }
            }.filter { it.size >= MIN_RING }
        }
    }

    private const val DATE_LENGTH = 10
    private const val MIN_RING = 3
}

/** Les ZFE, téléchargées une fois puis gardées sur le téléphone (rafraîchies tous les 30 jours). */
class LowEmissionZoneRepository(
    context: Context,
    private val client: OkHttpClient,
    private val io: CoroutineDispatcher,
) {
    private val file = File(context.applicationContext.filesDir, "zfe-aires.geojson")
    private val mutex = Mutex()
    private var cached: List<LowEmissionZone>? = null

    suspend fun zones(): List<LowEmissionZone> = mutex.withLock {
        cached?.let { return it }
        withContext(io) {
            val stale =
                !file.exists() ||
                    System.currentTimeMillis() - file.lastModified() > TimeUnit.DAYS.toMillis(REFRESH_DAYS)
            if (stale) download()
            val text = try {
                if (file.exists()) file.readText() else null
            } catch (ignored: IOException) {
                null
            }
            text?.let(LowEmissionZoneParser::parse).orEmpty()
        }.also { if (it.isNotEmpty()) cached = it }
    }

    private fun download() {
        try {
            client.newCall(Request.Builder().url(URL).build()).execute().use { response ->
                val body = response.body.string()
                if (response.isSuccessful && LowEmissionZoneParser.parse(body).isNotEmpty()) {
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(body)
                    tmp.renameTo(file)
                }
            }
        } catch (ignored: IOException) {
            // Hors ligne : on garde la version déjà enregistrée.
        }
    }

    private companion object {
        const val URL = "https://transport.data.gouv.fr/resources/79567/download"
        const val REFRESH_DAYS = 30L
    }
}

/** Le point est-il à l'intérieur de l'anneau (lancer de rayon) ? */
private fun List<GeoPoint>.encloses(point: GeoPoint): Boolean {
    var inside = false
    var j = size - 1
    for (i in indices) {
        val a = this[i]
        val b = this[j]
        if ((a.latitude > point.latitude) != (b.latitude > point.latitude) &&
            point.longitude <
            (b.longitude - a.longitude) * (point.latitude - a.latitude) / (b.latitude - a.latitude) + a.longitude
        ) {
            inside = !inside
        }
        j = i
    }
    return inside
}
