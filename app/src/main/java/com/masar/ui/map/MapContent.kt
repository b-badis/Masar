package com.masar.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.masar.R
import com.masar.core.geo.GeoPoint
import com.masar.data.fuel.FuelType
import com.masar.data.fuel.fuelPrice
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.navigation.NavigationState
import com.masar.ui.format.Formatters

/** Flèche de manœuvre : de 35 m avant à 25 m après le point de la manœuvre, à moins de 500 m. */
fun maneuverArrowPoints(state: NavigationState.Active): List<GeoPoint> {
    val progress = state.progress ?: return emptyList()
    if (progress.distanceToNextManeuverMeters > ARROW_SHOW_M) return emptyList()
    val maneuver = state.route.maneuvers.getOrNull(progress.nextManeuverIndex) ?: return emptyList()
    val geometry = state.route.geometry
    val index = maneuver.beginShapeIndex.coerceIn(0, geometry.points.lastIndex)
    val at = geometry.cumulativeMeters[index]
    if (index == 0 || index == geometry.points.lastIndex) return emptyList()
    return geometry.sample(
        (at - ARROW_BEFORE_M).coerceAtLeast(0.0),
        (at + ARROW_AFTER_M).coerceAtMost(geometry.lengthMeters),
        ARROW_STEP_M,
    )
}

/**
 * Tracé de chaque zone de vigilance pas encore finie (points tous les 20 m). Calculé seulement quand la liste
 * change (nouvel itinéraire, zone terminée), pas à chaque position.
 */
@Composable
fun rememberVigilancePoints(state: NavigationState.Active?): List<List<GeoPoint>> {
    val along = state?.progress?.distanceAlongMeters ?: 0.0
    val zones = state?.vigilanceZones.orEmpty().filter { it.endMeters > along }
    val geometry = state?.route?.geometry
    return remember(geometry, zones) {
        if (geometry == null) return@remember emptyList()
        zones.map { geometry.sample(it.startMeters, it.endMeters, VIGILANCE_STEP_M) }
    }
}

/** Prix sous l'icône : parking à l'heure, station pour mon carburant. */
@Composable
fun rememberPoiPriceLabel(fuelType: FuelType): (Poi) -> String? {
    val context = LocalContext.current
    // Modèles lus une fois (« %1$s €/h ») : la fonction renvoyée est appelée hors composition, pour chaque lieu.
    val hourTemplate = stringResource(R.string.map_price_hour)
    val fuelTemplate = stringResource(R.string.map_price_fuel)
    return remember(fuelType, context, hourTemplate, fuelTemplate) {
        val money = Formatters.numbers(context).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val fuel = Formatters.numbers(context).apply {
            minimumFractionDigits = 3
            maximumFractionDigits = 3
        }
        val label: (Poi) -> String? = { poi ->
            when (poi.category) {
                PoiCategory.PARKING -> poi.hourlyPrice?.let {
                    hourTemplate.format(money.format(it))
                }
                PoiCategory.FUEL -> poi.fuelPrice(fuelType)?.let {
                    fuelTemplate.format(fuel.format(it))
                }
                else -> null
            }
        }
        label
    }
}

private const val ARROW_SHOW_M = 500.0
private const val ARROW_BEFORE_M = 35.0
private const val ARROW_AFTER_M = 25.0
private const val ARROW_STEP_M = 5.0
private const val VIGILANCE_STEP_M = 20.0
