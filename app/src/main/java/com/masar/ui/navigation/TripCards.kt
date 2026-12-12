package com.masar.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.notes.MapErrorReporter
import com.masar.data.parking.ParkingPayApp
import com.masar.data.trips.TripRecord
import com.masar.ui.app.RestSuggestion
import com.masar.ui.format.Formatters
import com.masar.ui.preview.co2Text

/** « 2 h de route : faites une pause » avec l'aire la plus proche devant moi. */
@Composable
internal fun RestStopCard(suggestion: RestSuggestion, onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Coffee, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.rest_title), style = MaterialTheme.typography.titleMedium)
                    val area = suggestion.area
                    Text(
                        if (area != null) {
                            stringResource(
                                R.string.rest_detail,
                                area.poi.name ?: stringResource(R.string.rest_area),
                                Formatters.distance(context, area.aheadMeters ?: area.distanceMeters),
                            )
                        } else {
                            stringResource(R.string.rest_no_area)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.rest_later))
                }
                if (suggestion.area != null) {
                    Button(onClick = { onAnswer(true) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.prayer_stop_go))
                    }
                }
            }
        }
    }
}

/** Bilan du trajet : « 42 km · 38 min · ≈ 6,10 € · 5,2 kg CO₂ ». */
@Composable
internal fun TripSummaryLine(record: TripRecord, showCo2: Boolean) {
    val context = LocalContext.current
    val parts = listOfNotNull(
        Formatters.distance(context, record.distanceMeters),
        Formatters.duration(context, record.durationSeconds.toDouble()),
        record.cost?.let { cost ->
            record.currency?.let { stringResource(R.string.cost_about, Formatters.money(context, cost, it)) }
        },
        record.co2Kg?.takeIf { showCo2 && it > 0 }?.let { stringResource(R.string.co2_kg, co2Text(it)) },
    )
    Text(
        stringResource(R.string.trip_summary, parts.joinToString(" · ")),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // Rapport de fin : temps perdu dans les bouchons, zones de vigilance respectées.
    val jam = record.jamSeconds?.takeIf { it >= MIN_JAM_SHOWN_S }?.let {
        stringResource(R.string.trip_jam, Formatters.duration(context, it.toDouble()))
    }
    val zones = record.cautionZones?.takeIf { it > 0 }?.let { count ->
        val over = record.cautionZonesOverSpeed ?: 0
        if (over == 0) {
            stringResource(R.string.trip_zones_ok, count)
        } else {
            stringResource(R.string.trip_zones_over, count, over)
        }
    }
    listOfNotNull(jam, zones).forEach {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** En dessous d'une minute de bouchon, on n'en parle pas. */
private const val MIN_JAM_SHOWN_S = 60L

/** Payer le stationnement dans l'appli de la ville (PayByPhone, EasyPark…). */
@Composable
internal fun ParkingPayRow() {
    val context = LocalContext.current
    Text(stringResource(R.string.parking_pay_title), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ParkingPayApp.entries.forEach { app ->
            OutlinedButton(
                onClick = { app.open(context) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Payments, contentDescription = null)
                Text(app.label, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** « Une erreur sur la carte ? » : note publique et anonyme envoyée à OpenStreetMap. */
@Composable
internal fun MapErrorButton(onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Rounded.EditLocationAlt, contentDescription = null)
        Text(stringResource(R.string.map_error_button), modifier = Modifier.padding(start = 6.dp))
    }
    if (open) MapErrorDialog(onDismiss = { open = false }, onSend = { onSend(it) })
}

@Composable
fun MapErrorDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val valid = text.trim().length >= MapErrorReporter.MIN_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_error_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.map_error_public), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MapErrorReporter.MAX_LENGTH) },
                    label = { Text(stringResource(R.string.map_error_hint)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSend(text)
                    onDismiss()
                },
                enabled = valid,
            ) { Text(stringResource(R.string.map_error_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
