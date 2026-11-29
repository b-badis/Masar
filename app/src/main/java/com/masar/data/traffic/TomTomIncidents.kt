package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import java.time.Instant
import kotlin.math.cos
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * TomTom Traffic, Incident Details v5 (docs.tomtom.com) : incidents dans un rectangle de 10 000 km² au plus,
 * géométrie GeoJSON ([lon, lat]), catégorie d'icône, retard en secondes.
 */
object TomTomIncidents {

    /** Champs demandés (syntaxe imbriquée de l'API). */
    const val FIELDS = "{incidents{type,geometry{type,coordinates},properties{id,iconCategory,magnitudeOfDelay," +
        "events{description,code},startTime,endTime,from,to,length,delay,roadNumbers}}}"

    private const val KM_PER_DEGREE = 111.32
    private const val MAX_AREA_KM2 = 9_000.0
    private const val PADDING_DEGREES = 0.01
    private val json = Json { ignoreUnknownKeys = true }

    /** Rectangle « minLon,minLat,maxLon,maxLat ». */
    data class Box(val minLon: Double, val minLat: Double, val maxLon: Double, val maxLat: Double) {
        fun query() = "$minLon,$minLat,$maxLon,$maxLat"
        fun areaKm2(): Double {
            val midLat = Math.toRadians((minLat + maxLat) / 2)
            return (maxLat - minLat) * KM_PER_DEGREE * (maxLon - minLon) * KM_PER_DEGREE * cos(midLat)
        }
    }

    /** Découpe le trajet en rectangles successifs sous la limite de surface de l'API. */
    fun boxesAlong(line: List<GeoPoint>): List<Box> {
        val boxes = mutableListOf<Box>()
        var current: Box? = null
        for (point in line) {
            val grown = current?.let {
                Box(
                    minOf(it.minLon, point.longitude - PADDING_DEGREES),
                    minOf(it.minLat, point.latitude - PADDING_DEGREES),
                    maxOf(it.maxLon, point.longitude + PADDING_DEGREES),
                    maxOf(it.maxLat, point.latitude + PADDING_DEGREES),
                )
            } ?: box(point)
            current = if (grown.areaKm2() > MAX_AREA_KM2 && current != null) {
                boxes += current
                box(point)
            } else {
                grown
            }
        }
        current?.let { boxes += it }
        return boxes
    }

    private fun box(point: GeoPoint) = Box(
        point.longitude - PADDING_DEGREES,
        point.latitude - PADDING_DEGREES,
        point.longitude + PADDING_DEGREES,
        point.latitude + PADDING_DEGREES,
    )

    fun parse(text: String): List<TrafficIncident> =
        json.parseToJsonElement(text).jsonObject["incidents"]?.jsonArray.orEmpty().mapNotNull(::incident)

    private fun incident(element: JsonElement): TrafficIncident? {
        val root = element.jsonObject
        val properties = root["properties"]?.jsonObject ?: return null
        val kind = kindOf(properties["iconCategory"]?.jsonPrimitive?.intOrNull) ?: return null
        val points = points(root["geometry"]?.jsonObject?.get("coordinates"))
        if (points.isEmpty()) return null
        val event = properties["events"]?.jsonArray?.firstOrNull()?.jsonObject
        val from = properties["from"]?.jsonPrimitive?.contentOrNull
        val to = properties["to"]?.jsonPrimitive?.contentOrNull
        val roads = properties["roadNumbers"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        return TrafficIncident(
            id = "tomtom:" + (properties["id"]?.jsonPrimitive?.contentOrNull ?: points.first().toString()),
            kind = kind,
            points = points,
            description = listOfNotNull(
                event?.get("description")?.jsonPrimitive?.contentOrNull,
                if (from != null && to != null) "$from → $to" else null,
            ).joinToString(" · ").ifBlank { null },
            road = roads.firstOrNull(),
            delaySeconds = properties["delay"]?.jsonPrimitive?.intOrNull,
            start = instant(properties["startTime"]?.jsonPrimitive?.contentOrNull),
            end = instant(properties["endTime"]?.jsonPrimitive?.contentOrNull),
            source = IncidentSource.TOMTOM,
        )
    }

    /** Point [lon, lat] ou ligne [[lon, lat], …]. */
    private fun points(coordinates: JsonElement?): List<GeoPoint> {
        val array = coordinates as? JsonArray ?: return emptyList()
        val pairs = if (array.firstOrNull() is JsonArray) array.map { it.jsonArray } else listOf(array)
        return pairs.mapNotNull { pair ->
            val lon = pair.getOrNull(0)?.jsonPrimitive?.doubleOrNull
            val lat = pair.getOrNull(1)?.jsonPrimitive?.doubleOrNull
            if (lat == null || lon == null) null else runCatching { GeoPoint(lat, lon) }.getOrNull()
        }
    }

    /** iconCategory : 1 accident, 2 brouillard, 3 conditions dangereuses, 4 pluie, 5 verglas, 6 bouchon,
     *  7 voie fermée, 8 route fermée, 9 travaux, 10 vent, 11 inondation, 14 véhicule en panne. */
    @Suppress("MagicNumber", "CyclomaticComplexMethod")
    private fun kindOf(category: Int?): IncidentKind? = when (category) {
        1 -> IncidentKind.ACCIDENT
        2, 4, 5, 10 -> IncidentKind.WEATHER
        3, 11 -> IncidentKind.HAZARD
        6 -> IncidentKind.JAM
        7 -> IncidentKind.LANE_CLOSED
        8 -> IncidentKind.ROAD_CLOSED
        9 -> IncidentKind.ROADWORKS
        14 -> IncidentKind.BROKEN_DOWN_VEHICLE
        else -> null
    }
}

internal fun instant(text: String?): Instant? = text?.let {
    runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull()
        ?: runCatching { Instant.parse(it) }.getOrNull()
}
