package com.masar.ui.layers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.places.PoiCategory
import com.masar.data.prefs.ZONES_LAYER
import com.masar.ui.components.icon
import com.masar.ui.places.label

/** Calques de la carte : lieux des packs hors ligne et zones de stationnement en rue. */
@Composable
fun LayersSheet(
    selected: Set<String>,
    hasOfflineData: Boolean,
    onToggle: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 16.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.layers_title), style = MaterialTheme.typography.titleLarge)
            if (!hasOfflineData) {
                Text(
                    stringResource(R.string.layers_need_pack),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.offline_open)) }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LayerChip(
                        stringResource(R.string.layers_street_parking),
                        Icons.Rounded.Paid,
                        ZONES_LAYER in selected,
                    ) {
                        onToggle(ZONES_LAYER)
                    }
                    LAYER_CATEGORIES.forEach { category ->
                        LayerChip(stringResource(category.label()), category.icon(), category.name in selected) {
                            onToggle(category.name)
                        }
                    }
                }
                Text(
                    stringResource(R.string.layers_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.close))
            }
        }
    }
}

@Composable
private fun LayerChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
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

/** Catégories proposées en calque (pas les radars : jamais affichés, uniquement en zones radar). */
private val LAYER_CATEGORIES = listOf(
    PoiCategory.PARKING,
    PoiCategory.MOSQUE,
    PoiCategory.FUEL,
    PoiCategory.SUPERMARKET,
    PoiCategory.BAKERY,
    PoiCategory.PHARMACY,
    PoiCategory.HOSPITAL,
    PoiCategory.CHARGING,
)
