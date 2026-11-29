package com.masar.ui.app

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.cost.DefaultPrices
import com.masar.data.cost.Energy
import com.masar.data.cost.TripCost
import com.masar.data.cost.TripCostEstimator
import com.masar.data.fuel.FuelPriceRepository
import com.masar.data.prefs.AppSettings
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.RouteVariants
import com.masar.data.routing.RoutingRepository
import com.masar.data.routing.TollEstimator
import com.masar.data.routing.TravelMode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Calcul des itinéraires de l'aperçu (sorti du ViewModel) : alternatives du serveur et variantes
 * « sans péage » / « sans autoroute » calculées en parallèle, sans doublons ; puis coût de chacun
 * (carburant + péage).
 */
class RoutePlanner(private val routing: RoutingRepository, private val fuelPrices: () -> FuelPriceRepository) {

    suspend fun routes(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        heading: Double?,
        via: List<GeoPoint> = emptyList(),
    ): Outcome<List<Route>> = coroutineScope {
        val base = routing.routes(from, to, options, heading, via = via)
        // Pas de variantes avec une étape : le serveur ne calcule pas d'alternatives dans ce cas.
        if (base !is Outcome.Success ||
            options.mode != TravelMode.CAR ||
            via.isNotEmpty()
        ) {
            return@coroutineScope base
        }
        val variants = buildList {
            if (!options.avoidTolls && base.value.any { it.hasTolls }) add(options.copy(avoidTolls = true))
            if (!options.avoidHighways && base.value.any { it.hasHighways }) add(options.copy(avoidHighways = true))
        }.map { variant ->
            async {
                (routing.routes(from, to, variant, heading, alternatives = 0) as? Outcome.Success)?.value.orEmpty()
            }
        }.awaitAll().flatten()
        Outcome.Success(RouteVariants.merge(base.value + variants))
    }

    /** Coût de chaque itinéraire, dans le même ordre (null si la voiture n'est pas concernée). */
    suspend fun costs(routes: List<Route>, settings: AppSettings): List<TripCost?> = coroutineScope {
        val start = routes.firstOrNull()?.geometry?.points?.first() ?: return@coroutineScope emptyList()
        val (price, local) = unitPrice(start, settings)
        val profile = com.masar.data.cost.CostProfile(
            settings.vehicleType,
            settings.effectiveConsumption,
            price,
            local,
            DefaultPrices.currency(start),
        )
        routes.map { route ->
            async {
                val toll = if (route.hasTolls) {
                    TollEstimator.estimate(routing.roadAttributes(route).tollMeters, start)
                } else {
                    null
                }
                TripCostEstimator.estimate(route.distanceMeters, route.durationSeconds, profile, toll)
            }
        }.awaitAll()
    }

    /** Prix au litre (ou au kWh) et s'il vient des stations proches. */
    private suspend fun unitPrice(start: GeoPoint, settings: AppSettings): Pair<Double, Boolean> {
        val tunisia = DefaultPrices.isTunisia(start)
        return when {
            settings.vehicleType.energy == Energy.ELECTRIC ->
                (if (tunisia) DefaultPrices.ELECTRICITY_TND_KWH else DefaultPrices.ELECTRICITY_EUR_KWH) to false
            tunisia -> DefaultPrices.tunisia(settings.fuelType) to true
            else -> fuelPrices().medianPriceNear(start, settings.fuelType)?.let { it to true }
                ?: (DefaultPrices.france(settings.fuelType) to false)
        }
    }
}
