package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.routing.Route
import kotlin.random.Random

/** Zone de danger le long du trajet, en mètres depuis le début du tracé. */
data class DangerZone(val startMeters: Double, val endMeters: Double) {
    val lengthMeters: Double get() = endMeters - startMeters

    operator fun contains(alongMeters: Double) = alongMeters in startMeters..endMeters
}

/**
 * Zones de danger conformes au droit français (décret n° 2012-3, FEATURES G1) : jamais la position exacte
 * d'un radar, mais un tronçon de 300 m en ville, 2 km sur route, 4 km sur autoroute, à l'intérieur duquel
 * le radar est placé à une distance aléatoire. Les zones qui se chevauchent sont fusionnées.
 */
object DangerZones {

    private const val ON_ROUTE_METERS = 40.0
    private const val CITY_KMH = 50
    private const val ROAD_KMH = 90
    private const val CITY_ZONE_M = 300.0
    private const val ROAD_ZONE_M = 2_000.0
    private const val HIGHWAY_ZONE_M = 4_000.0
    private const val MIN_POSITION = 0.1
    private const val MAX_POSITION = 0.9

    fun build(route: Route, cameras: List<GeoPoint>, random: Random = Random.Default): List<DangerZone> {
        val geometry = route.geometry
        val zones = cameras.mapNotNull { camera ->
            val projection = geometry.project(camera)
            if (projection.offRouteMeters > ON_ROUTE_METERS) return@mapNotNull null
            val length = zoneLength(route.speedLimitAt(projection.segmentIndex))
            val before = length * random.nextDouble(MIN_POSITION, MAX_POSITION)
            val start = (projection.distanceAlongMeters - before).coerceAtLeast(0.0)
            DangerZone(start, (start + length).coerceAtMost(geometry.lengthMeters))
        }
        return merge(zones)
    }

    fun zoneLength(limitKmh: Int?): Double = when {
        limitKmh == null -> ROAD_ZONE_M
        limitKmh <= CITY_KMH -> CITY_ZONE_M
        limitKmh <= ROAD_KMH -> ROAD_ZONE_M
        else -> HIGHWAY_ZONE_M
    }

    private fun merge(zones: List<DangerZone>): List<DangerZone> = zones.sortedBy { it.startMeters }
        .fold(mutableListOf()) { acc, zone ->
            val last = acc.lastOrNull()
            if (last != null && zone.startMeters <= last.endMeters) {
                acc[acc.size - 1] = DangerZone(last.startMeters, maxOf(last.endMeters, zone.endMeters))
            } else {
                acc += zone
            }
            acc
        }
}
