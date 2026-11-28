package com.masar.ui.preview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.core.common.AppError
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.TravelMode
import com.masar.ui.app.Screen
import com.masar.ui.components.MyLocationButton
import com.masar.ui.components.errorMessage
import com.masar.ui.format.Formatters

/** Hauteur réservée au panneau du bas : la carte cadre l'itinéraire au-dessus. */
val PreviewPanelHeight = 340.dp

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
) {
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.back))
                }
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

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
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = PreviewPanelHeight),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.mode == TravelMode.CAR) {
                    RouteOptionsRow(options = options, onChange = {
                        onInteraction()
                        onOptionsChange(it)
                    })
                } else {
                    Text(stringResource(R.string.preview_walking), color = MaterialTheme.colorScheme.secondary)
                }
                when {
                    state.isLoading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.loading_routes), color = MaterialTheme.colorScheme.onSurface)
                    }
                    state.error != null -> ErrorBlock(state.error, onRetry)
                    else -> {
                        state.routes.forEachIndexed { index, route ->
                            RouteCard(
                                route = route,
                                routes = state.routes,
                                selected = index == state.selected,
                                onClick = { onSelectRoute(index) },
                            )
                        }
                        if (state.mode == TravelMode.CAR) {
                            OutlinedButton(
                                onClick = onParking,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.preview_parking)) }
                        }
                        Button(
                            onClick = onStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("start_navigation"),
                        ) {
                            Text(
                                text = state.countdown?.let { stringResource(R.string.start_countdown, it) }
                                    ?: stringResource(R.string.start),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteOptionsRow(options: RouteOptions, onChange: (RouteOptions) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = options.avoidTolls,
            onClick = { onChange(options.copy(avoidTolls = !options.avoidTolls)) },
            label = { Text(stringResource(R.string.options_avoid_tolls)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        FilterChip(
            selected = options.avoidHighways,
            onClick = { onChange(options.copy(avoidHighways = !options.avoidHighways)) },
            label = { Text(stringResource(R.string.options_avoid_highways)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        FilterChip(
            selected = options.avoidFerries,
            onClick = { onChange(options.copy(avoidFerries = !options.avoidFerries)) },
            label = { Text(stringResource(R.string.options_avoid_ferries)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
}

@Composable
private fun RouteCard(route: Route, routes: List<Route>, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val fastest = routes.minOf { it.durationSeconds }
    val labels = buildList {
        if (route.durationSeconds == fastest) {
            add(stringResource(R.string.route_fastest))
        } else {
            add(stringResource(R.string.route_slower, Formatters.duration(context, route.durationSeconds - fastest)))
        }
        if (!route.hasTolls && routes.any { it.hasTolls }) add(stringResource(R.string.route_no_toll))
        if (route.hasTolls) add(stringResource(R.string.route_toll))
        if (route.hasHighways) add(stringResource(R.string.route_highway))
        if (route.hasFerries) add(stringResource(R.string.route_ferry))
    }
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 3.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    Formatters.duration(context, route.durationSeconds),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${Formatters.distance(context, route.distanceMeters)} · " +
                        stringResource(R.string.arrival_at, Formatters.arrivalTime(context, route.durationSeconds)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                labels.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun ErrorBlock(error: AppError, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = errorMessage(error),
            color = MaterialTheme.colorScheme.error,
        )
        Button(onClick = onRetry, modifier = Modifier.heightIn(min = 56.dp).fillMaxWidth()) {
            Text(stringResource(R.string.retry))
        }
    }
}
