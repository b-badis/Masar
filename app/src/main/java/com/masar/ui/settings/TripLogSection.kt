package com.masar.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.trips.TripRecord
import com.masar.data.trips.monthSummary
import com.masar.ui.format.Formatters
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Carnet de trajets (FEATURES N3) : totaux du mois et derniers trajets. */
@Composable
fun TripLogSection(trips: List<TripRecord>, onClear: () -> Unit) {
    val context = LocalContext.current
    val month = YearMonth.now()
    val summary = trips.monthSummary(month)
    Text(
        if (summary.trips == 0) {
            stringResource(R.string.trips_none)
        } else {
            pluralStringResource(
                R.plurals.trips_month,
                summary.trips,
                summary.trips,
                Formatters.distance(context, summary.distanceMeters),
                Formatters.duration(context, summary.durationSeconds.toDouble()),
            )
        },
        style = MaterialTheme.typography.bodyMedium,
    )
    if (summary.costs.isNotEmpty()) {
        Text(
            stringResource(
                R.string.trips_month_cost,
                summary.costs.entries.joinToString(" + ") { (currency, amount) ->
                    Formatters.money(context, amount, currency)
                },
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    val format = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        trips.takeLast(RECENT).reversed().forEach { trip ->
            Text(
                listOf(
                    trip.start.atZone(ZoneId.systemDefault()).format(format),
                    trip.destination,
                    Formatters.distance(context, trip.distanceMeters),
                    Formatters.duration(context, trip.durationSeconds.toDouble()),
                    trip.cost?.let { c -> trip.currency?.let { "≈ " + Formatters.money(context, c, it) } }.orEmpty(),
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (trips.isNotEmpty()) TextButton(onClick = onClear) { Text(stringResource(R.string.trips_clear)) }
}

private const val RECENT = 5
