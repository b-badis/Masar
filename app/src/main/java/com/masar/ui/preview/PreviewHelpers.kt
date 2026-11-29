package com.masar.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AddLocation
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.data.offline.RouteDownload
import com.masar.data.search.Place
import com.masar.data.weather.RouteWeather
import com.masar.data.weather.Sky
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Options de l'aperçu réglables dans « Options affichées » et actions associées. */
data class PreviewHelpers(
    /** Voiture électrique : bornes de recharge à la place des stations-service. */
    val electric: Boolean = false,
    val showCo2: Boolean = true,
    val showStops: Boolean = true,
    val canOptimize: Boolean = false,
    val onAddStop: () -> Unit = {},
    val onOptimize: () -> Unit = {},
    val onDownload: () -> Unit = {},
)

internal val LocalPreviewHelpers = staticCompositionLocalOf { PreviewHelpers() }

/** Étapes du trajet : retirer, ajouter, remettre dans le meilleur ordre. */
@Composable
internal fun StopsBlock(stops: List<Place>, onRemove: (Int) -> Unit) {
    val helpers = LocalPreviewHelpers.current
    if (!helpers.showStops && stops.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (stops.isNotEmpty()) {
            Text(
                stringResource(R.string.stops_title),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        stops.forEachIndexed { index, stop ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(28.dp),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(
                            (index + 1).toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Text(
                    stop.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRemove(index) }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.stop_remove_named, stop.name),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (helpers.showStops && stops.size < com.masar.navigation.NavigationEngine.MAX_STOPS) {
                TextButton(
                    onClick = helpers.onAddStop,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.AddLocation, contentDescription = null)
                    Text(stringResource(R.string.stop_add), modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (helpers.canOptimize) {
                TextButton(onClick = helpers.onOptimize, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.stops_optimize))
                }
            }
        }
    }
}

/** « Pluie vers 14:00 · 12 °C à l'arrivée » : prévision au moment où j'y passerai. */
@Composable
internal fun WeatherLine(weather: RouteWeather) {
    val arrival = weather.arrival ?: return
    val worst = weather.worst
    val format = DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
    fun hour(epoch: Long) = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()).format(format)
    val shown = worst ?: arrival
    val text = if (worst != null) {
        stringResource(R.string.weather_on_route, skyLabel(worst.sky), hour(worst.epochSeconds))
    } else {
        stringResource(R.string.weather_arrival, skyLabel(arrival.sky))
    }
    // Ligne secondaire : température à l'arrivée et source (attribution CC BY).
    val detail = listOfNotNull(
        arrival.temperatureC?.let { stringResource(R.string.weather_arrival_temperature, it.roundToInt()) },
        stringResource(R.string.weather_source),
    ).joinToString(" · ")
    val warning = worst != null
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (warning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            val tint = if (warning) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Icon(skyIcon(shown.sky), contentDescription = null, tint = tint)
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge, color = tint)
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                )
            }
        }
    }
}

@Composable
private fun skyLabel(sky: Sky): String = stringResource(
    when (sky) {
        Sky.CLEAR -> R.string.sky_clear
        Sky.CLOUDY -> R.string.sky_cloudy
        Sky.DRIZZLE -> R.string.sky_drizzle
        Sky.RAIN -> R.string.sky_rain
        Sky.FOG -> R.string.sky_fog
        Sky.SNOW -> R.string.sky_snow
        Sky.ICE -> R.string.sky_ice
        Sky.STORM -> R.string.sky_storm
    },
)

private fun skyIcon(sky: Sky): ImageVector = when (sky) {
    Sky.CLEAR -> Icons.Rounded.WbSunny
    Sky.CLOUDY, Sky.FOG -> Icons.Rounded.Cloud
    Sky.DRIZZLE, Sky.RAIN -> Icons.Rounded.Umbrella
    Sky.SNOW, Sky.ICE -> Icons.Rounded.AcUnit
    Sky.STORM -> Icons.Rounded.Thunderstorm
}

/** « Hors ligne pour ce trajet : 3 régions, 120 Mo » : cartes et lieux des régions traversées. */
@Composable
internal fun RouteDownloadLine(download: RouteDownload) {
    val context = LocalContext.current
    val helpers = LocalPreviewHelpers.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.route_download_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    androidx.compose.ui.res.pluralStringResource(
                        R.plurals.route_download_text,
                        download.regions,
                        download.regions,
                        android.text.format.Formatter.formatShortFileSize(context, download.bytes),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = helpers.onDownload, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.route_download_action))
            }
        }
    }
}

/** « · 12 kg CO₂ » après le coût d'un itinéraire. */
@Composable
internal fun co2Suffix(cost: com.masar.data.cost.TripCost?): String {
    if (cost == null || !LocalPreviewHelpers.current.showCo2 || cost.co2Kg <= 0.0) return ""
    return " · " + stringResource(R.string.co2_kg, co2Text(cost.co2Kg))
}

/** Une décimale sous 10 kg, sinon arrondi. */
fun co2Text(kg: Double): String = if (kg < CO2_DECIMAL_LIMIT) {
    String.format(java.util.Locale.getDefault(), "%.1f", kg)
} else {
    kg.roundToInt().toString()
}

private const val CO2_DECIMAL_LIMIT = 10.0
