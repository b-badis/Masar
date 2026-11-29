package com.masar.data.routing

import com.masar.core.geo.GeoMath
import com.masar.data.cost.TripCost

/** Badges des itinéraires, comme sur les grandes applis : le plus rapide, le moins cher… */
enum class RouteTag { FASTEST, CHEAPEST, NO_TOLL, SHORTEST }

/** Logique pure (testée) : fusion des variantes sans doublons, et badges. */
object RouteVariants {
    private const val MAX_ROUTES = 4
    private const val SAME_LENGTH_RATIO = 0.03
    private const val SAMPLES = 25
    private const val NEAR_M = 60.0
    private const val SAME_SHARE = 0.85
    private const val COMPARE_STEP_M = 100.0
    private const val CHEAPER_BY = 0.3

    /** Itinéraires distincts, du plus rapide au plus lent ([MAX_ROUTES] au plus). */
    fun merge(routes: List<Route>): List<Route> {
        val kept = mutableListOf<Route>()
        routes.sortedBy { it.durationSeconds }.forEach { candidate ->
            if (kept.none { same(it, candidate) }) kept += candidate
        }
        return kept.take(MAX_ROUTES)
    }

    /** Deux itinéraires sont « les mêmes » s'ils ont presque la même longueur et passent par les mêmes rues. */
    fun same(a: Route, b: Route): Boolean {
        val longer = maxOf(a.distanceMeters, b.distanceMeters)
        if (longer <= 0 ||
            kotlin.math.abs(a.distanceMeters - b.distanceMeters) / longer > SAME_LENGTH_RATIO
        ) {
            return false
        }
        val ga = a.geometry
        val gb = b.geometry
        val probe = ga.sample(0.0, ga.lengthMeters, ga.lengthMeters / SAMPLES)
        val reference = gb.sample(0.0, gb.lengthMeters, COMPARE_STEP_M) + gb.points
        val close = probe.count { p -> reference.any { GeoMath.distanceMeters(it, p) <= NEAR_M } }
        return close.toDouble() / probe.size >= SAME_SHARE
    }

    /** « Le moins cher » seulement s'il fait vraiment économiser (sinon tous seraient « moins chers »). */
    private fun isCheapest(cost: TripCost?, known: List<TripCost>, cheapest: Double?): Boolean {
        if (cost == null || cheapest == null || known.size < 2) return false
        return cost.total == cheapest && known.any { it.total - cheapest >= CHEAPER_BY }
    }

    private fun isShortestOnly(route: Route, count: Int, shortest: Double, fastest: Double) =
        count > 1 && route.distanceMeters == shortest && route.durationSeconds != fastest

    /** Badges de chaque itinéraire ([costs] dans le même ordre ; null si inconnu). */
    fun tags(routes: List<Route>, costs: List<TripCost?>): List<Set<RouteTag>> {
        if (routes.isEmpty()) return emptyList()
        val fastest = routes.minOf { it.durationSeconds }
        val shortest = routes.minOf { it.distanceMeters }
        val known = costs.filterNotNull()
        val cheapest = known.minOfOrNull { it.total }
        val anyToll = routes.any { it.hasTolls }
        return routes.mapIndexed { index, route ->
            buildSet {
                if (route.durationSeconds == fastest) add(RouteTag.FASTEST)
                if (isCheapest(costs.getOrNull(index), known, cheapest)) add(RouteTag.CHEAPEST)
                if (anyToll && !route.hasTolls) add(RouteTag.NO_TOLL)
                if (isShortestOnly(route, routes.size, shortest, fastest)) {
                    add(RouteTag.SHORTEST)
                }
            }
        }
    }
}
