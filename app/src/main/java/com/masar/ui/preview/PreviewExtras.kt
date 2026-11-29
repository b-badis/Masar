package com.masar.ui.preview

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AddLocation
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.routing.Route
import com.masar.ui.app.Screen
import com.masar.ui.components.IconBadge
import com.masar.ui.format.Formatters
import com.masar.ui.traffic.color
import com.masar.ui.traffic.icon
import com.masar.ui.traffic.label

/**
 * « Partir à… » / « Arriver à… » : heure d'arrivée pour un départ choisi, ou heure de départ pour arriver à
 * l'heure (durée de l'itinéraire choisi, retard des bouchons actuels compris).
 */
@Composable
internal fun TimePlanner(durationSeconds: Double) {
    val context = LocalContext.current
    var plan by rememberSaveable { mutableStateOf<Pair<Boolean, Int>?>(null) }
    fun pick(arriveBy: Boolean) {
        val now = java.time.LocalTime.now()
        android.app.TimePickerDialog(
            context,
            { _, hour, minute -> plan = arriveBy to (hour * MINUTES_PER_HOUR + minute) },
            now.hour,
            now.minute,
            android.text.format.DateFormat.is24HourFormat(context),
        ).show()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.AssistChip(
            onClick = { pick(arriveBy = false) },
            label = { Text(stringResource(R.string.plan_depart_at)) },
            leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
        )
        androidx.compose.material3.AssistChip(
            onClick = { pick(arriveBy = true) },
            label = { Text(stringResource(R.string.plan_arrive_by)) },
            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
        )
    }
    plan?.let { (arriveBy, minutes) ->
        val chosen = java.time.LocalTime.of(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
        val other = TripTimes.other(chosen, durationSeconds, arriveBy)
        val format = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
        Text(
            stringResource(
                if (arriveBy) R.string.plan_result_arrive else R.string.plan_result_depart,
                chosen.format(format),
                other.format(format),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Calcul pur (testé) : départ ↔ arrivée pour une durée donnée. */
internal object TripTimes {
    fun other(chosen: java.time.LocalTime, durationSeconds: Double, arriveBy: Boolean): java.time.LocalTime =
        if (arriveBy) chosen.minusSeconds(durationSeconds.toLong()) else chosen.plusSeconds(durationSeconds.toLong())
}

private const val MINUTES_PER_HOUR = 60

/**
 * Détail du coût : carburant (litres × prix au litre, origine du prix), péage, parking conseillé et
 * marche jusqu'à l'arrivée ; aller-retour et partage entre passagers.
 */
@Composable
internal fun CostDetails(cost: com.masar.data.cost.TripCost, state: Screen.Preview) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var roundTrip by rememberSaveable { mutableStateOf(false) }
    var people by rememberSaveable { mutableStateOf(1) }
    val money = { amount: Double -> Formatters.money(context, amount, cost.currency) }
    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(Icons.Rounded.Payments, size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.cost_total, money(cost.adjusted(roundTrip, people))),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        listOfNotNull(
                            stringResource(R.string.cost_fuel_short, money(cost.fuelCost)),
                            cost.toll?.let { stringResource(R.string.cost_toll_short, money(it.amount)) },
                        ).joinToString(" + "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.cost_hide else R.string.cost_show),
                )
            }
            if (expanded) {
                val amount = Formatters.numbers(context).apply { maximumFractionDigits = 1 }.format(cost.energyAmount)
                val unit = Formatters.numbers(context).apply {
                    minimumFractionDigits = 3
                    maximumFractionDigits = 3
                }.format(cost.unitPrice)
                Text(
                    stringResource(
                        if (cost.energy ==
                            com.masar.data.cost.Energy.ELECTRIC
                        ) {
                            R.string.cost_energy_kwh
                        } else {
                            R.string.cost_energy_liters
                        },
                        amount,
                        unit,
                        if (cost.currency == "TND") "DT" else "€",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(if (cost.localPrice) R.string.cost_price_local else R.string.cost_price_default),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                cost.toll?.let {
                    Text(
                        stringResource(
                            R.string.cost_toll_detail,
                            money(it.amount),
                            Formatters.distance(context, it.tollMeters),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.nearbyParkings.firstOrNull()?.let { parking ->
                    val walk = (parking.distanceMeters * WALK_DETOUR / WALK_M_PER_MIN).toInt().coerceAtLeast(1)
                    val price = parking.poi.hourlyPrice
                    Text(
                        if (price != null) {
                            stringResource(
                                R.string.cost_parking_walk_price,
                                parking.poi.name ?: "Parking",
                                walk,
                                money(price),
                            )
                        } else {
                            stringResource(R.string.cost_parking_walk, parking.poi.name ?: "Parking", walk)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.FilterChip(
                        selected = roundTrip,
                        onClick = { roundTrip = !roundTrip },
                        label = { Text(stringResource(R.string.cost_round_trip)) },
                    )
                    for (n in 1..MAX_PEOPLE) {
                        androidx.compose.material3.FilterChip(
                            selected = people == n,
                            onClick = { people = n },
                            label = { Text(pluralStringResource(R.plurals.cost_people, n, n)) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.cost_estimate_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Étapes de l'itinéraire avant de partir (repliées par défaut). */
@Composable
internal fun StepsList(route: Route) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val steps = route.maneuvers.drop(1)
    androidx.compose.material3.TextButton(onClick = { open = !open }) {
        Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null)
        Text(
            pluralStringResource(R.plurals.steps_count, steps.size, steps.size),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    if (open) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.forEach { maneuver ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    com.masar.ui.components.ManeuverIcon(
                        maneuver.type,
                        size = 24.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        maneuver.instruction,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (maneuver.lengthMeters > 0) {
                        Text(
                            Formatters.distance(context, maneuver.lengthMeters),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Partager l'itinéraire choisi avant de partir : destination, durée, distance, coût et lien de carte. */
@Composable
internal fun ShareRouteButton(state: Screen.Preview, route: Route) {
    val context = LocalContext.current
    val start = route.geometry.points.first()
    val end = state.destination.location
    val link = "https://www.openstreetmap.org/directions?engine=fossgis_valhalla_car&route=" +
        "${start.latitude},${start.longitude};${end.latitude},${end.longitude}"
    val cost = state.selectedCost?.let {
        stringResource(R.string.cost_about, Formatters.money(context, it.total, it.currency))
    }
    val text = listOfNotNull(
        stringResource(
            R.string.share_route,
            state.destination.name,
            Formatters.duration(context, route.durationSeconds),
            Formatters.distance(context, route.distanceMeters),
        ),
        cost,
        link,
    ).joinToString("\n")
    androidx.compose.material3.TextButton(onClick = {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
    }) {
        Icon(Icons.Rounded.Share, contentDescription = null)
        Text(stringResource(R.string.share_route_button), modifier = Modifier.padding(start = 8.dp))
    }
}

/** Étape choisie avant de partir : « Via Total Access · Retirer ». */
@Composable
internal fun StopLine(stop: com.masar.data.search.Place, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconBadge(Icons.Rounded.AddLocation, size = 36.dp)
        Text(
            stringResource(R.string.navigation_via, stop.name),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = onRemove) { Text(stringResource(R.string.stop_remove)) }
    }
}

/** Trajet plus long que l'autonomie : prévoir un plein, dans la station la moins chère du trajet. */
@Composable
internal fun FuelStopTip(distanceMeters: Double, onFind: () -> Unit) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(
                Icons.Rounded.LocalGasStation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                stringResource(R.string.fuel_stop_tip, Formatters.distance(context, distanceMeters)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = onFind) { Text(stringResource(R.string.fuel_stop_find)) }
        }
    }
}

/** « Sur le trajet : Essence · Recharge · Aire » avant de partir. */
@Composable
internal fun AlongRouteRow(onSelect: (com.masar.data.places.PoiCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.along_route_title), style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            ALONG_ROUTE_CATEGORIES.forEach { (category, icon, label) ->
                androidx.compose.material3.AssistChip(
                    onClick = { onSelect(category) },
                    label = { Text(stringResource(label)) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                )
            }
        }
    }
}

private val ALONG_ROUTE_CATEGORIES = listOf(
    Triple(com.masar.data.places.PoiCategory.FUEL, Icons.Rounded.LocalGasStation, R.string.along_route_fuel),
    Triple(com.masar.data.places.PoiCategory.CHARGING, Icons.Rounded.EvStation, R.string.along_route_charging),
    Triple(com.masar.data.places.PoiCategory.REST_AREA, Icons.Rounded.Coffee, R.string.along_route_rest),
)

private const val METERS_PER_KM = 1_000.0

/** Trajet plus long que 75 % de l'autonomie (marge pour la réserve). */
internal fun needsFuelStop(route: Route, autonomyKm: Int?): Boolean =
    autonomyKm != null && route.distanceMeters > autonomyKm * METERS_PER_KM * RANGE_SHARE

/** Conseil de pause carburant au-delà de 75 % de l'autonomie (marge pour la réserve). */
private const val RANGE_SHARE = 0.75
private const val MAX_PEOPLE = 4
private const val WALK_M_PER_MIN = 80.0
private const val WALK_DETOUR = 1.3

/** Astuce montrée une seule fois (« Compris » la retire pour de bon). */
@Composable
internal fun OneTimeTip(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(
                Icons.Rounded.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.tip_ok)) }
        }
    }
}
