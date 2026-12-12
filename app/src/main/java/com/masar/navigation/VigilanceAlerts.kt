package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.routing.Route

/**
 * Zones de vigilance du trajet en cours (FEATURES G1) : chargement depuis les radars OSM proches du tracé,
 * puis entrée et sortie de zone au fil de la progression. Jamais la position d'un radar.
 */
internal class VigilanceAlerts(private val speedCameras: suspend (List<GeoPoint>) -> List<GeoPoint>) {
    var zones: List<DangerZone> = emptyList()
        private set
    private var current: DangerZone? = null

    sealed interface Change {
        data class Entered(val zone: DangerZone, val remainingMeters: Double) : Change
        data object Left : Change
    }

    fun reset() {
        zones = emptyList()
        current = null
    }

    /** Radars le long de [route], transformés en zones légales ; false si le trajet a changé entre-temps. */
    suspend fun load(route: Route, stillCurrent: () -> Boolean): Boolean {
        val geometry = route.geometry
        val step = (geometry.lengthMeters / MAX_CAMERA_SAMPLES).coerceAtLeast(CAMERA_SAMPLE_STEP_M)
        val cameras = speedCameras(geometry.sample(0.0, geometry.lengthMeters, step))
        if (!stillCurrent()) return false
        zones = DangerZones.build(route, cameras)
        return true
    }

    /** Entrée ou sortie de zone à [alongMeters] ; null si rien ne change. */
    fun update(alongMeters: Double): Change? {
        val zone = zones.firstOrNull { alongMeters in it }
        if (zone == current) return null
        val previous = current
        current = zone
        return when {
            zone != null -> Change.Entered(zone, zone.endMeters - alongMeters)
            previous != null -> Change.Left
            else -> null
        }
    }

    fun status(alongMeters: Double): Vigilance? = DangerZones.status(zones, alongMeters)

    private companion object {
        const val MAX_CAMERA_SAMPLES = 400
        const val CAMERA_SAMPLE_STEP_M = 500.0
    }
}
