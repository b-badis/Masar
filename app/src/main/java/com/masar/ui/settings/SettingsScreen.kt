package com.masar.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.masar.BuildConfig
import com.masar.R
import com.masar.data.prayer.AsrMadhab
import com.masar.data.prayer.PrayerMethod
import com.masar.data.prefs.AppSettings

/** Réglages sur un seul écran, sans sous-menus (FEATURES J1, J3). */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    voiceEnabled: Boolean,
    notesCount: Int,
    crashLog: () -> String,
    onToggleVoice: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onEnableCalendar: () -> Unit,
    onClearNotes: () -> Unit,
    onExport: () -> Unit,
    onClearAll: () -> Unit,
    onShareCrashLog: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        SwitchRow(stringResource(R.string.settings_voice), voiceEnabled, onCheckedChange = { onToggleVoice() })

        Text(stringResource(R.string.settings_speed_tolerance), color = MaterialTheme.colorScheme.onBackground)
        ChoiceRow(listOf(0, 5, 10), settings.speedToleranceKmh, label = { "+$it km/h" }) { v ->
            onUpdate { it.copy(speedToleranceKmh = v) }
        }
        HorizontalDivider()

        SwitchRow(stringResource(R.string.settings_prayer), settings.prayerEnabled) { v ->
            onUpdate { it.copy(prayerEnabled = v) }
        }
        if (settings.prayerEnabled) {
            Text(stringResource(R.string.settings_prayer_method), color = MaterialTheme.colorScheme.onBackground)
            ChoiceRow(PrayerMethod.entries, settings.prayerMethod, label = { stringResource(it.label()) }) { v ->
                onUpdate { it.copy(prayerMethod = v) }
            }
            Text(stringResource(R.string.settings_asr), color = MaterialTheme.colorScheme.onBackground)
            ChoiceRow(AsrMadhab.entries, settings.asrMadhab, label = { stringResource(it.label()) }) { v ->
                onUpdate { it.copy(asrMadhab = v) }
            }
        }
        HorizontalDivider()

        SwitchRow(stringResource(R.string.settings_calendar), settings.calendarEnabled) { enabled ->
            if (enabled) onEnableCalendar() else onUpdate { it.copy(calendarEnabled = false) }
        }
        SwitchRow(stringResource(R.string.settings_clipboard), settings.clipboardEnabled) { v ->
            onUpdate { it.copy(clipboardEnabled = v) }
        }
        HorizontalDivider()

        Text(stringResource(R.string.settings_my_data), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onClearNotes, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.settings_clear_notes, notesCount))
        }
        OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.settings_export))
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
        HorizontalDivider()

        TextButton(onClick = { showCrashLog = !showCrashLog }) { Text(stringResource(R.string.settings_crash_log)) }
        if (showCrashLog) {
            val log = crashLog().ifEmpty { stringResource(R.string.settings_crash_log_empty) }
            Text(log, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { onShareCrashLog(log) }) { Text(stringResource(R.string.share)) }
        }
        Text(
            stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            stringResource(R.string.settings_about),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Text(label, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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

private fun AsrMadhab.label(): Int = when (this) {
    AsrMadhab.STANDARD -> R.string.asr_standard
    AsrMadhab.HANAFI -> R.string.asr_hanafi
}
