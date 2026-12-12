package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.routing.Route
import kotlin.random.Random

/**
 * Zone de vigilance le long du trajet, en mètres depuis le début du tracé, avec la limitation de vitesse
 * qui s'y applique (si connue).
 */
data class DangerZone(val startMeters: Double, val endMeters: Double, val limitKmh: Int? = null) {
    val lengthMeters: Double get() = endMeters - startMeters

    operator fun contains(alongMeters: Double) = alongMeters in startMeters..endMeters
}

/**
 * Ce que montre le bandeau : [aheadMeters] avant l'entrée (0 dans la zone), [remainingMeters] de zone
 * encore à parcourir, sa longueur et sa limitation.
 */
data class Vigilance(
    val aheadMeters: Double,
    val remainingMeters: Double,
    val lengthMeters: Double,
    val limitKmh: Int?,
) {
    val inside: Boolean get() = aheadMeters <= 0.0

    /** Part de la zone déjà parcourue (0 à 1). */
    val done: Float get() = if (lengthMeters >
        0
    ) {
        (1 - remainingMeters / lengthMeters).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
}

/**
 * Zones de vigilance (« zones de danger » du décret n° 2012-3, FEATURES G1) : jamais la position exacte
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
            val limit = route.speedLimitAt(projection.segmentIndex)
            val length = zoneLength(limit)
            val before = length * random.nextDouble(MIN_POSITION, MAX_POSITION)
            val start = (projection.distanceAlongMeters - before).coerceAtLeast(0.0)
            DangerZone(start, (start + length).coerceAtMost(geometry.lengthMeters), limit)
        }
        return merge(zones)
    }

    /** Annonce à l'écran avant l'entrée dans la zone, comme pour un radar (mais sans sa position). */
    const val APPROACH_M = 1_000.0

    /** Zone où je suis, ou la prochaine à moins de [APPROACH_M] ; null : rien à montrer. */
    fun status(zones: List<DangerZone>, alongMeters: Double): Vigilance? {
        val zone = zones.firstOrNull { alongMeters < it.endMeters && it.startMeters - alongMeters <= APPROACH_M }
            ?: return null
        val ahead = (zone.startMeters - alongMeters).coerceAtLeast(0.0)
        val remaining = zone.endMeters - maxOf(alongMeters, zone.startMeters)
        return Vigilance(ahead, remaining, zone.lengthMeters, zone.limitKmh)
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
                val limit = listOfNotNull(last.limitKmh, zone.limitKmh).minOrNull()
                acc[acc.size - 1] = DangerZone(last.startMeters, maxOf(last.endMeters, zone.endMeters), limit)
            } else {
                acc += zone
            }
            acc
        }
}
