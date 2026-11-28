package com.morched.ui.home

import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.unit.dp
import com.morched.R

/** Accueil : barre de recherche, raccourcis, recentrage (la carte est dessinée dessous par MorchedApp). */
@Composable
fun HomeScreen(
    hasLocationPermission: Boolean,
    showRecenter: Boolean,
    onSearchClick: () -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    onHomeLongClick: () -> Unit,
    onWorkLongClick: () -> Unit,
    onRecenter: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        HomeOverlay(
            onSearchClick = onSearchClick,
            onHomeClick = onHomeClick,
            onWorkClick = onWorkClick,
            onHomeLongClick = onHomeLongClick,
            onWorkLongClick = onWorkLongClick,
            modifier = Modifier.padding(16.dp),
        )
        if (!hasLocationPermission) {
            PermissionBanner(
                onRequestPermission = onRequestPermission,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        } else if (showRecenter) {
            ExtendedFloatingActionButton(
                onClick = onRecenter,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("recenter"),
            ) {
                Text(stringResource(R.string.recenter))
            }
        }
    }
}

@Composable
private fun PermissionBanner(onRequestPermission: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.location_permission_rationale),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(onClick = onRequestPermission, modifier = Modifier.heightIn(min = 56.dp).fillMaxWidth()) {
                Text(stringResource(R.string.location_permission_grant))
            }
        }
    }
}

/** Barre de recherche et raccourcis : la partie testable de l'accueil, indépendante de la carte. */
@Composable
fun HomeOverlay(
    onSearchClick: () -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHomeLongClick: () -> Unit = {},
    onWorkLongClick: () -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBar(onClick = onSearchClick)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShortcutChip(stringResource(R.string.shortcut_home), onClick = onHomeClick, onLongClick = onHomeLongClick)
            ShortcutChip(stringResource(R.string.shortcut_work), onClick = onWorkClick, onLongClick = onWorkLongClick)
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

/** Raccourci Maison / Travail : tap = y aller, appui long = changer l'adresse (FEATURES A4). */
@Composable
private fun ShortcutChip(label: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val editLabel = stringResource(R.string.edit_shortcut)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = editLabel),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
