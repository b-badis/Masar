@file:Suppress("MatchingDeclarationName") // L'état des outils accompagne leur section.

package com.masar.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.navigation.SimulationScenario
import com.masar.navigation.TripQualityReport
import com.masar.ui.format.Formatters
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** État et actions des outils de test, regroupés pour l'écran des réglages. */
class TestTools(
    val simulation: SimulationScenario? = null,
    val onSimulation: (SimulationScenario?) -> Unit = {},
    val reports: List<TripQualityReport> = emptyList(),
    val onClearReports: () -> Unit = {},
    /** Trajets enregistrés sur le téléphone (chargés à l'ouverture de la section). */
    val traces: List<com.masar.ui.app.TraceSummary> = emptyList(),
    val onLoadTraces: () -> Unit = {},
    /** Rejouer un trajet (nom du fichier, vitesse ×1 ou ×4). */
    val onReplay: (String, Int) -> Unit = { _, _ -> },
)

/** Outils de test : trajet simulé ou rejoué sans conduire, et bilans locaux des derniers trajets. */
@Composable
internal fun TestToolsSection(tools: TestTools, onShare: (String) -> Unit) {
    val simulation = tools.simulation
    val onSimulation = tools.onSimulation
    val reports = tools.reports
    val onClear = tools.onClearReports
    var expanded by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(expanded) { if (expanded) tools.onLoadTraces() }
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(Icons.Rounded.Science, stringResource(R.string.settings_test_tools), Modifier.weight(1f))
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "▲" else "▼") }
        }
        if (!expanded) return@Section
        Text(stringResource(R.string.simulation_title), style = MaterialTheme.typography.titleSmall)
        ChoiceRow(
            options = listOf(null) + SimulationScenario.entries,
            selected = simulation,
            label = { stringResource(it.labelRes()) },
            onSelect = onSimulation,
        )
        Hint(stringResource(R.string.simulation_hint))
        ReplayList(tools.traces, tools.onReplay)
        Text(stringResource(R.string.quality_title), style = MaterialTheme.typography.titleSmall)
        Hint(stringResource(R.string.quality_hint))
        if (reports.isEmpty()) {
            Hint(stringResource(R.string.quality_empty))
            return@Section
        }
        val lines = reports.map { qualityLine(it) }
        lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(
            onClick = { onShare(lines.joinToString("\n\n")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.share)) }
        TextButton(onClick = onClear) {
            Text(stringResource(R.string.quality_clear), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Trajets enregistrés (Réglages › Enregistrer les positions GPS) à rejouer en vrai guidage. */
@Composable
private fun ReplayList(traces: List<com.masar.ui.app.TraceSummary>, onReplay: (String, Int) -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.replay_title), style = MaterialTheme.typography.titleSmall)
    Hint(stringResource(if (traces.isEmpty()) R.string.replay_empty else R.string.replay_hint))
    traces.forEach { trace ->
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(trace.endedEpochMs))
        val label = stringResource(
            R.string.replay_line,
            date,
            trace.seconds / SECONDS_PER_MINUTE,
            Formatters.distance(context, trace.meters),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { onReplay(trace.name, 1) }) { Text("×1") }
            TextButton(onClick = { onReplay(trace.name, FAST_REPLAY) }) { Text("×$FAST_REPLAY") }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun SimulationScenario?.labelRes(): Int = when (this) {
    null -> R.string.simulation_off
    SimulationScenario.NORMAL -> R.string.simulation_normal
    SimulationScenario.TUNNEL -> R.string.simulation_tunnel
    SimulationScenario.MISSED_EXIT -> R.string.simulation_missed_exit
    SimulationScenario.TRAFFIC_JAM -> R.string.simulation_traffic_jam
}

@Composable
private fun qualityLine(report: TripQualityReport): String {
    val context = LocalContext.current
    val unknown = stringResource(R.string.quality_unknown)
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(report.endedEpochMs))
    val title = if (report.simulated) "$date ${stringResource(R.string.quality_simulated)}" else date
    return stringResource(
        R.string.quality_line,
        title,
        report.durationSeconds / SECONDS_PER_MINUTE,
        Formatters.distance(context, report.distanceMeters.toDouble()),
        report.meanAccuracyMeters,
        report.signalLosses,
        report.longestLossSeconds,
        report.estimatedSeconds,
        report.reroutes,
        report.gyroPercent,
        report.carSpeedPercent,
        report.jankPercent?.let { String.format(Locale.getDefault(), "%.1f %%", it) } ?: unknown,
        report.batteryPerHour?.let { String.format(Locale.getDefault(), "%.1f %%/h", it) } ?: unknown,
    )
}

private const val SECONDS_PER_MINUTE = 60
private const val FAST_REPLAY = 4
