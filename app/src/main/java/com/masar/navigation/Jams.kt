package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.data.traffic.IncidentKind
import com.masar.data.traffic.RouteIncident

/** Je suis dans un bouchon connu : longueur restante et retard annoncé. */
data class JamStatus(val incidentId: String, val remainingMeters: Double, val delaySeconds: Int?)

/**
 * Mode bouchon : un bouchon signalé (TomTom, Bison Futé) couvre ma position et je roule au pas.
 * Logique pure, testée.
 */
object Jams {
    /** Au-dessus, je ne suis pas « dans » le bouchon (il est peut-être résorbé). */
    const val SLOW_KMH = 20

    /** Marge avant le début annoncé : la queue du bouchon remonte souvent un peu plus loin. */
    private const val BEFORE_M = 300.0

    fun current(incidents: List<RouteIncident>, alongMeters: Double, speedKmh: Int?): JamStatus? {
        if (speedKmh == null || speedKmh >= SLOW_KMH) return null
        return incidents.asSequence()
            .filter { it.incident.kind == IncidentKind.JAM && it.incident.points.size >= 2 }
            .map { it to it.alongMeters + length(it) }
            .firstOrNull { (jam, end) -> alongMeters >= jam.alongMeters - BEFORE_M && alongMeters < end }
            ?.let { (jam, end) -> JamStatus(jam.incident.id, end - alongMeters, jam.incident.delaySeconds) }
    }

    /** Même chemin que l'itinéraire actuel sur les 1,5 km devant moi : pas vraiment « un autre itinéraire ». */
    fun samePath(
        other: com.masar.core.geo.RouteGeometry,
        current: com.masar.core.geo.RouteGeometry,
        position: com.masar.core.geo.GeoPoint,
    ): Boolean {
        val start = other.project(position).distanceAlongMeters
        val probe = other.pointAt(minOf(start + SAME_PATH_PROBE_M, other.lengthMeters))
        return current.project(probe).offRouteMeters <= SAME_PATH_M
    }

    private const val SAME_PATH_PROBE_M = 1_500.0
    private const val SAME_PATH_M = 30.0

    private fun length(jam: RouteIncident): Double =
        jam.incident.points.zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }.sum()
}
