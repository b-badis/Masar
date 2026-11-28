package com.morched.core.geo

import kotlin.math.cos

/** Position projetée sur un tracé. */
data class Projection(
    /** Index du segment [segmentIndex, segmentIndex + 1] le plus proche. */
    val segmentIndex: Int,
    /** Point projeté sur le tracé. */
    val point: GeoPoint,
    /** Distance entre la position réelle et le tracé, en mètres. */
    val offRouteMeters: Double,
    /** Distance parcourue le long du tracé depuis son début, en mètres. */
    val distanceAlongMeters: Double,
)

/**
 * Tracé d'un itinéraire avec ses distances cumulées, pour suivre rapidement la progression.
 * Les calculs utilisent une projection plane locale, précise à quelques centimètres sur un segment de route.
 */
class RouteGeometry(val points: List<GeoPoint>) {

    init {
        require(points.size >= 2) { "Un tracé doit contenir au moins deux points" }
    }

    /** Distance cumulée (m) depuis le début jusqu'à chaque point. */
    val cumulativeMeters: DoubleArray = DoubleArray(points.size).also { cumulative ->
        for (i in 1 until points.size) {
            cumulative[i] = cumulative[i - 1] + GeoMath.distanceMeters(points[i - 1], points[i])
        }
    }

    val lengthMeters: Double get() = cumulativeMeters.last()

    /**
     * Projette une position sur le tracé. La recherche commence à [fromSegment] et regarde
     * [lookAheadSegments] segments plus loin : c'est rapide et évite de « sauter » sur une portion
     * déjà parcourue quand le tracé repasse près de lui-même.
     */
    fun project(position: GeoPoint, fromSegment: Int = 0, lookAheadSegments: Int = points.size): Projection {
        val start = fromSegment.coerceIn(0, points.size - 2)
        val end = (start + lookAheadSegments).coerceAtMost(points.size - 2)
        var best: Projection? = null
        for (i in start..end) {
            val candidate = projectOnSegment(position, i)
            if (best == null || candidate.offRouteMeters < best.offRouteMeters) best = candidate
        }
        return checkNotNull(best)
    }

    /** Point situé à [distanceMeters] du début du tracé (borné au tracé). */
    fun pointAt(distanceMeters: Double): GeoPoint {
        val target = distanceMeters.coerceIn(0.0, lengthMeters)
        var index = cumulativeMeters.indexOfFirst { it >= target }.coerceAtLeast(1)
        if (index >= points.size) index = points.size - 1
        val start = cumulativeMeters[index - 1]
        val span = (cumulativeMeters[index] - start).takeIf { it > 0 } ?: return points[index]
        val t = (target - start) / span
        val a = points[index - 1]
        val b = points[index]
        return GeoPoint(
            latitude = a.latitude + (b.latitude - a.latitude) * t,
            longitude = a.longitude + (b.longitude - a.longitude) * t,
        )
    }

    /** Points régulièrement espacés entre [fromMeters] et [toMeters] (pour les recherches le long du trajet). */
    fun sample(fromMeters: Double, toMeters: Double, stepMeters: Double): List<GeoPoint> {
        val end = toMeters.coerceAtMost(lengthMeters)
        if (end <= fromMeters) return listOf(pointAt(fromMeters))
        val result = mutableListOf<GeoPoint>()
        var d = fromMeters
        while (d < end) {
            result += pointAt(d)
            d += stepMeters
        }
        result += pointAt(end)
        return result
    }

    private fun projectOnSegment(position: GeoPoint, index: Int): Projection {
        val a = points[index]
        val b = points[index + 1]
        val metersPerDegLat = METERS_PER_DEGREE
        val metersPerDegLon = METERS_PER_DEGREE * cos(Math.toRadians(a.latitude))
        val bx = (b.longitude - a.longitude) * metersPerDegLon
        val by = (b.latitude - a.latitude) * metersPerDegLat
        val px = (position.longitude - a.longitude) * metersPerDegLon
        val py = (position.latitude - a.latitude) * metersPerDegLat
        val lengthSquared = bx * bx + by * by
        val t = if (lengthSquared == 0.0) 0.0 else ((px * bx + py * by) / lengthSquared).coerceIn(0.0, 1.0)
        val projected = GeoPoint(
            latitude = a.latitude + (b.latitude - a.latitude) * t,
            longitude = a.longitude + (b.longitude - a.longitude) * t,
        )
        val segmentLength = cumulativeMeters[index + 1] - cumulativeMeters[index]
        return Projection(
            segmentIndex = index,
            point = projected,
            offRouteMeters = GeoMath.distanceMeters(position, projected),
            distanceAlongMeters = cumulativeMeters[index] + segmentLength * t,
        )
    }

    private companion object {
        const val METERS_PER_DEGREE = 111_320.0
    }
}
