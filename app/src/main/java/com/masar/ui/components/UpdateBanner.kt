package com.masar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.ui.app.UpdateState

/** « Nouvelle version disponible » sur l'accueil : mettre à jour en un toucher, ou plus tard. */
@Composable
fun UpdateBanner(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val size = android.text.format.Formatter.formatShortFileSize(context, state.update.bytes)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(Icons.Rounded.SystemUpdate, size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.update_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (state) {
                            is UpdateState.Failed -> stringResource(R.string.update_failed)
                            is UpdateState.Ready -> stringResource(R.string.update_ready, state.update.label)
                            else -> stringResource(R.string.update_detail, state.update.label, size)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.update_later))
                }
                if (state is UpdateState.Downloading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
                        Text(
                            stringResource(
                                R.string.update_downloading_percent,
                                (state.progress * PERCENT).toInt(),
                            ),
                        )
                    }
                } else {
                    Button(onClick = onUpdate, modifier = Modifier.heightIn(min = 48.dp)) {
                        val ready = state is UpdateState.Ready
                        val label = if (ready) R.string.update_install_now else R.string.update_install
                        Text(stringResource(label))
                    }
                }
            }
        }
    }
}

private const val PERCENT = 100
