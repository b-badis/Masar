@file:Suppress("MatchingDeclarationName") // Les actions accompagnent le panneau.

package com.masar.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.ui.app.PickedPoint
import com.masar.ui.components.DismissibleSheet
import com.masar.ui.format.Formatters

/** Ce qu'on peut faire d'un point choisi sur la carte. */
class PickedPointActions(
    val onGo: () -> Unit,
    val onAddStop: () -> Unit,
    val onPark: () -> Unit,
    val onSaveFavorite: () -> Unit,
    val onSaveHome: () -> Unit,
    val onSaveWork: () -> Unit,
    val onDismiss: () -> Unit,
    /** Partager le point (WhatsApp, SMS…) : nom, adresse et lien de carte. */
    val onShare: () -> Unit = {},
)

/**
 * Appui long sur la carte : l'adresse du point, puis « Y aller », « Ajouter comme étape », « Je suis garé ici »,
 * « Partager » et « Enregistrer » (favori, Maison, Travail). Se ferme en touchant la carte ou en glissant vers le bas.
 */
@Composable
fun PickedPointSheet(picked: PickedPoint, myPosition: GeoPoint?, navigating: Boolean, actions: PickedPointActions) {
    val context = LocalContext.current
    DismissibleSheet(onDismiss = actions.onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        picked.address != null -> picked.address.name
                        picked.loading -> stringResource(R.string.picked_searching)
                        else -> stringResource(R.string.picked_point)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                val details = listOfNotNull(
                    picked.address?.address?.ifBlank { null },
                    myPosition?.let { Formatters.distance(context, GeoMath.distanceMeters(it, picked.point)) },
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (picked.loading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        }
        Button(onClick = actions.onGo, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(Icons.Rounded.Directions, contentDescription = null)
            Text(
                stringResource(if (navigating) R.string.picked_go_instead else R.string.picked_go),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(Icons.Rounded.AddLocationAlt, stringResource(R.string.picked_add_stop), actions.onAddStop)
            SheetButton(Icons.Rounded.DirectionsCar, stringResource(R.string.picked_park), actions.onPark)
            SheetButton(Icons.Rounded.Share, stringResource(R.string.share), actions.onShare)
        }
        Text(stringResource(R.string.picked_save), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(Icons.Rounded.StarBorder, stringResource(R.string.picked_favorite), actions.onSaveFavorite)
            SheetButton(Icons.Rounded.Home, stringResource(R.string.shortcut_home), actions.onSaveHome)
            SheetButton(Icons.Rounded.Business, stringResource(R.string.shortcut_work), actions.onSaveWork)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SheetButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
