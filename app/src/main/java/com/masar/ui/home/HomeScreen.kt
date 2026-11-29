package com.masar.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.ui.components.IconBadge
import com.masar.ui.components.MyLocationButton

/** Informations affichées en cartes sur l'accueil (chacune facultative). */
data class HomeCards(
    val nextPrayerLabel: String? = null,
    val appointmentLabel: String? = null,
    val hasParkedCar: Boolean = false,
    val clipboardAddress: String? = null,
    /** Temps de trajet actuel vers Maison / Travail (« 18 min »), si connu. */
    val homeEta: String? = null,
    val workEta: String? = null,
    /** « Travail · 22 min » : là où je vais d'habitude à cette heure-ci. */
    val suggestion: String? = null,
    /** Lieux favoris (école, famille…) : un toucher pour y aller, appui long pour les retirer. */
    val favorites: List<com.masar.data.search.Place> = emptyList(),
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
    val onLayers: () -> Unit = {},
    val onSuggestion: () -> Unit = {},
    val onDismissSuggestion: () -> Unit = {},
    val onVoice: (() -> Unit)? = null,
    val onFavorite: (com.masar.data.search.Place) -> Unit = {},
    val onRemoveFavorite: (com.masar.data.search.Place) -> Unit = {},
    val onAddFavorite: () -> Unit = {},
)

/**
 * Accueil : une barre de recherche, des raccourcis, quelques cartes d'information au besoin.
 * La carte est dessinée dessous par MasarApp ; tout ce qui sert souvent est sous le pouce.
 */
@Composable
fun HomeScreen(
    hasLocationPermission: Boolean,
    locationEnabled: Boolean,
    waitingForFix: Boolean,
    onOpenLocationSettings: () -> Unit,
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
        HomeOverlay(
            onSearchClick = onSearchClick,
            onHomeClick = onHomeClick,
            onWorkClick = onWorkClick,
            onHomeLongClick = onHomeLongClick,
            onWorkLongClick = onWorkLongClick,
            onSettings = actions.onSettings,
            homeEta = cards.homeEta,
            workEta = cards.workEta,
            onVoice = actions.onVoice,
            extraChips = {
                if (cards.hasParkedCar) {
                    ShortcutChip(
                        stringResource(R.string.my_car),
                        Icons.Rounded.DirectionsCar,
                        onClick = actions.onCar,
                        onLongClick = actions.onForgetCar,
                    )
                }
                cards.favorites.forEach { place ->
                    ShortcutChip(
                        place.name,
                        Icons.Rounded.Star,
                        onClick = { actions.onFavorite(place) },
                        onLongClick = { actions.onRemoveFavorite(place) },
                    )
                }
                ShortcutChip(stringResource(R.string.add_favorite), Icons.Rounded.Add, onClick = actions.onAddFavorite)
                ShortcutChip(stringResource(R.string.around_me), Icons.Rounded.Explore, onClick = actions.onAroundMe)
                ShortcutChip(stringResource(R.string.layers_title), Icons.Rounded.Layers, onClick = actions.onLayers)
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                if (hasLocationPermission) {
                    Surface(
                        onClick = actions.onEmergency,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shadowElevation = 4.dp,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                Icons.Rounded.LocalHospital,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(stringResource(R.string.emergency), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                MyLocationButton(onClick = onRecenter)
            }
            cards.suggestion?.let { text ->
                InfoCard(
                    icon = Icons.Rounded.Navigation,
                    text = text,
                    action = stringResource(R.string.go),
                    onAction = actions.onSuggestion,
                    onDismiss = actions.onDismissSuggestion,
                )
            }
            cards.clipboardAddress?.let { address ->
                InfoCard(
                    icon = Icons.Rounded.ContentPaste,
                    text = stringResource(R.string.clipboard_go, address),
                    action = stringResource(R.string.go),
                    onAction = actions.onClipboardGo,
                    onDismiss = actions.onClipboardDismiss,
                )
            }
            cards.appointmentLabel?.let {
                InfoCard(Icons.Rounded.Event, it, stringResource(R.string.go), actions.onAppointment)
            }
            cards.nextPrayerLabel?.let {
                InfoCard(Icons.Rounded.Mosque, it, stringResource(R.string.prayer_details), actions.onPrayer)
            }
            when {
                !hasLocationPermission -> PermissionBanner(onRequestPermission = onRequestPermission)
                !locationEnabled -> InfoCard(
                    icon = Icons.Rounded.GpsOff,
                    text = stringResource(R.string.location_disabled),
                    action = stringResource(R.string.location_enable),
                    onAction = onOpenLocationSettings,
                )
                waitingForFix -> InfoCard(
                    icon = Icons.Rounded.LocationSearching,
                    text = stringResource(R.string.location_waiting),
                    action = stringResource(R.string.location_settings),
                    onAction = onOpenLocationSettings,
                )
            }
        }
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    text: String,
    action: String,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            IconBadge(icon, size = 40.dp)
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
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
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(Icons.Rounded.LocationSearching)
                Text(
                    text = stringResource(R.string.location_permission_rationale),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Button(onClick = onRequestPermission, modifier = Modifier.heightIn(min = 56.dp).fillMaxWidth()) {
                Text(stringResource(R.string.location_permission_grant), style = MaterialTheme.typography.titleMedium)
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
    onSettings: (() -> Unit)? = null,
    extraChips: @Composable () -> Unit = {},
    homeEta: String? = null,
    workEta: String? = null,
    onVoice: (() -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SearchBar(onClick = onSearchClick, onSettings = onSettings, onVoice = onVoice)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            // « Maison · 18 min » : un toucher et c'est parti.
            ShortcutChip(
                listOfNotNull(stringResource(R.string.shortcut_home), homeEta).joinToString(" · "),
                Icons.Rounded.Home,
                onHomeClick,
                onHomeLongClick,
            )
            ShortcutChip(
                listOfNotNull(stringResource(R.string.shortcut_work), workEta).joinToString(" · "),
                Icons.Rounded.Work,
                onWorkClick,
                onWorkLongClick,
            )
            extraChips()
        }
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit, onSettings: (() -> Unit)?, onVoice: (() -> Unit)? = null) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag("search_bar"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = stringResource(R.string.search_hint),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            )
            if (onVoice != null) {
                IconButton(onClick = onVoice, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.voice_command),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (onSettings != null) {
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("open_settings")) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Raccourci (Maison, Travail…) : tap = y aller, appui long = changer l'adresse (FEATURES A4). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutChip(label: String, icon: ImageVector, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    val editLabel = stringResource(R.string.edit_shortcut)
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = editLabel),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
