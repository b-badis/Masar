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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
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

/**
 * Packs de lieux (FEATURES L1) : « France métropolitaine » se télécharge d'un coup (une vingtaine de régions,
 * ~15 Mo ; seules les régions autour de moi sont lues en mémoire), la Tunisie à part.
 */
@Composable
fun OfflineDataSection(
    state: OfflineDataState,
    onDownload: (PackInfo) -> Unit,
    onDelete: (String) -> Unit,
    onImport: () -> Unit,
    onDownloadGroup: (String) -> Unit = {},
    onDeleteGroup: (String) -> Unit = {},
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
    regions.groupBy { it.group.ifEmpty { it.region } }.forEach { (group, packs) ->
        if (packs.size > 1) {
            PackGroupRow(group, packs, state, onDownloadGroup, onDeleteGroup)
        } else {
            PackRow(packs.single(), state, onDownload, onDelete)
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

/** « France métropolitaine · 22 régions · 14,8 Mo » : tout télécharger, mettre à jour ou supprimer d'un coup. */
@Composable
private fun PackGroupRow(
    group: String,
    packs: List<PackInfo>,
    state: OfflineDataState,
    onDownloadGroup: (String) -> Unit,
    onDeleteGroup: (String) -> Unit,
) {
    val available = state.catalog.filter { it.group == group }
    val installed = state.installed.filter { it.group == group }
    val missing = available.count { a ->
        val i = installed.firstOrNull { it.region == a.region }
        i == null || a.generated > i.generated
    }
    val total = (available.ifEmpty { packs }).sumOf { it.bytes }
    val downloading = packs.firstOrNull { it.region == state.downloading }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (group == FRANCE) stringResource(R.string.offline_group_france) else packs.first().label,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            pluralStringResource(
                R.plurals.offline_group_status,
                packs.size,
                packs.size,
                megabytes(total),
                installed.size,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                downloading != null -> {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.offline_downloading_region, downloading.label))
                }
                missing > 0 -> Button(onClick = { onDownloadGroup(group) }) {
                    Text(
                        if (installed.isEmpty()) {
                            stringResource(R.string.offline_download_all)
                        } else {
                            pluralStringResource(R.plurals.offline_update_count, missing, missing)
                        },
                    )
                }
            }
            if (installed.isNotEmpty() && downloading == null) {
                OutlinedButton(onClick = { onDeleteGroup(group) }) { Text(stringResource(R.string.remove)) }
            }
        }
    }
}

@Composable
private fun PackRow(
    pack: PackInfo,
    state: OfflineDataState,
    onDownload: (PackInfo) -> Unit,
    onDelete: (String) -> Unit,
) {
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
                    Text(stringResource(if (installed == null) R.string.offline_download else R.string.offline_update))
                }
            }
            if (installed != null && state.downloading != pack.region) {
                OutlinedButton(onClick = { onDelete(pack.region) }) { Text(stringResource(R.string.remove)) }
            }
        }
    }
}

private const val FRANCE = "france"

private const val BYTES_PER_MB = 1_048_576.0
private const val DATE_LENGTH = 10

private fun megabytes(bytes: Long): String = "%.1f".format(bytes / BYTES_PER_MB)

/** Cartes hors ligne (fond de carte) : par région, téléchargées à part car plus lourdes (100 à 400 Mo). */
data class OfflineMapsState(
    val catalog: List<com.masar.data.offline.MapInfo> = emptyList(),
    val installed: List<com.masar.data.offline.MapInfo> = emptyList(),
    val downloading: String? = null,
    /** Ma position : ma région en premier. */
    val here: com.masar.core.geo.GeoPoint? = null,
)

/**
 * Cartes par région, avec recherche (« Gironde », « 33 », « Lyon », « 69003 ») ; la région où je suis en
 * premier, puis les cartes installées, puis les autres.
 */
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
    val all = (state.catalog + state.installed).distinctBy { it.region }
    if (all.isEmpty()) {
        Text(stringResource(R.string.offline_maps_none), style = MaterialTheme.typography.bodySmall)
        return
    }
    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    if (all.size > MAP_SEARCH_FROM) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text(stringResource(R.string.offline_maps_search)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val matching = com.masar.data.offline.Departements.matchingRegions(query, all.associate { it.region to it.label })
    val maps = all.filter { it.region in matching }.sortedWith(
        compareByDescending<com.masar.data.offline.MapInfo> { state.here?.let(it::covers) == true }
            .thenByDescending { m -> state.installed.any { it.region == m.region } }
            .thenBy { it.label },
    )
    if (maps.isEmpty()) Text(stringResource(R.string.offline_maps_no_match), style = MaterialTheme.typography.bodySmall)
    maps.forEach { map -> MapRow(map, state, onDownload, onDelete) }
}

@Composable
private fun MapRow(
    map: com.masar.data.offline.MapInfo,
    state: OfflineMapsState,
    onDownload: (com.masar.data.offline.MapInfo) -> Unit,
    onDelete: (String) -> Unit,
) {
    val installed = state.installed.firstOrNull { it.region == map.region }
    val available = state.catalog.firstOrNull { it.region == map.region }
    val update = installed != null && available != null && available.generated > installed.generated
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val here = state.here?.let(map::covers) == true
        Text(
            if (here) stringResource(R.string.offline_maps_here, map.label) else map.label,
            style = MaterialTheme.typography.titleSmall,
        )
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
                    Text(stringResource(if (installed == null) R.string.offline_download else R.string.offline_update))
                }
            }
            if (installed != null && state.downloading != map.region) {
                OutlinedButton(onClick = { onDelete(map.region) }) { Text(stringResource(R.string.remove)) }
            }
        }
    }
}

/** Recherche affichée à partir de 4 cartes. */
private const val MAP_SEARCH_FROM = 3
