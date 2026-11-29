package com.masar.ui.search

import android.location.Location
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.core.geo.GeoMath
import com.masar.data.places.PoiCategory
import com.masar.data.search.Place
import com.masar.ui.app.SearchTarget
import com.masar.ui.app.SearchUiState
import com.masar.ui.app.toGeoPoint
import com.masar.ui.components.IconBadge
import com.masar.ui.components.errorMessage
import com.masar.ui.components.icon
import com.masar.ui.format.Formatters
import com.masar.ui.places.AROUND_CATEGORIES
import com.masar.ui.places.label

@Composable
fun SearchScreen(
    target: SearchTarget,
    state: SearchUiState,
    history: List<Place>,
    userLocation: Location?,
    onQueryChange: (String) -> Unit,
    onPlaceSelected: (Place) -> Unit,
    onRemoveHistory: (Place) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCategory: (PoiCategory) -> Unit = {},
    onPickContact: () -> Unit = {},
    /** Trajet à plusieurs étapes : « + » sur un résultat l'ajoute comme étape, puis je choisis la destination. */
    onAddStop: ((Place) -> Unit)? = null,
    onRemovePendingStop: (Int) -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                text = stringResource(
                    when (target) {
                        SearchTarget.DESTINATION -> R.string.search_hint
                        SearchTarget.HOME -> R.string.set_home_title
                        SearchTarget.WORK -> R.string.set_work_title
                        SearchTarget.FAVORITE -> R.string.add_favorite_title
                        SearchTarget.STOP -> R.string.stop_add
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_field_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            shape = RoundedCornerShape(28.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .testTag("search_field"),
        )
        if (state.pendingStops.isNotEmpty()) PendingStops(state.pendingStops, onRemovePendingStop)
        if (target == SearchTarget.DESTINATION && state.pendingStops.isEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                AssistChip(
                    onClick = onPickContact,
                    label = { Text(stringResource(R.string.search_contacts)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                AROUND_CATEGORIES.forEach { category ->
                    AssistChip(
                        onClick = { onCategory(category) },
                        label = { Text(stringResource(category.label())) },
                        leadingIcon = {
                            Icon(category.icon(), contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
        when {
            state.isLoading && state.results.isEmpty() -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            state.error != null && state.results.isEmpty() -> Text(
                text = errorMessage(state.error),
                color = MaterialTheme.colorScheme.error,
            )
            state.query.trim().length < MIN_QUERY && history.isNotEmpty() -> {
                Text(
                    text = stringResource(R.string.search_recent),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                PlaceList(history, userLocation, onPlaceSelected, onRemove = onRemoveHistory, onAddStop = onAddStop)
            }
            state.query.trim().length >= MIN_QUERY && state.results.isEmpty() && !state.isLoading -> Text(
                text = stringResource(R.string.search_no_results),
                color = MaterialTheme.colorScheme.onBackground,
            )
            else -> PlaceList(state.results, userLocation, onPlaceSelected, onRemove = null, onAddStop = onAddStop)
        }
    }
}

private const val MIN_QUERY = 3

/** Étapes déjà choisies dans la recherche : « A · Boulangerie ✕ », puis « Choisissez la destination finale ». */
@Composable
private fun PendingStops(stops: List<Place>, onRemove: (Int) -> Unit) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            stops.forEachIndexed { index, stop ->
                androidx.compose.material3.InputChip(
                    selected = true,
                    onClick = { onRemove(index) },
                    label = {
                        Text(
                            com.masar.core.geo.RouteLegs.letter(index) + " · " + stop.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.stop_remove_named, stop.name),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Text(
            stringResource(R.string.search_choose_final),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun PlaceList(
    places: List<Place>,
    userLocation: Location?,
    onPlaceSelected: (Place) -> Unit,
    onRemove: ((Place) -> Unit)?,
    onAddStop: ((Place) -> Unit)? = null,
) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.testTag("search_results")) {
        items(places, key = { "${it.name}|${it.point.lat}|${it.point.lon}" }) { place ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable { onPlaceSelected(place) }
                    .padding(vertical = 8.dp),
            ) {
                IconBadge(place.kind.icon())
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        place.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (place.address.isNotBlank()) {
                        Text(
                            place.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                userLocation?.let {
                    Text(
                        Formatters.distance(context, GeoMath.distanceMeters(it.toGeoPoint(), place.location)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                if (onRemove != null && onAddStop == null) {
                    TextButton(onClick = { onRemove(place) }) { Text(stringResource(R.string.remove)) }
                }
                if (onAddStop != null) {
                    IconButton(onClick = { onAddStop(place) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Rounded.AddLocationAlt,
                            contentDescription = stringResource(R.string.search_add_stop, place.name),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }
}
