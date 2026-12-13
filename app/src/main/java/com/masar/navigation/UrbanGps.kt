package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint

/**
 * GPS en ville (logique pure, testée) : entre les immeubles, le signal se reflète et la position saute de
 * plusieurs dizaines de mètres, ou glisse dans une rue parallèle tout en gardant le bon cap.
 * - Un saut impossible (plus rapide que la voiture ne roule) est ignoré pour décider d'un recalcul.
 * - Un décalage modéré, au pas, avec une position imprécise et le cap de la route, demande deux fois plus de
 *   positions avant de recalculer : une vraie rue parallèle est quand même détectée, quelques secondes plus tard.
 */
class UrbanGps {
    private var lastPosition: GeoPoint? = null
    private var lastTimeMs: Long? = null

    /** La position est-elle compatible avec la précédente et la vitesse mesurée ? */
    fun plausible(fix: NavigationFix): Boolean {
        val previous = lastPosition
        val previousTime = lastTimeMs
        val time = fix.timeMs
        lastPosition = fix.position
        lastTimeMs = time
        if (previous == null || previousTime == null || time == null) return true
        val seconds = (time - previousTime) / MS_PER_SECOND
        if (seconds <= 0.0 || seconds > MAX_GAP_SECONDS) return true
        val meters = GeoMath.distanceMeters(previous, fix.position)
        if (meters < MIN_JUMP_METERS) return true
        val implied = meters / seconds
        val speed = (fix.speedMetersPerSecond ?: 0f).toDouble()
        return implied <= maxOf(speed * JUMP_FACTOR, speed + JUMP_MARGIN_MPS)
    }

    /** Nombre de positions hors tracé avant un recalcul, selon le contexte de cette position. */
    fun fixesBeforeReroute(fix: NavigationFix, offRouteMeters: Double, roadGapDegrees: Double?): Int {
        val blurryInTown = (fix.speedMetersPerSecond ?: 0f) < CITY_MPS && fix.accuracyMeters >= BLURRY_ACCURACY_M
        val alongTheRoad = roadGapDegrees != null && roadGapDegrees <= SAME_HEADING_DEGREES
        val shifted = offRouteMeters <= SHIFT_MAX_METERS
        return if (blurryInTown && alongTheRoad && shifted) URBAN_FIXES else NORMAL_FIXES
    }

    private companion object {
        const val MS_PER_SECOND = 1_000.0
        const val MAX_GAP_SECONDS = 5.0
        const val MIN_JUMP_METERS = 25.0
        const val JUMP_FACTOR = 2.0
        const val JUMP_MARGIN_MPS = 15.0
        const val CITY_MPS = 14f
        const val BLURRY_ACCURACY_M = 12f
        const val SAME_HEADING_DEGREES = 20.0
        const val SHIFT_MAX_METERS = 90.0
        const val NORMAL_FIXES = 3
        const val URBAN_FIXES = 6
    }
}
