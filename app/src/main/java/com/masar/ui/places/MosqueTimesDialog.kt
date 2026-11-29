package com.masar.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.places.Poi
import com.masar.data.prayer.MosqueSchedule
import com.masar.data.prayer.MosqueTime
import com.masar.data.prayer.Prayer

private const val JUMUA = "JUMUA"

/**
 * Saisie des horaires d'une mosquée : pour chaque prière, une heure (« 13:45 ») ou un délai après l'adhan
 * calculé (« +10 », qui suit les saisons). Vide : horaire calculé.
 */
@Composable
fun MosqueTimesDialog(
    mosque: Poi,
    existing: MosqueSchedule?,
    onSave: (MosqueSchedule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val prayers = Prayer.entries.filter { it != Prayer.SUNRISE }
    val inputs = remember(mosque.id) {
        mutableStateMapOf<String, String>().apply {
            prayers.forEach { put(it.name, existing?.times?.get(it)?.text().orEmpty()) }
            put(JUMUA, existing?.jumua.orEmpty())
        }
    }
    val invalid = inputs.filter { (key, value) ->
        value.isNotBlank() &&
            (if (key == JUMUA) MosqueTime.parse(value)?.fixed == null else MosqueTime.parse(value) == null)
    }.keys
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(mosque.name ?: stringResource(R.string.mosque_times)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.mosque_times_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                (
                    prayers.map { it.name to stringResource(it.label()) } +
                        (JUMUA to stringResource(R.string.mosque_jumua_label))
                    )
                    .forEach { (key, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, modifier = Modifier.width(96.dp))
                            OutlinedTextField(
                                value = inputs[key].orEmpty(),
                                onValueChange = { inputs[key] = it },
                                singleLine = true,
                                isError = key in invalid,
                                placeholder = { Text(if (key == JUMUA) "13:30" else "+10") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
            }
        },
        confirmButton = {
            TextButton(
                enabled = invalid.isEmpty(),
                onClick = {
                    val times = prayers.mapNotNull { prayer ->
                        MosqueTime.parse(inputs[prayer.name].orEmpty())?.let {
                            prayer to
                                it
                        }
                    }.toMap()
                    val jumua = MosqueTime.parse(inputs[JUMUA].orEmpty())?.fixed
                    if (times.isEmpty() && jumua == null) {
                        onDelete()
                    } else {
                        onSave(
                            MosqueSchedule(
                                name = mosque.name.orEmpty(),
                                lat = mosque.location.latitude,
                                lon = mosque.location.longitude,
                                times = times,
                                jumua = jumua,
                            ),
                        )
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.remove)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
