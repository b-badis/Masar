package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint

/**
 * Arrivée (logique pure, testée) : la fin du tracé ne suffit pas toujours. L'itinéraire s'arrête sur la route la
 * plus proche, alors qu'on se gare souvent à côté (cour, parking, autre côté de la rue) ou un peu après. Sans
 * cette règle, Masar se croyait hors itinéraire, recalculait un tour du quartier et affichait encore « 12 min ».
 *
 * Seulement pour la dernière étape (la destination) :
 * - à moins de 30 m de la destination elle-même ;
 * - arrêté depuis 20 s à moins de 60 m de la fin du tracé ou de la destination ;
 * - sorti du tracé tout près de la fin (moins de 400 m de tracé, moins de 150 m de la destination).
 */
class ArrivalCheck {
    private var stoppedSinceMs: Long? = null

    fun reset() {
        stoppedSinceMs = null
    }

    @Suppress("LongParameterList") // Une position GPS et ce qu'on en sait, sans objet intermédiaire.
    fun update(
        progress: RouteProgress,
        position: GeoPoint,
        accuracyMeters: Float,
        speedMps: Float?,
        destination: GeoPoint,
        finalLeg: Boolean,
        nowMs: Long,
    ): Boolean {
        val reliable = accuracyMeters <= MAX_ACCURACY_M
        val stopped = reliable && (speedMps ?: 0f) < STOPPED_MPS
        stoppedSinceMs = if (stopped) stoppedSinceMs ?: nowMs else null
        if (progress.hasArrived) return true
        if (!finalLeg || !reliable) return false
        val toDestination = GeoMath.distanceMeters(position, destination)
        val stoppedLong = stoppedSinceMs?.let { nowMs - it >= STOPPED_MS } == true
        return toDestination <= AT_DESTINATION_M ||
            (stoppedLong && minOf(progress.remainingDistanceMeters, toDestination) <= STOPPED_NEAR_M) ||
            (progress.isOffRoute && progress.remainingDistanceMeters <= END_OF_ROUTE_M && toDestination <= LEFT_ROAD_M)
    }

    /** Pour le guidage : la progression marquée « arrivé » quand une des règles ci-dessus s'applique. */
    fun apply(
        active: NavigationState.Active,
        progress: RouteProgress,
        raw: NavigationFix,
        speedMps: Float?,
        nowMs: Long,
    ): RouteProgress {
        val finalLeg = active.stops.isEmpty()
        val arrived =
            update(progress, raw.position, raw.accuracyMeters, speedMps, active.destination.location, finalLeg, nowMs)
        return if (arrived && !progress.hasArrived) progress.copy(hasArrived = true) else progress
    }

    /** Arrivé, ou tout près de la destination : pas de recalcul. */
    fun holdsReroute(active: NavigationState.Active, progress: RouteProgress, position: GeoPoint): Boolean =
        progress.hasArrived ||
            (active.stops.isEmpty() && nearDestination(progress, position, active.destination.location))

    /** Près de la destination : un recalcul ferait faire un tour du quartier pour quelques mètres. */
    fun nearDestination(progress: RouteProgress, position: GeoPoint, destination: GeoPoint): Boolean =
        progress.remainingDistanceMeters <= END_OF_ROUTE_M &&
            GeoMath.distanceMeters(position, destination) <= LEFT_ROAD_M

    private companion object {
        const val MAX_ACCURACY_M = 40f
        const val STOPPED_MPS = 1f
        const val STOPPED_MS = 20_000L
        const val AT_DESTINATION_M = 30.0
        const val STOPPED_NEAR_M = 60.0
        const val END_OF_ROUTE_M = 400.0
        const val LEFT_ROAD_M = 150.0
    }
}
