package com.masar.ui.settings

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.masar.R
import com.masar.data.prefs.AppSettings
import com.masar.data.prefs.OptionalFeature
import com.masar.ui.navigation.MapErrorDialog

/** Options affichées : chaque aide peut être masquée pour garder une interface simple. */
@Composable
internal fun FeaturesGroup(
    settings: AppSettings,
    query: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onMapError: (String) -> Unit,
    onShareTrace: () -> Unit = {},
) {
    val labels = OptionalFeature.entries.associateWith { stringResource(it.label()) }
    Group(
        title = stringResource(R.string.settings_group_features),
        icon = Icons.Rounded.Tune,
        keywords = labels.values.toList() + stringResource(R.string.settings_car_bluetooth) +
            stringResource(R.string.settings_record_gps),
        query = query,
        expandedByDefault = false,
    ) {
        Section {
            Text(
                stringResource(R.string.settings_features_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OptionalFeature.entries.forEach { feature ->
                SwitchRow(feature.icon(), labels.getValue(feature), settings.shows(feature)) { shown ->
                    onUpdate {
                        it.copy(
                            hiddenFeatures = if (shown) {
                                it.hiddenFeatures - feature.name
                            } else {
                                it.hiddenFeatures + feature.name
                            },
                        )
                    }
                }
            }
            if (settings.shows(OptionalFeature.MAP_NOTES)) MapErrorHere(onMapError)
        }
        Section { CarBluetoothRow(settings, onUpdate) }
        Section {
            SwitchRow(
                Icons.Rounded.Route,
                stringResource(R.string.settings_record_gps),
                settings.recordGps,
            ) { v -> onUpdate { it.copy(recordGps = v) } }
            Text(
                stringResource(R.string.settings_record_gps_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (settings.recordGps) {
                OutlinedButton(onClick = onShareTrace, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.settings_record_gps_share))
                }
            }
        }
    }
}

@Composable
private fun MapErrorHere(onSend: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.map_error_here))
    }
    if (open) MapErrorDialog(onDismiss = { open = false }, onSend = onSend)
}

/** Ma voiture (Bluetooth) : à la connexion, la destination habituelle est proposée en notification. */
@Composable
private fun CarBluetoothRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    var devices by androidx.compose.runtime.remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) devices = bondedDevices(context)
    }
    Label(Icons.Rounded.Bluetooth, stringResource(R.string.settings_car_bluetooth))
    Text(
        settings.carBluetoothName?.let { stringResource(R.string.settings_car_bluetooth_set, it) }
            ?: stringResource(R.string.settings_car_bluetooth_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canConnect(context)) {
                permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                devices = bondedDevices(context)
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(R.string.settings_car_bluetooth_choose)) }
    if (settings.carBluetooth != null) {
        TextButton(
            onClick = { onUpdate { it.copy(carBluetooth = null, carBluetoothName = null) } },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.settings_car_bluetooth_forget)) }
    }
    devices?.let { list ->
        AlertDialog(
            onDismissRequest = { devices = null },
            title = { Text(stringResource(R.string.settings_car_bluetooth_choose)) },
            text = {
                Column {
                    if (list.isEmpty()) Text(stringResource(R.string.settings_car_bluetooth_none))
                    list.forEach { (address, name) ->
                        TextButton(
                            onClick = {
                                onUpdate { it.copy(carBluetooth = address, carBluetoothName = name) }
                                devices = null
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { devices = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun canConnect(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
    PackageManager.PERMISSION_GRANTED

/** Appareils Bluetooth associés au téléphone (adresse, nom). */
private fun bondedDevices(context: Context): List<Pair<String, String>> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return emptyList()
    }
    val adapter = ContextCompat.getSystemService(context, BluetoothManager::class.java)?.adapter ?: return emptyList()
    return try {
        adapter.bondedDevices.orEmpty().map { it.address to (it.name ?: it.address) }.sortedBy { it.second }
    } catch (ignored: SecurityException) {
        emptyList()
    }
}

private fun OptionalFeature.label(): Int = when (this) {
    OptionalFeature.REST_REMINDER -> R.string.feature_rest
    OptionalFeature.WEATHER -> R.string.feature_weather
    OptionalFeature.CO2 -> R.string.feature_co2
    OptionalFeature.STOPS -> R.string.feature_stops
    OptionalFeature.TRIP_SUMMARY -> R.string.feature_summary
    OptionalFeature.PARKING_PAYMENT -> R.string.feature_parking_pay
    OptionalFeature.MAP_NOTES -> R.string.feature_map_notes
    OptionalFeature.ROUTE_DOWNLOAD -> R.string.feature_route_download
}

private fun OptionalFeature.icon(): ImageVector = when (this) {
    OptionalFeature.REST_REMINDER -> Icons.Rounded.Coffee
    OptionalFeature.WEATHER -> Icons.Rounded.Thermostat
    OptionalFeature.CO2 -> Icons.Rounded.Eco
    OptionalFeature.STOPS -> Icons.Rounded.Timeline
    OptionalFeature.TRIP_SUMMARY -> Icons.Rounded.Insights
    OptionalFeature.PARKING_PAYMENT -> Icons.Rounded.Payments
    OptionalFeature.MAP_NOTES -> Icons.Rounded.EditLocationAlt
    OptionalFeature.ROUTE_DOWNLOAD -> Icons.Rounded.CloudDownload
}
