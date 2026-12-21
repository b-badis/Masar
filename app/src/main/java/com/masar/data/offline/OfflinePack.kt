package com.masar.data.offline

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Zone de stationnement en rue avec son tarif indicatif (ex. Paris zone 1 / zone 2). */
data class ParkingZone(
    val city: String,
    val zone: String,
    val eurosPerHour: Double,
    val name: String,
    val ring: List<GeoPoint>,
) {
    /** Test point dans polygone (lancer de rayon). */
    operator fun contains(point: GeoPoint): Boolean {
        var inside = false
        var j = ring.size - 1
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[j]
            val crosses = (a.latitude > point.latitude) != (b.latitude > point.latitude) &&
                point.longitude < (b.longitude - a.longitude) * (point.latitude - a.latitude) /
                (b.latitude - a.latitude) + a.longitude
            if (crosses) inside = !inside
            j = i
        }
        return inside
    }

    /** Distance jusqu'au bord de la zone (segment le plus proche, projection locale équirectangulaire). */
    fun distanceMeters(point: GeoPoint): Double {
        if (point in this) return 0.0
        val kx = EDGE_METERS_PER_DEGREE * cos(Math.toRadians(point.latitude))
        return ring.indices.minOf { i ->
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            val ax = (a.longitude - point.longitude) * kx
            val ay = (a.latitude - point.latitude) * EDGE_METERS_PER_DEGREE
            val dx = (b.longitude - a.longitude) * kx
            val dy = (b.latitude - a.latitude) * EDGE_METERS_PER_DEGREE
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            hypot(ax + t * dx, ay + t * dy)
        }
    }

    private companion object {
        const val EDGE_METERS_PER_DEGREE = 111_320.0
    }
}

/** Stationnement en rue à une adresse : la zone, et une zone voisine moins chère s'il y en a une. */
data class StreetParkingInfo(val zone: ParkingZone, val cheaper: ParkingZone?, val cheaperDistanceMeters: Double?)

/** Rectangle couvert par un pack (degrés). */
data class Bounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    operator fun contains(point: GeoPoint): Boolean = point.latitude in south..north && point.longitude in west..east
}

/** Lieux d'un pack en colonnes (tableaux primitifs : quelques Mo pour une région entière). */
private class PoiTable(rows: List<PoiRow>) {
    val categories = ByteArray(rows.size) { rows[it].category.ordinal.toByte() }
    val lats = DoubleArray(rows.size) { rows[it].lat }
    val lons = DoubleArray(rows.size) { rows[it].lon }
    val names = Array(rows.size) { rows[it].name }
    val tags = Array(rows.size) { rows[it].tags }
    val size get() = lats.size
}

private data class PoiRow(
    val category: PoiCategory,
    val lat: Double,
    val lon: Double,
    val name: String,
    val tags: String,
    val street: String = "",
    val city: String = "",
) {
    val named get() = NamedRow(lat, lon, name, category.name, street, city)
}

/**
 * Pack de données hors ligne d'une région (fabriqué chaque semaine par la CI depuis OpenStreetMap).
 * Index en grille (~1 km) : une recherche autour d'un point ne parcourt que quelques cellules.
 * Les étiquettes de chaque lieu restent en texte JSON et ne sont lues qu'à l'affichage (mémoire réduite).
 */
