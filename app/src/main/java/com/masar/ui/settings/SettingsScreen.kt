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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    onEnableWakeWord: () -> Unit = {},
    language: AppLanguage = AppLocale.current,
    onLanguage: (AppLanguage) -> Unit = {},
    onDownloadPackGroup: (String) -> Unit = {},
    onDeletePackGroup: (String) -> Unit = {},
    onMapError: (String) -> Unit = {},
    onShareTrace: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    /** Mise à jour trouvée : proposée ici même, sous le bouton de vérification. */
    update: com.masar.ui.app.UpdateState? = null,
    onInstallUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    /** Outils de test : scénario simulé au prochain guidage et bilans des derniers trajets. */
    testTools: TestTools = TestTools(),
) {
    var showCrashLog by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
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

        // Recherche dans les réglages : n'affiche que les groupes qui correspondent, dépliés.
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text(stringResource(R.string.settings_search)) },
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Group(
            title = stringResource(R.string.settings_group_vehicle),
            icon = Icons.Rounded.DirectionsCar,
            keywords = listOf(
                stringResource(R.string.settings_vehicle_type),
                stringResource(R.string.settings_fuel),
                stringResource(R.string.settings_consumption),
                stringResource(R.string.settings_autonomy),
                stringResource(R.string.settings_vehicle_height),
                stringResource(R.string.settings_critair),
            ),
            query = query,
            expandedByDefault = true,
        ) {
            Section {
                Label(Icons.Rounded.DirectionsCar, stringResource(R.string.settings_vehicle_type))
                ChoiceRow(com.masar.data.cost.VehicleType.entries, settings.vehicleType, label = {
                    stringResource(it.label())
                }) { v ->
                    onUpdate { it.copy(vehicleType = v, consumption = null, fuelType = v.fuel ?: it.fuelType) }
                }
                ConsumptionRow(settings) { value -> onUpdate { it.copy(consumption = value) } }
                Label(Icons.Rounded.LocalGasStation, stringResource(R.string.settings_autonomy))
                ChoiceRow(AUTONOMY_KM, settings.autonomyKm, label = { km ->
                    if (km ==
                        null
                    ) {
                        stringResource(R.string.settings_autonomy_unknown)
                    } else {
                        stringResource(R.string.settings_km, km)
                    }
                }) { v -> onUpdate { it.copy(autonomyKm = v) } }
                Text(
                    stringResource(R.string.settings_autonomy_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            }
        }

        Group(
            title = stringResource(R.string.settings_group_guidance),
            icon = Icons.Rounded.Navigation,
            keywords = listOf(
                stringResource(R.string.settings_voice_level),
                stringResource(R.string.settings_voice_important),
                stringResource(
                    R.string.settings_voice,
                ),
                stringResource(
                    R.string.settings_voice_rate,
                ),
                stringResource(
                    R.string.settings_speed_tolerance,
                ),
                stringResource(
                    R.string.settings_night_mode,
                ),
                stringResource(
                    R.string.settings_haptics,
                ),
                stringResource(
                    R.string.settings_departure_alert,
                ),
                stringResource(
                    R.string.settings_traffic,
                ),
                stringResource(
                    R.string.settings_keep_screen_on,
                ),
                stringResource(
                    R.string.settings_tunnel_beacons,
                ),
                stringResource(R.string.settings_left_handed), stringResource(R.string.settings_simple_mode),
            ),
            query = query,
            expandedByDefault = false,
        ) {
            Section {
                SwitchRow(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.settings_voice), voiceEnabled) {
                    onToggleVoice()
                }
                if (voiceEnabled) {
                    Label(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.settings_voice_level))
                    ChoiceRow(listOf(false, true), settings.voiceImportantOnly, label = { important ->
                        stringResource(
                            if (important) R.string.settings_voice_important else R.string.settings_voice_all,
                        )
                    }) { v -> onUpdate { it.copy(voiceImportantOnly = v) } }
                    Text(
                        stringResource(
                            if (settings.voiceImportantOnly) {
                                R.string.settings_voice_important_hint
                            } else {
                                R.string.settings_voice_all_hint
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                Text(
                    stringResource(R.string.settings_danger_zones_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section {
                Label(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.settings_voice_rate))
                ChoiceRow(VOICE_RATES, settings.voiceRate, label = { rate ->
                    stringResource(
                        when {
                            rate < 1f -> R.string.settings_voice_slow
                            rate > 1f -> R.string.settings_voice_fast
                            else -> R.string.settings_voice_normal
                        },
                    )
                }) { v -> onUpdate { it.copy(voiceRate = v) } }
                Text(stringResource(R.string.settings_voice_volume), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(VOICE_BOOSTS, settings.voiceBoostMb, label = { boost ->
                    stringResource(
                        when {
                            boost <= 0 -> R.string.settings_voice_normal
                            boost < MAX_BOOST_MB -> R.string.settings_voice_loud
                            else -> R.string.settings_voice_louder
                        },
                    )
                }) { v -> onUpdate { it.copy(voiceBoostMb = v) } }
                // Masar prioritaire sur la musique : elle baisse pendant l'annonce, ou se met en pause.
                SwitchRow(
                    Icons.Rounded.MusicOff,
                    stringResource(R.string.settings_pause_music),
                    settings.pauseMusicForVoice,
                ) { v -> onUpdate { it.copy(pauseMusicForVoice = v) } }
                Text(
                    stringResource(R.string.settings_pause_music_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // « OK Masar » : demande l'accès au micro à l'activation.
                SwitchRow(
                    Icons.Rounded.RecordVoiceOver,
                    stringResource(R.string.settings_wake_word),
                    settings.wakeWordEnabled,
                ) { enabled ->
                    if (enabled) onEnableWakeWord() else onUpdate { it.copy(wakeWordEnabled = false) }
                }
                Text(
                    stringResource(R.string.settings_wake_word_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (settings.wakeWordEnabled) {
                    SwitchRow(
                        Icons.Rounded.Hearing,
                        stringResource(R.string.settings_wake_word_sensitive),
                        settings.wakeWordSensitive,
                    ) { v -> onUpdate { it.copy(wakeWordSensitive = v) } }
                    Text(
                        stringResource(R.string.settings_wake_word_sensitive_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                VoicePicker(settings.voiceName) { name -> onUpdate { it.copy(voiceName = name) } }
                SwitchRow(
                    Icons.Rounded.PanTool,
                    stringResource(R.string.settings_left_handed),
                    settings.leftHanded,
                ) { v ->
                    onUpdate { it.copy(leftHanded = v) }
                }
                SwitchRow(
                    Icons.Rounded.Navigation,
                    stringResource(R.string.settings_simple_mode),
                    settings.simpleMode,
                ) { v ->
                    onUpdate { it.copy(simpleMode = v) }
                }
                Text(
                    stringResource(R.string.settings_simple_mode_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section {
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
                BatteryRestrictionRow()
            }

            Section {
                SwitchRow(
                    Icons.Rounded.Traffic,
                    stringResource(R.string.settings_traffic),
                    settings.trafficEnabled,
                ) { v -> onUpdate { it.copy(trafficEnabled = v) } }
                if (settings.trafficEnabled) {
                    TrafficKeySection(settings.tomTomKey) { key -> onUpdate { it.copy(tomTomKey = key) } }
                    if (settings.tomTomKey.isNotBlank()) {
                        SwitchRow(
                            Icons.Rounded.Traffic,
                            stringResource(R.string.settings_tomtom_routing),
                            settings.tomTomRouting,
                        ) { v -> onUpdate { it.copy(tomTomRouting = v) } }
                        Text(
                            stringResource(R.string.settings_tomtom_routing_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
        }

        Group(
            title = stringResource(R.string.settings_group_display),
            icon = Icons.Rounded.Language,
            keywords = listOf(
                stringResource(R.string.settings_language),
                stringResource(R.string.settings_prayer),
                stringResource(R.string.settings_calendar),
                stringResource(R.string.settings_clipboard),
            ),
            query = query,
            expandedByDefault = false,
        ) {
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
                SwitchRow(Icons.Rounded.Mosque, stringResource(R.string.settings_prayer), settings.prayerEnabled) { v ->
                    onUpdate { it.copy(prayerEnabled = v) }
                }
                if (settings.prayerEnabled) {
                    Text(stringResource(R.string.settings_prayer_method), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(PrayerMethod.entries, settings.prayerMethod, label = {
                        stringResource(it.label())
                    }) { v ->
                        onUpdate { it.copy(prayerMethod = v) }
                    }
                    Text(stringResource(R.string.settings_asr), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(AsrMadhab.entries, settings.asrMadhab, label = { stringResource(it.label()) }) { v ->
                        onUpdate { it.copy(asrMadhab = v) }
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
        }

        FeaturesGroup(settings, query, onUpdate, onMapError, onShareTrace)

        Group(
            title = stringResource(R.string.settings_group_data),
            icon = Icons.Rounded.Lock,
            keywords = listOf(
                stringResource(R.string.update_check),
                stringResource(R.string.trips_title),
                stringResource(R.string.offline_title),
                stringResource(R.string.settings_my_data),
                stringResource(R.string.settings_crash_log),
                stringResource(R.string.settings_sources),
            ),
            query = query,
            expandedByDefault = false,
        ) {
            Section {
                Label(Icons.Rounded.Route, stringResource(R.string.trips_title))
                TripLogSection(trips, onClearTrips)
            }

            Section {
                Label(Icons.Rounded.CloudDownload, stringResource(R.string.offline_title))
                OfflineDataSection(
                    offlineData,
                    onDownloadPack,
                    onDeletePack,
                    onImportPack,
                    onDownloadPackGroup,
                    onDeletePackGroup,
                )
                OfflineMapsSection(offlineMaps, onDownloadMap, onDeleteMap)
            }

            Section {
                Label(Icons.Rounded.Info, stringResource(R.string.settings_sources))
                Text(
                    stringResource(R.string.settings_sources_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

            TestToolsSection(testTools, onShare = onShareCrashLog)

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
                if (update == null) {
                    OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.update_check))
                    }
                } else {
                    com.masar.ui.components.UpdateBanner(update, onUpdate = onInstallUpdate, onLater = onDismissUpdate)
                }
                Text(
                    stringResource(R.string.settings_about),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Groupe de réglages repliable ; déplié d'office quand la recherche le trouve. */
@Composable
internal fun Group(
    title: String,
    icon: ImageVector,
    keywords: List<String>,
    query: String,
    expandedByDefault: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val q = query.trim()
    if (q.isNotEmpty() && (keywords + title).none { it.contains(q, ignoreCase = true) }) return
    var open by rememberSaveable(title) { mutableStateOf(expandedByDefault) }
    val shown = open || q.isNotEmpty()
    Surface(
        onClick = { open = !open },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (shown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
    if (shown) Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

/** Consommation : − / + par pas de 0,5 (valeur du type de voiture tant qu'elle n'est pas modifiée). */
@Composable
private fun ConsumptionRow(settings: AppSettings, onChange: (Double?) -> Unit) {
    val context = LocalContext.current
    val electric = settings.vehicleType.energy == com.masar.data.cost.Energy.ELECTRIC
    val value = settings.effectiveConsumption
    val text = com.masar.ui.format.Formatters.numbers(context).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(value)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(Icons.Rounded.Speed, stringResource(R.string.settings_consumption), Modifier.weight(1f))
        androidx.compose.material3.IconButton(onClick = {
            onChange((value - CONSUMPTION_STEP).coerceAtLeast(MIN_CONSUMPTION))
        }) {
            Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.settings_consumption_less))
        }
        Text(
            stringResource(if (electric) R.string.settings_kwh_100 else R.string.settings_l_100, text),
            style = MaterialTheme.typography.titleMedium,
        )
        androidx.compose.material3.IconButton(onClick = {
            onChange((value + CONSUMPTION_STEP).coerceAtMost(MAX_CONSUMPTION))
        }) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.settings_consumption_more))
        }
    }
}

@Composable
internal fun Section(content: @Composable ColumnScope.() -> Unit) {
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
internal fun Label(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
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
internal fun SwitchRow(icon: ImageVector, label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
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
internal fun <T> ChoiceRow(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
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
private val AUTONOMY_KM: List<Int?> = listOf(null, 300, 400, 500, 600, 800, 1000)
private val VOICE_RATES = listOf(0.8f, 1f, 1.25f)
private const val MAX_BOOST_MB = 1200
private val VOICE_BOOSTS = listOf(0, 600, MAX_BOOST_MB)
private const val CONSUMPTION_STEP = 0.5
private const val MIN_CONSUMPTION = 2.0
private const val MAX_CONSUMPTION = 30.0

@Composable
private fun com.masar.data.cost.VehicleType.label(): Int = when (this) {
    com.masar.data.cost.VehicleType.CITY_PETROL -> R.string.vehicle_city_petrol
    com.masar.data.cost.VehicleType.SEDAN_PETROL -> R.string.vehicle_sedan_petrol
    com.masar.data.cost.VehicleType.SEDAN_DIESEL -> R.string.vehicle_sedan_diesel
    com.masar.data.cost.VehicleType.SUV_PETROL -> R.string.vehicle_suv_petrol
    com.masar.data.cost.VehicleType.SUV_DIESEL -> R.string.vehicle_suv_diesel
    com.masar.data.cost.VehicleType.VAN_DIESEL -> R.string.vehicle_van_diesel
    com.masar.data.cost.VehicleType.LPG -> R.string.vehicle_lpg
    com.masar.data.cost.VehicleType.HYBRID -> R.string.vehicle_hybrid
    com.masar.data.cost.VehicleType.ELECTRIC -> R.string.vehicle_electric
}
private val CRIT_AIR_OPTIONS: List<com.masar.data.zfe.CritAir?> = listOf(null) + com.masar.data.zfe.CritAir.entries
private const val MINUTES_PER_HOUR = 60

/** Heures de départ proposées pour l'alerte (6 h 30 à 9 h), en minutes depuis minuit. */
private val DEPARTURE_TIMES: List<Int?> = listOf(null, 390, 420, 450, 480, 510, 540)

/** Batterie « optimisée » sur un téléphone qui ferme les applis : rappel, et accès direct au bon réglage. */
@Composable
private fun BatteryRestrictionRow() {
    val context = LocalContext.current
    var restricted by androidx.compose.runtime.remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        restricted = com.masar.core.power.BackgroundRestrictions.isRestricted(context)
    }
    if (!restricted) return
    androidx.compose.material3.TextButton(
        onClick = { com.masar.core.power.BackgroundRestrictions.openSettings(context) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text(
            stringResource(R.string.settings_battery_restricted),
            modifier = Modifier.padding(start = 8.dp).weight(1f),
            color = MaterialTheme.colorScheme.error,
        )
    }
}
