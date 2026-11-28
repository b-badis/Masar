package com.masar.ui.home

import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R

/** Informations affichées en cartes sur l'accueil (chacune facultative). */
data class HomeCards(
    val nextPrayerLabel: String? = null,
    val appointmentLabel: String? = null,
    val hasParkedCar: Boolean = false,
    val clipboardAddress: String? = null,
)

/** Actions de l'accueil (hors raccourcis de l'en-tête). */
data class HomeActions(
    val onPrayer: () -> Unit,
    val onAppointment: () -> Unit,
    val onCar: () -> Unit,
    val onForgetCar: () -> Unit,
    val onClipboardGo: () -> Unit,
    val onClipboardDismiss: () -> Unit,
    val onAroundMe: () -> Unit,
    val onEmergency: () -> Unit,
    val onSettings: () -> Unit,
)

/** Accueil : barre de recherche, raccourcis, recentrage (la carte est dessinée dessous par MasarApp). */
@Composable
fun HomeScreen(
    hasLocationPermission: Boolean,
    locationEnabled: Boolean,
    waitingForFix: Boolean,
    onOpenLocationSettings: () -> Unit,
    showRecenter: Boolean,
    cards: HomeCards,
    actions: HomeActions,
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
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeOverlay(
                onSearchClick = onSearchClick,
                onHomeClick = onHomeClick,
                onWorkClick = onWorkClick,
                onHomeLongClick = onHomeLongClick,
                onWorkLongClick = onWorkLongClick,
                extraChips = {
                    if (cards.hasParkedCar) {
                        SmallChip(
                            stringResource(R.string.my_car),
                            onClick = actions.onCar,
                            onLongClick = actions.onForgetCar,
                        )
                    }
                    SmallChip(stringResource(R.string.around_me), onClick = actions.onAroundMe)
                    SmallChip(stringResource(R.string.settings_title), onClick = actions.onSettings)
                },
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cards.clipboardAddress?.let { address ->
                InfoCard(
                    text = stringResource(R.string.clipboard_go, address),
                    action = stringResource(R.string.go),
                    onAction = actions.onClipboardGo,
                    onDismiss = actions.onClipboardDismiss,
                )
            }
            cards.appointmentLabel?.let {
                InfoCard(text = it, action = stringResource(R.string.go), onAction = actions.onAppointment)
            }
            cards.nextPrayerLabel?.let {
                InfoCard(text = it, action = stringResource(R.string.prayer_details), onAction = actions.onPrayer)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasLocationPermission) {
                    Button(
                        onClick = actions.onEmergency,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.emergency)) }
                }
                Box(modifier = Modifier.weight(1f))
                if (hasLocationPermission && showRecenter) {
                    ExtendedFloatingActionButton(
                        onClick = onRecenter,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("recenter"),
                    ) {
                        Text(stringResource(R.string.recenter))
                    }
                }
            }
            when {
                !hasLocationPermission -> PermissionBanner(onRequestPermission = onRequestPermission)
                !locationEnabled -> InfoCard(
                    text = stringResource(R.string.location_disabled),
                    action = stringResource(R.string.location_enable),
                    onAction = onOpenLocationSettings,
                )
                waitingForFix -> InfoCard(
                    text = stringResource(R.string.location_waiting),
                    action = stringResource(R.string.location_settings),
                    onAction = onOpenLocationSettings,
                )
            }
        }
    }
}

@Composable
private fun InfoCard(text: String, action: String, onAction: () -> Unit, onDismiss: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(action) }
            if (onDismiss != null) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("✕") }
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
    extraChips: @Composable () -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBar(onClick = onSearchClick)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            ShortcutChip(stringResource(R.string.shortcut_home), onClick = onHomeClick, onLongClick = onHomeLongClick)
            ShortcutChip(stringResource(R.string.shortcut_work), onClick = onWorkClick, onLongClick = onWorkLongClick)
            extraChips()
        }
    }
}

@Composable
private fun SmallChip(label: String, onClick: () -> Unit, onLongClick: () -> Unit = {}) =
    ShortcutChip(label, onClick, onLongClick)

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
