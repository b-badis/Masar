package com.morched.ui.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.morched.R
import com.morched.core.geo.GeoPoint
import com.morched.ui.map.MapLibreMap

/** Vue initiale couvrant la France et la Tunisie. */
private val INITIAL_CENTER = GeoPoint(latitude = 42.0, longitude = 6.0)
private const val INITIAL_ZOOM = 3.8

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onSearchClick: () -> Unit = {},
    onHomeClick: () -> Unit = {},
    onWorkClick: () -> Unit = {},
) {
    val mapDescription = stringResource(R.string.map_description)
    Box(modifier = modifier.fillMaxSize()) {
        MapLibreMap(
            center = INITIAL_CENTER,
            zoom = INITIAL_ZOOM,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapDescription },
        )
        HomeOverlay(
            onSearchClick = onSearchClick,
            onHomeClick = onHomeClick,
            onWorkClick = onWorkClick,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp),
        )
        Text(
            text = stringResource(R.string.map_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(8.dp),
        )
    }
}

/** Barre de recherche et raccourcis : la partie testable de l'accueil, indépendante de la carte. */
@Composable
fun HomeOverlay(
    onSearchClick: () -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBar(onClick = onSearchClick)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShortcutChip(label = stringResource(R.string.shortcut_home), onClick = onHomeClick)
            ShortcutChip(label = stringResource(R.string.shortcut_work), onClick = onWorkClick)
        }
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("search_bar"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = stringResource(R.string.search_hint),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun ShortcutChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.heightIn(min = 48.dp),
    )
}
