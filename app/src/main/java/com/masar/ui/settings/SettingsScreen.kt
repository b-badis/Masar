package com.masar.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.masar.BuildConfig
import com.masar.R
import com.masar.core.locale.AppLanguage
import com.masar.core.locale.AppLocale
import com.masar.data.fuel.FuelType
import com.masar.data.prayer.AsrMadhab
import com.masar.data.prayer.PrayerMethod
import com.masar.data.prefs.AppSettings
import com.masar.data.prefs.NightMode
import com.masar.data.prefs.SpeedDisplay
import com.masar.data.prefs.ZoneLabel
import com.masar.ui.components.IconBadge
import com.masar.ui.components.ScreenHeader
import com.masar.ui.places.label

/** Réglages sur un seul écran, en quelques cartes, sans sous-menus (FEATURES J1, J3). */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    beaconsCount: Int,
    confirmedBeacons: Int,
    onClearBeacons: () -> Unit,
    offlineData: OfflineDataState,
    onDownloadPack: (com.masar.data.offline.PackInfo) -> Unit,
    onDeletePack: (String) -> Unit,
    onImportPack: () -> Unit,
    trips: List<com.masar.data.trips.TripRecord>,
    offlineMaps: OfflineMapsState,
    onDownloadMap: (com.masar.data.offline.MapInfo) -> Unit,
    onDeleteMap: (String) -> Unit,
    onClearTrips: () -> Unit,
    voiceEnabled: Boolean,
    notesCount: Int,
    crashLog: () -> String,
    onToggleVoice: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onEnableCalendar: () -> Unit,
    onClearNotes: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    backupMessage: Boolean?,
    onClearAll: () -> Unit,
    onShareCrashLog: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    language: AppLanguage = AppLocale.current,
    onLanguage: (AppLanguage) -> Unit = {},
) {
    var showCrashLog by rememberSaveable { mutableStateOf(false) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.settings_title), onBack = onBack)

        Section {
            Label(Icons.Rounded.Language, stringResource(R.string.settings_language))
            ChoiceRow(AppLanguage.entries, language, label = {
                if (it == AppLanguage.SYSTEM) stringResource(R.string.settings_language_system) else it.nativeName
            }) { v -> onLanguage(v) }
            Text(
                stringResource(R.string.settings_language_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section {
            SwitchRow(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.settings_voice), voiceEnabled) {
                onToggleVoice()
            }
            Label(Icons.Rounded.Speed, stringResource(R.string.settings_speed_tolerance))
            ChoiceRow(listOf(0, 5, 10), settings.speedToleranceKmh, label = { "+$it km/h" }) { v ->
                onUpdate { it.copy(speedToleranceKmh = v) }
            }
            Label(Icons.Rounded.Speed, stringResource(R.string.settings_speed_display))
            ChoiceRow(SpeedDisplay.entries, settings.speedDisplay, label = { stringResource(it.label()) }) { v ->
                onUpdate { it.copy(speedDisplay = v) }
            }
            Label(Icons.Rounded.DarkMode, stringResource(R.string.settings_night_mode))
            ChoiceRow(NightMode.entries, settings.nightMode, label = { stringResource(it.label()) }) { v ->
                onUpdate { it.copy(nightMode = v) }
            }
            SwitchRow(
                Icons.Rounded.Warning,
                stringResource(R.string.settings_danger_zones),
                settings.dangerZonesEnabled,
            ) { v ->
                onUpdate { it.copy(dangerZonesEnabled = v) }
            }
            if (settings.dangerZonesEnabled) {
                Text(stringResource(R.string.settings_zone_label), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(ZoneLabel.entries, settings.zoneLabel, label = { stringResource(it.label()) }) { v ->
                    onUpdate { it.copy(zoneLabel = v) }
                }
            }
            Text(
                stringResource(R.string.settings_danger_zones_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section {
            SwitchRow(Icons.Rounded.Mosque, stringResource(R.string.settings_prayer), settings.prayerEnabled) { v ->
                onUpdate { it.copy(prayerEnabled = v) }
            }
            if (settings.prayerEnabled) {
                Text(stringResource(R.string.settings_prayer_method), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(PrayerMethod.entries, settings.prayerMethod, label = { stringResource(it.label()) }) { v ->
                    onUpdate { it.copy(prayerMethod = v) }
                }
                Text(stringResource(R.string.settings_asr), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(AsrMadhab.entries, settings.asrMadhab, label = { stringResource(it.label()) }) { v ->
                    onUpdate { it.copy(asrMadhab = v) }
                }
            }
        }

        Section {
            Label(Icons.Rounded.Route, stringResource(R.string.trips_title))
            TripLogSection(trips, onClearTrips)
        }

        Section {
            Label(Icons.Rounded.LocalGasStation, stringResource(R.string.settings_fuel))
            ChoiceRow(FuelType.entries, settings.fuelType, label = { stringResource(it.label()) }) { v ->
                onUpdate { it.copy(fuelType = v) }
            }
        }

        Section {
            Label(Icons.Rounded.DirectionsCar, stringResource(R.string.settings_vehicle_height))
            val context = LocalContext.current
            ChoiceRow(VEHICLE_HEIGHTS, settings.vehicleHeightM, label = { h ->
                if (h == null) {
                    stringResource(R.string.settings_vehicle_standard)
                } else {
                    stringResource(
                        R.string.settings_vehicle_meters,
                        com.masar.ui.format.Formatters.numbers(context).apply {
                            minimumFractionDigits =
                                1
                        }.format(h),
                    )
                }
            }) { v -> onUpdate { it.copy(vehicleHeightM = v) } }
            Text(
                stringResource(R.string.settings_vehicle_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Label(Icons.Rounded.Eco, stringResource(R.string.settings_critair))
            ChoiceRow(CRIT_AIR_OPTIONS, settings.critAir, label = { c ->
                when (c) {
                    null -> stringResource(R.string.settings_critair_none)
                    com.masar.data.zfe.CritAir.UNCLASSIFIED -> stringResource(R.string.critair_unclassified)
                    else -> c.rank.toString()
                }
            }) { v -> onUpdate { it.copy(critAir = v) } }
            Text(
                stringResource(R.string.settings_critair_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Label(Icons.Rounded.Alarm, stringResource(R.string.settings_departure_alert))
            ChoiceRow(DEPARTURE_TIMES, settings.departureAlertMinutes, label = { m ->
                if (m == null) {
                    stringResource(R.string.settings_departure_off)
                } else {
                    String.format(java.util.Locale.ROOT, "%d:%02d", m / MINUTES_PER_HOUR, m % MINUTES_PER_HOUR)
                }
            }) { v -> onUpdate { it.copy(departureAlertMinutes = v) } }
            Text(
                stringResource(R.string.settings_departure_alert_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwitchRow(
                Icons.Rounded.Vibration,
                stringResource(R.string.settings_haptics),
                settings.hapticsEnabled,
            ) { v ->
                onUpdate { it.copy(hapticsEnabled = v) }
            }
        }

        Section {
            SwitchRow(
                Icons.Rounded.Smartphone,
                stringResource(R.string.settings_keep_screen_on),
                settings.keepScreenOn,
            ) { v ->
                onUpdate { it.copy(keepScreenOn = v) }
            }
            Text(
                stringResource(R.string.settings_keep_screen_on_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section {
            SwitchRow(
                Icons.Rounded.Traffic,
                stringResource(R.string.settings_traffic),
                settings.trafficEnabled,
            ) { v -> onUpdate { it.copy(trafficEnabled = v) } }
            if (settings.trafficEnabled) {
                TrafficKeySection(settings.tomTomKey) { key -> onUpdate { it.copy(tomTomKey = key) } }
            }
        }

        Section {
            Label(Icons.Rounded.CloudDownload, stringResource(R.string.offline_title))
            OfflineDataSection(offlineData, onDownloadPack, onDeletePack, onImportPack)
            OfflineMapsSection(offlineMaps, onDownloadMap, onDeleteMap)
        }

        Section {
            SwitchRow(
                Icons.Rounded.Bluetooth,
                stringResource(R.string.settings_tunnel_beacons),
                settings.tunnelBeaconsEnabled,
            ) { v -> onUpdate { it.copy(tunnelBeaconsEnabled = v) } }
            Text(
                stringResource(R.string.settings_tunnel_beacons_intro) + " " +
                    pluralStringResource(
                        R.plurals.settings_tunnel_beacons_hint,
                        beaconsCount,
                        beaconsCount,
                        confirmedBeacons,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (beaconsCount > 0) {
                OutlinedButton(onClick = onClearBeacons, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.settings_clear_beacons))
                }
            }
        }

        Section {
            SwitchRow(
                Icons.Rounded.Event,
                stringResource(R.string.settings_calendar),
                settings.calendarEnabled,
            ) { enabled ->
                if (enabled) onEnableCalendar() else onUpdate { it.copy(calendarEnabled = false) }
            }
            SwitchRow(
                Icons.Rounded.ContentPaste,
                stringResource(R.string.settings_clipboard),
                settings.clipboardEnabled,
            ) { v ->
                onUpdate { it.copy(clipboardEnabled = v) }
            }
        }

        Section {
            Label(Icons.Rounded.Lock, stringResource(R.string.settings_my_data))
            OutlinedButton(onClick = onClearNotes, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_clear_notes, notesCount))
            }
            Text(
                stringResource(R.string.settings_backup_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_backup_save))
            }
            OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_backup_restore))
            }
            backupMessage?.let { ok ->
                Text(
                    stringResource(if (ok) R.string.settings_backup_restored else R.string.settings_backup_invalid),
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OutlinedButton(
                onClick = {
                    if (confirmClearAll) {
                        onClearAll()
                        confirmClearAll = false
                    } else {
                        confirmClearAll = true
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(
                        if (confirmClearAll) R.string.settings_clear_all_confirm else R.string.settings_clear_all,
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Section {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(Icons.Rounded.BugReport, stringResource(R.string.settings_crash_log), Modifier.weight(1f))
                TextButton(onClick = { showCrashLog = !showCrashLog }) { Text(if (showCrashLog) "▲" else "▼") }
            }
            if (showCrashLog) {
                val log = crashLog().ifEmpty { stringResource(R.string.settings_crash_log_empty) }
                Text(log, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { onShareCrashLog(log) }) { Text(stringResource(R.string.share)) }
            }
            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.settings_about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Label(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        IconBadge(icon, size = 40.dp)
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Toute la ligne est l'interrupteur : plus facile à toucher, et TalkBack lit « Vibrations, activé ».
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Label(icon, label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceRow(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

private fun PrayerMethod.label(): Int = when (this) {
    PrayerMethod.AUTO -> R.string.prayer_method_auto
    PrayerMethod.UOIF -> R.string.prayer_method_uoif
    PrayerMethod.TUNISIA -> R.string.prayer_method_tunisia
    PrayerMethod.MWL -> R.string.prayer_method_mwl
}

private fun SpeedDisplay.label(): Int = when (this) {
    SpeedDisplay.ALWAYS -> R.string.speed_display_always
    SpeedDisplay.SMART -> R.string.speed_display_smart
    SpeedDisplay.NEVER -> R.string.speed_display_never
}

private fun ZoneLabel.label(): Int = when (this) {
    ZoneLabel.RADAR -> R.string.zone_label_radar
    ZoneLabel.DANGER -> R.string.zone_label_danger
}

private fun NightMode.label(): Int = when (this) {
    NightMode.AUTO -> R.string.night_mode_auto
    NightMode.DAY -> R.string.night_mode_day
    NightMode.NIGHT -> R.string.night_mode_night
}

private fun AsrMadhab.label(): Int = when (this) {
    AsrMadhab.STANDARD -> R.string.asr_standard
    AsrMadhab.HANAFI -> R.string.asr_hanafi
}

/** Hauteurs proposées : voiture ordinaire, puis utilitaires et camping-cars. */
private val VEHICLE_HEIGHTS = listOf(null, 2.0, 2.2, 2.5, 3.0)
private val CRIT_AIR_OPTIONS: List<com.masar.data.zfe.CritAir?> = listOf(null) + com.masar.data.zfe.CritAir.entries
private const val MINUTES_PER_HOUR = 60

/** Heures de départ proposées pour l'alerte (6 h 30 à 9 h), en minutes depuis minuit. */
private val DEPARTURE_TIMES: List<Int?> = listOf(null, 390, 420, 450, 480, 510, 540)
