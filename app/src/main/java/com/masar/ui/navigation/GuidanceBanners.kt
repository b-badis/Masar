package com.masar.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.navigation.JamStatus
import com.masar.ui.format.Formatters
import com.masar.ui.theme.GuidanceColors

private const val SECONDS_PER_MINUTE = 60.0

/**
 * Mode bouchon : je roule au pas dans un bouchon signalé. Longueur restante, retard annoncé et, si un autre
 * itinéraire fait vraiment gagner du temps, le bouton pour le voir.
 */
@Composable
fun JamBanner(jam: JamStatus, gainMinutes: Int?, onOtherRoutes: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val details = listOfNotNull(
        stringResource(R.string.jam_left, Formatters.distance(context, jam.remainingMeters)),
        jam.delaySeconds?.takeIf { it >= SECONDS_PER_MINUTE }?.let {
            stringResource(R.string.incident_delay, Formatters.duration(context, it.toDouble()))
        },
    ).joinToString(" · ")
    Surface(
        color = GuidanceColors.Alert,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Traffic, contentDescription = null, tint = Color.White)
                Column {
                    Text(
                        stringResource(R.string.jam_title),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(details, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            }
            gainMinutes?.let { minutes ->
                Button(
                    onClick = onOtherRoutes,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = GuidanceColors.Alert,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.AltRoute, contentDescription = null)
                    Text(
                        stringResource(
                            R.string.jam_gain,
                            Formatters.duration(context, minutes * SECONDS_PER_MINUTE),
                        ),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

/** Volume du téléphone trop bas au départ : on le dit, avec un bouton pour le monter. */
@Composable
fun LowVolumeBanner(onRaise: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null)
            Text(
                stringResource(R.string.volume_low),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            Button(onClick = onRaise, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.volume_raise))
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
        }
    }
}
