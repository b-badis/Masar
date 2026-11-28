package com.morched.navigation

import com.morched.core.geo.GeoMath
import com.morched.core.geo.RouteGeometry
import com.morched.data.notes.RoadNote
import kotlin.math.abs

/**
 * Décide quelles notes de route annoncer pendant le guidage (logique pure, testée unitairement) :
 * uniquement celles qui sont sur mon trajet, devant moi, dans mon sens de circulation.
 */
class NoteAlerts(private val geometry: RouteGeometry) {

    private val announced = mutableSetOf<Long>()
    private val passed = mutableSetOf<Long>()

    /** Projection de chaque note sur le tracé, calculée une seule fois (le tracé ne change pas). */
    private val cache = mutableMapOf<Long, Double?>()

    /** Note à annoncer maintenant, ou null. */
    fun toAnnounce(notes: List<RoadNote>, alongMeters: Double, speedKmh: Int): RoadNote? {
        val alertDistance = if (speedKmh >= HIGHWAY_KMH) HIGHWAY_ALERT_METERS else CITY_ALERT_METERS
        return notes.firstOrNull { note ->
            if (note.id in announced) return@firstOrNull false
            val ahead = aheadMeters(note, alongMeters) ?: return@firstOrNull false
            (ahead in 0.0..alertDistance).also { if (it) announced += note.id }
        }
    }

    /** Notes annoncées que je viens de dépasser : on demande alors « Toujours là ? » (FEATURES F4). */
    fun justPassed(notes: List<RoadNote>, alongMeters: Double): RoadNote? = notes.firstOrNull { note ->
        if (note.id !in announced || note.id in passed) return@firstOrNull false
        val ahead = aheadMeters(note, alongMeters) ?: return@firstOrNull false
        (ahead < -PASSED_METERS).also { if (it) passed += note.id }
    }

    private fun aheadMeters(note: RoadNote, alongMeters: Double): Double? =
        cache.getOrPut(note.id) { alongOf(note) }?.let { it - alongMeters }

    private fun alongOf(note: RoadNote): Double? {
        val projection = geometry.project(note.location)
        if (projection.offRouteMeters > ON_ROUTE_METERS) return null
        val bearing = note.bearing
        if (bearing != null) {
            val next = (projection.segmentIndex + 1).coerceAtMost(geometry.points.size - 1)
            val routeBearing = GeoMath.bearingDegrees(geometry.points[projection.segmentIndex], geometry.points[next])
            val diff = abs(((routeBearing - bearing + FULL_TURN + HALF_TURN) % FULL_TURN) - HALF_TURN)
            if (diff > MAX_BEARING_DIFF) return null
        }
        return projection.distanceAlongMeters
    }

    private companion object {
        const val HIGHWAY_KMH = 90
        const val HIGHWAY_ALERT_METERS = 1500.0
        const val CITY_ALERT_METERS = 400.0
        const val ON_ROUTE_METERS = 40.0
        const val PASSED_METERS = 50.0
        const val MAX_BEARING_DIFF = 60.0
        const val FULL_TURN = 360.0
        const val HALF_TURN = 180.0
    }
}
