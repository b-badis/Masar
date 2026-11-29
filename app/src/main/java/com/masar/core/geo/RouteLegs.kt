package com.masar.core.geo

/**
 * Découpe un tracé en tronçons aux étapes : départ → A, A → B, … → destination. Les étapes sont cherchées
 * dans l'ordre le long du tracé (un tracé qui repasse près d'une étape ne la « retrouve » pas en arrière).
 */
object RouteLegs {
    fun split(geometry: RouteGeometry, stops: List<GeoPoint>): List<List<GeoPoint>> {
        if (stops.isEmpty()) return listOf(geometry.points)
        val legs = mutableListOf<List<GeoPoint>>()
        var fromSegment = 0
        var current = mutableListOf(geometry.points.first())
        for (stop in stops) {
            val projection = geometry.project(stop, fromSegment)
            if (projection.offRouteMeters > MAX_STOP_OFFSET_M) continue
            for (i in fromSegment + 1..projection.segmentIndex) current += geometry.points[i]
            current += projection.point
            if (current.size >= 2) legs += current
            current = mutableListOf(projection.point)
            fromSegment = projection.segmentIndex
        }
        for (i in fromSegment + 1..geometry.points.lastIndex) current += geometry.points[i]
        if (current.size >= 2) legs += current
        return legs
    }

    /** Lettre d'un point du trajet : A, B, C… (au-delà de Z : AA, AB…, jamais atteint en pratique). */
    fun letter(index: Int): String = if (index < ALPHABET) {
        ('A' + index).toString()
    } else {
        letter(index / ALPHABET - 1) + letter(index % ALPHABET)
    }

    private const val MAX_STOP_OFFSET_M = 500.0
    private const val ALPHABET = 26
}
