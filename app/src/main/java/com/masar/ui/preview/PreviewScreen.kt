package com.masar.ui.preview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.core.common.AppError
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.TravelMode
import com.masar.ui.app.Screen
import com.masar.ui.components.IconBadge
import com.masar.ui.components.MyLocationButton
import com.masar.ui.components.errorMessage
import com.masar.ui.format.Formatters
import com.masar.ui.traffic.color
import com.masar.ui.traffic.icon
import com.masar.ui.traffic.label

/** Hauteur réservée au panneau du bas : la carte cadre l'itinéraire au-dessus. */
val PreviewPanelHeight = 440.dp

private const val AUTO_START_SECONDS = 10f

@Composable
fun PreviewScreen(
    state: Screen.Preview,
    options: RouteOptions,
    onSelectRoute: (Int) -> Unit,
    onOptionsChange: (RouteOptions) -> Unit,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    onParking: () -> Unit = {},
    onMyLocation: () -> Unit = {},
    onParkAt: (com.masar.data.places.Poi) -> Unit = {},
    /** Retour à la voiture : photo de la place prise en se garant (null s'il n'y en a pas). */
    carPhoto: java.io.File? = null,
    carPhotoVersion: Int = 0,
) {
    val currentOnInteraction by androidx.compose.runtime.rememberUpdatedState(onInteraction)
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        DestinationHeader(state, onBack, Modifier.align(Alignment.TopCenter))
        MyLocationButton(
            onClick = {
                onInteraction()
                onMyLocation()
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = PreviewPanelHeight + 16.dp),
        )
        Surface(
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = PreviewPanelHeight)
                // Toucher ou faire défiler le panneau (parkings, options…) arrête le départ automatique.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            currentOnInteraction()
                        }
                    }
                },
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    state.isLoading -> LoadingBlock()
                    state.error != null -> ErrorBlock(state.error, onRetry)
                    else -> RoutesBlock(state, onSelectRoute, onStart)
                }
                carPhoto?.let { CarPhoto(it, carPhotoVersion) }
                state.zfe?.let { ZfeLine(it) }
                if (state.mode == TravelMode.CAR && !state.isLoading && state.error == null) {
                    state.selectedCost?.let { CostDetails(it, state) }
                }
                state.routes.getOrNull(state.selected)?.let { route ->
                    if (!state.isLoading) {
                        StepsList(route)
                        ShareRouteButton(state, route)
                    }
                }
                state.traffic?.takeIf { it.incidents.isNotEmpty() }?.let { TrafficSummary(it) }
                if (state.streetParking != null || state.nearbyParkings.isNotEmpty()) {
                    ParkingSuggestions(state, onParkAt = {
                        onInteraction()
                        onParkAt(it)
                    }, onSeeAll = onParking)
                }
                if (state.mode == TravelMode.CAR) {
                    OptionsRow(options = options, onParking = onParking, onChange = {
                        onInteraction()
                        onOptionsChange(it)
                    })
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.DirectionsWalk,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(stringResource(R.string.preview_walking), color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationHeader(state: Screen.Preview, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            IconBadge(Icons.Rounded.Place, size = 36.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    state.destination.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.destination.address.isNotBlank()) {
                    Text(
                        state.destination.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(vertical = 18.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp))
        Text(stringResource(R.string.loading_routes), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RoutesBlock(state: Screen.Preview, onSelectRoute: (Int) -> Unit, onStart: () -> Unit) {
    val context = LocalContext.current
    val selected = state.routes.getOrNull(state.selected) ?: return
    // Résumé de l'itinéraire choisi, en grand.
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            Formatters.duration(context, selected.durationSeconds),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "${Formatters.distance(context, selected.distanceMeters)} · " +
                stringResource(R.string.arrival_at, Formatters.arrivalTime(context, selected.durationSeconds)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
    if (state.mode == TravelMode.CAR) {
        val delay = state.traffic?.incidents?.sumOf { it.incident.delaySeconds ?: 0 } ?: 0
        TimePlanner(selected.durationSeconds + delay)
    }
    if (state.routes.size > 1) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            state.routes.forEachIndexed { index, route ->
                RouteCard(
                    route,
                    state.routes,
                    index == state.selected,
                    cost = state.costs.getOrNull(index),
                    costLoading = state.mode == TravelMode.CAR && state.costs.isEmpty(),
                    tags = state.tags.getOrNull(index).orEmpty(),
                ) { onSelectRoute(index) }
            }
        }
    } else {
        CostText(state.selectedCost, state.mode == TravelMode.CAR && state.costs.isEmpty())
        Text(
            (tagLabels(state.tags.getOrNull(state.selected).orEmpty()) + routeLabels(selected, state.routes))
                .distinct().joinToString(" · "),
            color = MaterialTheme.colorScheme.secondary,
        )
    }
    Button(
        onClick = onStart,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag("start_navigation"),
    ) {
        Icon(Icons.Rounded.Navigation, contentDescription = null)
        Text(
            text =
            state.countdown?.let { stringResource(R.string.start_countdown, it) } ?: stringResource(R.string.start),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
    state.countdown?.let {
        LinearProgressIndicator(
            progress = { it / AUTO_START_SECONDS },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun routeLabels(route: Route, routes: List<Route>): List<String> {
    val context = LocalContext.current
    val fastest = routes.minOf { it.durationSeconds }
    return buildList {
        if (route.durationSeconds != fastest) {
            add(stringResource(R.string.route_slower, Formatters.duration(context, route.durationSeconds - fastest)))
        }
        if (route.hasTolls) add(stringResource(R.string.route_toll))
        if (route.hasHighways) add(stringResource(R.string.route_highway))
        if (route.hasFerries) add(stringResource(R.string.route_ferry))
    }
}

@Composable
private fun RouteCard(
    route: Route,
    routes: List<Route>,
    selected: Boolean,
    cost: com.masar.data.cost.TripCost?,
    costLoading: Boolean,
    tags: Set<com.masar.data.routing.RouteTag>,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = with(MaterialTheme.colorScheme) { if (selected) secondaryContainer else surfaceVariant },
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.secondary) else null,
        modifier = Modifier.widthIn(min = 150.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                Formatters.duration(context, route.durationSeconds),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                Formatters.distance(context, route.distanceMeters),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CostText(cost, costLoading)
            Text(
                (tagLabels(tags) + routeLabels(route, routes)).distinct().joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

/** « ≈ 8,40 € » ; « … » pendant le calcul. */
@Composable
private fun CostText(cost: com.masar.data.cost.TripCost?, loading: Boolean) {
    val context = LocalContext.current
    when {
        cost != null -> Text(
            stringResource(R.string.cost_about, Formatters.money(context, cost.total, cost.currency)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        loading -> Text(
            stringResource(R.string.cost_loading),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun tagLabels(tags: Set<com.masar.data.routing.RouteTag>): List<String> =
    tags.sortedBy { it.ordinal }.map { tag ->
        stringResource(
            when (tag) {
                com.masar.data.routing.RouteTag.FASTEST -> R.string.route_fastest
                com.masar.data.routing.RouteTag.CHEAPEST -> R.string.route_cheapest
                com.masar.data.routing.RouteTag.NO_TOLL -> R.string.route_no_toll
                com.masar.data.routing.RouteTag.SHORTEST -> R.string.route_shortest
            },
        )
    }

@Composable
private fun OptionsRow(options: RouteOptions, onParking: () -> Unit, onChange: (RouteOptions) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        OptionChip(stringResource(R.string.options_avoid_tolls), Icons.Rounded.Toll, options.avoidTolls) {
            onChange(options.copy(avoidTolls = !options.avoidTolls))
        }
        OptionChip(stringResource(R.string.options_avoid_highways), Icons.Rounded.Speed, options.avoidHighways) {
            onChange(options.copy(avoidHighways = !options.avoidHighways))
        }
        OptionChip(stringResource(R.string.options_avoid_ferries), Icons.Rounded.DirectionsBoat, options.avoidFerries) {
            onChange(options.copy(avoidFerries = !options.avoidFerries))
        }
        AssistChip(
            onClick = onParking,
            label = { Text(stringResource(R.string.preview_parking)) },
            leadingIcon = {
                Icon(Icons.Rounded.LocalParking, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
}

@Composable
private fun OptionChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

/** Photo de la place, réduite à la taille de l'écran (lecture hors du fil principal). */
@Composable
private fun CarPhoto(file: java.io.File, version: Int) {
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, file, version) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= PHOTO_MAX_PX) sample *= 2
                android.graphics.BitmapFactory.decodeFile(
                    file.path,
                    android.graphics.BitmapFactory.Options().apply {
                        inSampleSize =
                            sample
                    },
                )
            }.getOrNull()
        }
    }
    bitmap?.let {
        androidx.compose.foundation.Image(
            bitmap = it.asImageBitmap(),
            contentDescription = stringResource(R.string.car_photo_title),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(16.dp)),
        )
    }
}

private const val PHOTO_MAX_PX = 1_080

/** « Zone à faibles émissions : interdite à votre Crit'Air 4 · Mo-Fr 08:00-20:00 ». */
@Composable
private fun ZfeLine(warning: com.masar.data.zfe.ZfeWarning) {
    val zone = warning.zone
    val vehicle = if (warning.vehicle == com.masar.data.zfe.CritAir.UNCLASSIFIED) {
        stringResource(R.string.critair_unclassified)
    } else {
        stringResource(R.string.critair_n, warning.vehicle.rank)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconBadge(
            Icons.Rounded.Block,
            size = 36.dp,
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
        )
        Column {
            Text(
                stringResource(
                    if (warning.destinationInside) R.string.zfe_destination_inside else R.string.zfe_crossed,
                    vehicle,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            val hours = zone.hours?.takeUnless { zone.isAllDay }
            Text(
                listOfNotNull(zone.name, hours ?: stringResource(R.string.zfe_all_day)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * « Partir à… » / « Arriver à… » : heure d'arrivée pour un départ choisi, ou heure de départ pour arriver à
 * l'heure (durée de l'itinéraire choisi, retard des bouchons actuels compris).
 */
@Composable
private fun TimePlanner(durationSeconds: Double) {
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
private fun CostDetails(cost: com.masar.data.cost.TripCost, state: Screen.Preview) {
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
private fun StepsList(route: Route) {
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
private fun ShareRouteButton(state: Screen.Preview, route: Route) {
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

private const val MAX_PEOPLE = 4
private const val WALK_M_PER_MIN = 80.0
private const val WALK_DETOUR = 1.3

/** Événements sur l'itinéraire : les deux premiers en clair, puis le nombre restant, et le retard total. */
@Composable
private fun TrafficSummary(report: com.masar.data.traffic.TrafficReport) {
    val context = LocalContext.current
    val first = report.incidents.first().incident
    val delay = report.incidents.sumOf { it.incident.delaySeconds ?: 0 }
    val lines = report.incidents.take(2).map { routeIncident ->
        val incident = routeIncident.incident
        listOfNotNull(
            incident.kind.label(),
            incident.road,
            stringResource(R.string.incident_at_km, Formatters.distance(context, routeIncident.alongMeters)),
        ).joinToString(" · ")
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconBadge(
            first.kind.icon(),
            size = 36.dp,
            container = first.kind.color(),
            content = androidx.compose.ui.graphics.Color.White,
        )
        Column {
            lines.forEach {
                Text(it, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val extra = report.incidents.size - lines.size
            val footer = listOfNotNull(
                extra.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.incident_more, it, it) },
                delay.takeIf { it >= MIN_DELAY_S }?.let {
                    stringResource(R.string.incident_delay, Formatters.duration(context, it.toDouble()))
                },
                report.source?.label(),
            ).joinToString(" · ")
            Text(footer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val MIN_DELAY_S = 60

/** « Se garer » : parkings recommandés à distance de marche et stationnement en rue (FEATURES O1). */
@Composable
private fun ParkingSuggestions(
    state: Screen.Preview,
    onParkAt: (com.masar.data.places.Poi) -> Unit,
    onSeeAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.preview_park_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.nearbyParkings.isNotEmpty()) {
                TextButton(onClick = onSeeAll) { Text(stringResource(R.string.preview_park_all)) }
            }
        }
        state.streetParking?.let { StreetParkingLine(it) }
        state.nearbyParkings.forEach { ParkingSuggestionRow(it, onClick = { onParkAt(it.poi) }) }
    }
}

@Composable
private fun ParkingSuggestionRow(ranked: com.masar.data.places.RankedPoi, onClick: () -> Unit) {
    val context = LocalContext.current
    val poi = ranked.poi
    val format = com.masar.ui.format.Formatters.numbers(LocalContext.current).apply { maximumFractionDigits = 2 }
    val price = when {
        poi.hourlyPrice != null -> stringResource(R.string.parking_hourly, format.format(poi.hourlyPrice))
        poi.isFree == true -> stringResource(R.string.parking_free)
        poi.isFree == false -> stringResource(R.string.parking_paid)
        else -> null
    }
    val details = listOfNotNull(
        stringResource(
            R.string.places_walk,
            Formatters.duration(context, ranked.distanceMeters * WALK_SECONDS_PER_METER),
        ),
        price,
        poi.dailyPrice?.let { stringResource(R.string.parking_price_24h, format.format(it)) },
        poi.capacity?.let { stringResource(R.string.parking_capacity, it) },
    ).joinToString(" · ")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
    ) {
        IconBadge(Icons.Rounded.LocalParking, size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                poi.name ?: poi.brand ?: stringResource(R.string.parking_unnamed),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                details,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.preview_park_go))
    }
}

/** Marche ~4,5 km/h, en tenant compte des détours (la ligne droite sous-estime). */
private const val WALK_SECONDS_PER_METER = 0.8 * 1.3

/** Stationnement en rue à destination : zone et tarif, et la zone voisine moins chère (pack hors ligne). */
@Composable
private fun StreetParkingLine(info: com.masar.data.offline.StreetParkingInfo) {
    val context = LocalContext.current
    val format = com.masar.ui.format.Formatters.numbers(LocalContext.current).apply { maximumFractionDigits = 2 }
    val main = stringResource(R.string.street_parking_zone, info.zone.zone, format.format(info.zone.eurosPerHour))
    val cheaper = info.cheaper?.let { zone ->
        stringResource(
            R.string.street_parking_cheaper,
            zone.zone,
            format.format(zone.eurosPerHour),
            Formatters.distance(context, info.cheaperDistanceMeters ?: 0.0),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconBadge(Icons.Rounded.LocalParking, size = 36.dp)
        Column {
            Text(main, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            cheaper?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }
            Text(
                stringResource(R.string.street_parking_indicative),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorBlock(error: AppError, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = errorMessage(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.heightIn(min = 56.dp).fillMaxWidth(),
        ) {
            Text(stringResource(R.string.retry), style = MaterialTheme.typography.titleMedium)
        }
    }
}
