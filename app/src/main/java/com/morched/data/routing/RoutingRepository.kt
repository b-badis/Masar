package com.morched.data.routing

import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint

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

    /** Limitations de vitesse le long du tracé ; liste vide si indisponible (jamais d'erreur bloquante). */
    suspend fun speedLimits(route: Route): List<SpeedLimitSpan>
}
