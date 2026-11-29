package com.masar.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.places.ParkingSort
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.prayer.matches
import com.masar.ui.app.PlacesMode
import com.masar.ui.app.Screen
import com.masar.ui.components.IconBadge
import com.masar.ui.components.ScreenHeader
import com.masar.ui.components.errorMessage
import com.masar.ui.components.icon
import com.masar.ui.format.Formatters
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Lieux sur la route / autour de moi / autour de la destination (FEATURES O1–O5). */
@Composable
fun PlacesScreen(
    state: Screen.Places,
    onCategory: (PoiCategory) -> Unit,
    onParkingSort: (ParkingSort) -> Unit,
    onToggleOpenOnly: () -> Unit,
    onSelect: (RankedPoi) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    details: PlaceDetailsContext = PlaceDetailsContext(),
    onSaveMosqueTimes: (com.masar.data.prayer.MosqueSchedule) -> Unit = {},
    onDeleteMosqueTimes: (com.masar.core.geo.GeoPoint) -> Unit = {},
) {
    var editingMosque by remember { mutableStateOf<com.masar.data.places.Poi?>(null) }
    editingMosque?.let { mosque ->
        MosqueTimesDialog(
            mosque = mosque,
            existing = details.mosqueSchedules.firstOrNull { it.matches(mosque.location) },
            onSave = {
                onSaveMosqueTimes(it)
                editingMosque = null
            },
            onDelete = {
                onDeleteMosqueTimes(mosque.location)
                editingMosque = null
            },
            onDismiss = { editingMosque = null },
        )
    }
    val categories = if (state.mode == PlacesMode.ALONG_ROUTE) ALONG_ROUTE_CATEGORIES else AROUND_CATEGORIES
    val visible = if (state.openOnly) state.results.filter { it.openOnArrival != false } else state.results
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            title = stringResource(
                when (state.mode) {
                    PlacesMode.ALONG_ROUTE -> R.string.places_along_route
                    PlacesMode.AROUND_ME -> R.string.places_around_me
                    PlacesMode.AROUND_DESTINATION -> R.string.places_around_destination
                },
            ),
            onBack = onBack,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            categories.forEach { category ->
                FilterChip(
                    selected = category == state.category,
                    onClick = { onCategory(category) },
                    label = { Text(stringResource(category.label())) },
                    leadingIcon = { Icon(category.icon(), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            FilterChip(
                selected = state.openOnly,
                onClick = onToggleOpenOnly,
                label = { Text(stringResource(R.string.places_open_on_arrival)) },
            )
            if (state.category == PoiCategory.PARKING || state.category == PoiCategory.FUEL) {
                ParkingSort.entries.forEach { sort ->
                    FilterChip(
                        selected = sort == state.parkingSort,
                        onClick = { onParkingSort(sort) },
                        label = {
                            Text(
                                stringResource(
                                    when (sort) {
                                        ParkingSort.RECOMMENDED -> R.string.parking_recommended
                                        ParkingSort.CLOSEST -> R.string.parking_closest
                                        ParkingSort.CHEAPEST -> R.string.parking_cheapest
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }
        state.beforePrayer?.let { prayer ->
            val time = prayer.time.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
            Text(
                stringResource(R.string.places_before_prayer, stringResource(prayer.prayer.label()), time),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        when {
            state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            state.error != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(errorMessage(state.error, places = true), color = MaterialTheme.colorScheme.error)
                Button(onClick = onRetry, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.retry))
                }
            }
            visible.isEmpty() -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp),
            ) {
                IconBadge(state.category.icon(), size = 64.dp)
                Text(stringResource(R.string.places_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(modifier = Modifier.testTag("places_results")) {
                items(visible, key = { it.poi.id }) { ranked ->
                    PoiRow(ranked, state.mode, details, onClick = { onSelect(ranked) }, onEditTimes = {
                        editingMosque =
                            ranked.poi
                    })
                    HorizontalDivider()
                }
                // Attribution ODbL : les lieux viennent d'OpenStreetMap.
                item {
                    Text(
                        stringResource(R.string.places_attribution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PoiRow(
    ranked: RankedPoi,
    mode: PlacesMode,
    placeDetails: PlaceDetailsContext,
    onClick: () -> Unit,
    onEditTimes: () -> Unit,
) {
    val context = LocalContext.current
    val poi = ranked.poi
    val extra = placeExtras(poi, placeDetails)
    val details = buildList {
        when {
            ranked.aheadMeters != null -> add(
                stringResource(R.string.places_ahead, Formatters.distance(context, ranked.aheadMeters)),
            )
            mode == PlacesMode.AROUND_DESTINATION -> add(
                stringResource(R.string.places_walk, Formatters.duration(context, ranked.distanceMeters * WALK_FACTOR)),
            )
            else -> add(Formatters.distance(context, ranked.distanceMeters))
        }
        ranked.detourSeconds?.let { add(stringResource(R.string.places_detour, Formatters.duration(context, it))) }
        when (ranked.openOnArrival) {
            true -> add(stringResource(R.string.places_open))
            false -> add(stringResource(R.string.places_closed))
            null -> poi.openingHours?.let { add(it) }
        }
        if (poi.category == PoiCategory.PARKING) {
            when {
                extra.isNotEmpty() -> Unit
                poi.isFree == true -> add(stringResource(R.string.parking_free))
                poi.isFree == false -> add(stringResource(R.string.parking_paid))
                else -> add(stringResource(R.string.parking_price_unknown))
            }
            poi.capacity?.let { add(stringResource(R.string.parking_capacity, it)) }
            poi.maxHeight?.let { add(stringResource(R.string.parking_max_height, it)) }
        }
        if (poi.category == PoiCategory.HOSPITAL && poi.hasEmergency) add(stringResource(R.string.hospital_emergency))
        if (poi.hasWheelchairAccess) add("♿")
    }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        IconBadge(poi.category.icon())
        Column(modifier = Modifier.weight(1f)) {
            Text(
                poi.name ?: poi.brand ?: stringResource(poi.category.label()),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (extra.isNotEmpty()) {
                Text(
                    extra,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (poi.category == PoiCategory.MOSQUE) {
            androidx.compose.material3.TextButton(onClick = onEditTimes) { Text(stringResource(R.string.mosque_times)) }
        }
        poi.website?.takeIf { poi.category == PoiCategory.MOSQUE || poi.category == PoiCategory.PARKING }?.let { url ->
            androidx.compose.material3.TextButton(onClick = { runCatching { uriHandler.openUri(url) } }) {
                Text(stringResource(R.string.place_website))
            }
        }
        if (mode == PlacesMode.ALONG_ROUTE) {
            FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = 44.dp)) {
                Text(stringResource(R.string.places_add_stop))
            }
        }
    }
}

/** Secondes par mètre à pied (~4,5 km/h). */
private const val WALK_FACTOR = 0.8
