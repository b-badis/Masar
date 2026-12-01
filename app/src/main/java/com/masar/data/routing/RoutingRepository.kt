package com.masar.data.routing

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint

interface RoutingRepository {
    /** Jusqu'à 3 itinéraires, le premier étant le meilleur selon les options. */
    suspend fun routes(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        headingDegrees: Double? = null,
        alternatives: Int = 2,
        via: List<GeoPoint> = emptyList(),
    ): Outcome<List<Route>>

    /** Limitations de vitesse, tunnels et nombre de voies le long du tracé ; vides si indisponibles. */
    suspend fun roadAttributes(route: Route): RoadAttributes

    /** Voies conseillées à chaque manœuvre (FEATURES C4) ; vide si indisponible (jamais d'erreur bloquante). */
    suspend fun laneGuidance(
        route: Route,
        options: RouteOptions,
        via: List<GeoPoint> = emptyList(),
    ): Map<Int, List<Lane>>

    /**
     * Temps de trajet actuel (trafic en direct) du reste du tracé depuis [fromShapeIndex] ; null quand aucun
     * service de trafic n'est disponible.
     */
    suspend fun liveDurationSeconds(route: Route, fromShapeIndex: Int): Double? = null
}
