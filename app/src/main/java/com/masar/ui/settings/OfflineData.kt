@file:Suppress("MatchingDeclarationName")

package com.masar.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masar.R
import com.masar.core.common.AppError
import com.masar.data.offline.PackInfo
import com.masar.ui.components.errorMessage

/** État des données hors ligne pour la section des réglages. */
data class OfflineDataState(
    val catalog: List<PackInfo> = emptyList(),
    val installed: List<PackInfo> = emptyList(),
    val downloading: String? = null,
    val error: AppError? = null,
)

/** Packs de lieux par région : télécharger, mettre à jour, supprimer (FEATURES L1). */
@Composable
fun OfflineDataSection(
    state: OfflineDataState,
    onDownload: (PackInfo) -> Unit,
    onDelete: (String) -> Unit,
    onImport: () -> Unit,
) {
    Text(
        stringResource(R.string.offline_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val regions = (state.catalog + state.installed).distinctBy { it.region }
    if (regions.isEmpty() && state.error == null && state.downloading == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.offline_loading), style = MaterialTheme.typography.bodyMedium)
        }
    }
    regions.forEach { pack ->
        val installed = state.installed.firstOrNull { it.region == pack.region }
        val available = state.catalog.firstOrNull { it.region == pack.region }
        val updateAvailable = installed != null && available != null && available.generated > installed.generated
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(pack.label, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    if (installed != null) R.string.offline_installed else R.string.offline_available,
                    megabytes((installed ?: pack).bytes),
                    (installed ?: pack).generated.take(DATE_LENGTH),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.downloading == pack.region -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.offline_downloading), modifier = Modifier.heightIn(min = 40.dp))
                    }
                    available != null && (installed == null || updateAvailable) -> Button(onClick = {
                        onDownload(available)
                    }) {
                        Text(
                            stringResource(
                                if (installed ==
                                    null
                                ) {
                                    R.string.offline_download
                                } else {
                                    R.string.offline_update
                                },
                            ),
                        )
                    }
                }
                if (installed != null && state.downloading != pack.region) {
                    OutlinedButton(onClick = { onDelete(pack.region) }) { Text(stringResource(R.string.remove)) }
                }
            }
        }
    }
    state.error?.let {
        Text(errorMessage(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
    }
    Text(
        stringResource(R.string.offline_import_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onImport) { Text(stringResource(R.string.offline_import)) }
}

private const val BYTES_PER_MB = 1_048_576.0
private const val DATE_LENGTH = 10

private fun megabytes(bytes: Long): String = "%.1f".format(bytes / BYTES_PER_MB)

/** Cartes hors ligne (fond de carte) : par région, téléchargées à part car plus lourdes (~100 Mo). */
data class OfflineMapsState(
    val catalog: List<com.masar.data.offline.MapInfo> = emptyList(),
    val installed: List<com.masar.data.offline.MapInfo> = emptyList(),
    val downloading: String? = null,
)

@Composable
fun OfflineMapsSection(
    state: OfflineMapsState,
    onDownload: (com.masar.data.offline.MapInfo) -> Unit,
    onDelete: (String) -> Unit,
) {
    Text(stringResource(R.string.offline_maps_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.offline_maps_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val maps = (state.catalog + state.installed).distinctBy { it.region }
    if (maps.isEmpty()) {
        Text(stringResource(R.string.offline_maps_none), style = MaterialTheme.typography.bodySmall)
    }
    maps.forEach { map ->
        val installed = state.installed.firstOrNull { it.region == map.region }
        val available = state.catalog.firstOrNull { it.region == map.region }
        val update = installed != null && available != null && available.generated > installed.generated
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(map.label, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(
                    if (installed != null) R.string.offline_installed else R.string.offline_available,
                    megabytes((installed ?: map).bytes),
                    (installed ?: map).generated.take(DATE_LENGTH),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    state.downloading == map.region -> {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.offline_downloading))
                    }
                    available != null && (installed == null || update) -> Button(onClick = { onDownload(available) }) {
                        Text(
                            stringResource(
                                if (installed ==
                                    null
                                ) {
                                    R.string.offline_download
                                } else {
                                    R.string.offline_update
                                },
                            ),
                        )
                    }
                }
                if (installed != null && state.downloading != map.region) {
                    OutlinedButton(onClick = { onDelete(map.region) }) { Text(stringResource(R.string.remove)) }
                }
            }
        }
    }
}