class OfflinePack private constructor(
    val region: String,
    val generated: String,
    private val bounds: Bounds,
    private val table: PoiTable,
    private val cameraPoints: List<GeoPoint>,
    val parkingZones: List<ParkingZone>,
    /** Lieux nommés (pois avec un nom et « places » du pack) pour la barre de recherche hors ligne. */
    val names: NamedPlaceIndex = NamedPlaceIndex(emptyList()),
) {
    private val grid: Map<Long, IntArray> = buildGrid()

    val poiCount: Int get() = table.size
    val cameraCount: Int get() = cameraPoints.size

    fun covers(point: GeoPoint): Boolean = point in bounds

    fun around(category: PoiCategory, center: GeoPoint, radiusMeters: Int): List<Poi> {
        val code = category.ordinal.toByte()
        val latSpan = radiusMeters / METERS_PER_DEGREE
        val lonSpan = radiusMeters / (METERS_PER_DEGREE * cos(Math.toRadians(center.latitude)).coerceAtLeast(MIN_COS))
        val latCells = cell(center.latitude - latSpan)..cell(center.latitude + latSpan)
        val lonCells = cell(center.longitude - lonSpan)..cell(center.longitude + lonSpan)
        return latCells.flatMap { cellLat ->
            lonCells.flatMap { cellLon -> grid[key(cellLat, cellLon)]?.asList().orEmpty() }
        }
            .filter { i ->
                table.categories[i] == code &&
                    GeoMath.distanceMeters(center, GeoPoint(table.lats[i], table.lons[i])) <= radiusMeters
            }
            .map { poi(it, category) }
    }

    /** Tous les lieux d'une catégorie dans un rectangle (calques de la carte). */
    fun inBounds(category: PoiCategory, area: Bounds): List<Poi> {
        val code = category.ordinal.toByte()
        return (0 until table.size)
            .filter { table.categories[it] == code && GeoPoint(table.lats[it], table.lons[it]) in area }
            .map { poi(it, category) }
    }

    fun cameras(): List<GeoPoint> = cameraPoints

    fun streetParking(point: GeoPoint, maxCheaperMeters: Double = MAX_CHEAPER_METERS): StreetParkingInfo? {
        val zone = parkingZones.firstOrNull { point in it } ?: return null
        val cheaper = parkingZones
            .filter { it.city == zone.city && it.eurosPerHour < zone.eurosPerHour }
            .map { it to it.distanceMeters(point) }
            .filter { it.second <= maxCheaperMeters }
            .minByOrNull { it.second }
        return StreetParkingInfo(zone, cheaper?.first, cheaper?.second)
    }

    private fun poi(i: Int, category: PoiCategory): Poi = Poi(
        id = (region.hashCode().toLong() shl ID_SHIFT) or i.toLong(),
        category = category,
        name = table.names[i].ifBlank { null },
        location = GeoPoint(table.lats[i], table.lons[i]),
        tags = parseTags(table.tags[i]),
    )

    private fun buildGrid(): Map<Long, IntArray> {
        val buckets = HashMap<Long, MutableList<Int>>()
        for (i in 0 until table.size) {
            buckets.getOrPut(key(cell(table.lats[i]), cell(table.lons[i]))) { mutableListOf() } +=
                i
        }
        return buckets.mapValues { it.value.toIntArray() }
    }

    companion object {
        private const val CELL_DEGREES = 0.01
        private const val METERS_PER_DEGREE = 111_320.0
        private const val MIN_COS = 0.1
        private const val CELL_KEY_FACTOR = 1_000_000L
        private const val ID_SHIFT = 32
        private const val MAX_CHEAPER_METERS = 1_500.0
        private const val MIN_RING_POINTS = 3
        private const val COL_CATEGORY = 0
        private const val COL_LAT = 1
        private const val COL_LON = 2
        private const val COL_NAME = 3
        private const val COL_TAGS = 4
        private const val COL_PLACE_LAT = 0
        private const val COL_PLACE_LON = 1
        private const val COL_PLACE_NAME = 2
        private const val COL_PLACE_KIND = 3
        private const val COL_PLACE_CITY = 4
        private const val BOX_SOUTH = 0
        private const val BOX_WEST = 1
        private const val BOX_NORTH = 2
        private const val BOX_EAST = 3
        private val json = Json { ignoreUnknownKeys = true }
        private val byName = PoiCategory.entries.associateBy { it.name }

        private fun cell(value: Double) = floor(value / CELL_DEGREES).toInt()
        private fun key(lat: Int, lon: Int) = lat * CELL_KEY_FACTOR + lon

        private fun parseTags(text: String): Map<String, String> = runCatching {
            json.parseToJsonElement(text).jsonObject.mapValues { it.value.jsonPrimitive.content }
        }.getOrDefault(emptyMap())

        /** Lecture du JSON du pack ; lève IllegalArgumentException si le format est invalide. */
        fun parse(text: String): OfflinePack {
            val root = json.parseToJsonElement(text).jsonObject
            val rows = root["pois"]?.jsonArray.orEmpty().mapNotNull(::poiRow)
            val named = rows.filter { it.name.isNotBlank() }.map { it.named } +
                root["places"]?.jsonArray.orEmpty().mapNotNull(::placeRow)
            val cameras = root["cameras"]?.jsonArray.orEmpty().mapNotNull(::point)
            val zones = root["parkingZones"]?.jsonArray.orEmpty().mapNotNull(::zone)
            val points = rows.map { GeoPoint(it.lat, it.lon) } + cameras
            return OfflinePack(
                region = root["region"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                generated = root["generated"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                bounds = bounds(root["bbox"] as? JsonArray, points),
                table = PoiTable(rows),
                cameraPoints = cameras,
                parkingZones = zones,
                names = NamedPlaceIndex(named),
            )
        }

        /** [lat, lon, nom, genre, ville] : lieux nommés ajoutés aux packs pour la recherche. */
        private fun placeRow(element: JsonElement): NamedRow? {
            val row = element as? JsonArray ?: return null
            val lat = row.getOrNull(COL_PLACE_LAT)?.jsonPrimitive?.doubleOrNull ?: return null
            val lon = row.getOrNull(COL_PLACE_LON)?.jsonPrimitive?.doubleOrNull ?: return null
            val name = row.getOrNull(COL_PLACE_NAME)?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: return null
            val kind = row.getOrNull(COL_PLACE_KIND)?.jsonPrimitive?.contentOrNull.orEmpty()
            val city = row.getOrNull(COL_PLACE_CITY)?.jsonPrimitive?.contentOrNull.orEmpty()
            return NamedRow(lat, lon, name, kind, street = "", city = city)
        }

        private fun poiRow(element: JsonElement): PoiRow? {
            val row = element.jsonArray
            val category = byName[row[COL_CATEGORY].jsonPrimitive.content] ?: return null
            val lat = row[COL_LAT].jsonPrimitive.doubleOrNull ?: return null
            val lon = row[COL_LON].jsonPrimitive.doubleOrNull ?: return null
            val name = row.getOrNull(COL_NAME)?.jsonPrimitive?.contentOrNull.orEmpty()
            val tagObject = row.getOrNull(COL_TAGS) as? JsonObject
            val tags = tagObject?.toString() ?: "{}"
            val street = listOfNotNull(tagObject.text("addr:housenumber"), tagObject.text("addr:street"))
            return PoiRow(
                category,
                lat,
                lon,
                name,
                tags,
                street.joinToString(" "),
                tagObject.text("addr:city").orEmpty(),
            )
        }

        private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.contentOrNull

        private fun point(element: JsonElement): GeoPoint? {
            val pair = element.jsonArray
            val lat = pair.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return null
            val lon = pair.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return null
            return runCatching { GeoPoint(lat, lon) }.getOrNull()
        }

        private fun zone(element: JsonElement): ParkingZone? {
            val zone = element.jsonObject
            val ring = zone["ring"]?.jsonArray.orEmpty().mapNotNull(::point)
            if (ring.size < MIN_RING_POINTS) return null
            return ParkingZone(
                city = zone["city"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                zone = zone["zone"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                eurosPerHour = zone["eurosPerHour"]?.jsonPrimitive?.doubleOrNull ?: return null,
                name = zone["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                ring = ring,
            )
        }

        private fun bounds(box: JsonArray?, points: List<GeoPoint>): Bounds {
            fun value(i: Int, fallback: () -> Double?) =
                box?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: fallback() ?: 0.0
            return Bounds(
                south = value(BOX_SOUTH) { points.minOfOrNull { it.latitude } },
                west = value(BOX_WEST) { points.minOfOrNull { it.longitude } },
                north = value(BOX_NORTH) { points.maxOfOrNull { it.latitude } },
                east = value(BOX_EAST) { points.maxOfOrNull { it.longitude } },
            )
        }
    }
}
