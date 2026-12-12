package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry

/**
 * « Revenir sur le trajet principal » : l'itinéraire choisi au départ reste la référence, même après
 * des recalculs ou un autre itinéraire pris en route.
 */
object MainRoute {
    /** Plus près que ça du tracé principal : j'y suis déjà. */
    const val ON_ROUTE_M = 30.0

    /** On le rejoint un peu plus loin que le point le plus proche, pour ne pas faire demi-tour. */
    const val REJOIN_AHEAD_M = 400.0

    /** Trop près de la fin : on va directement à la destination. */
    const val NEAR_END_M = 200.0

    sealed interface Plan {
        data object OnRoute : Plan

        /** Rejoindre le tracé principal en [point] (null : aller directement à la destination). */
        data class Rejoin(val point: GeoPoint?) : Plan
    }

    fun plan(main: RouteGeometry, position: GeoPoint): Plan {
        val projection = main.project(position)
        if (projection.offRouteMeters <= ON_ROUTE_M) return Plan.OnRoute
        val target = projection.distanceAlongMeters + REJOIN_AHEAD_M
        return Plan.Rejoin(main.pointAt(target).takeIf { target < main.lengthMeters - NEAR_END_M })
    }
}
