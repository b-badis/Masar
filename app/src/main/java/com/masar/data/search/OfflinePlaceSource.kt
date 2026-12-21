package com.masar.data.search

import com.masar.core.geo.GeoPoint
import com.masar.data.offline.OfflinePack
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Lieux nommés des packs hors ligne installés autour de moi (OpenStreetMap) : gymnases, piscines, centres
 * médicaux, écoles, mairies, gares, pharmacies… Instantané, sans réseau, en France comme en Tunisie.
 * Sans pack installé près de moi, la source ne répond rien.
 */
class OfflinePlaceSource(
    private val packsNear: suspend (GeoPoint) -> List<OfflinePack>,
    /** Libellé d'un genre (« sport » → « Gymnase · complexe sportif ») dans la langue de l'appli. */
    private val label: (String) -> String,
    private val dispatcher: CoroutineDispatcher,
) : PlaceSource {

    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        near ?: return emptyList()
        val packs = packsNear(near)
        if (packs.isEmpty()) return emptyList()
        return withContext(dispatcher) {
            packs.flatMap { it.names.search(query, near, label, MAX_RESULTS) }
                .distinctBy { Triple(it.name, it.location.latitude, it.location.longitude) }
                .map { found ->
                    val where = listOf(found.street, found.city).filter { it.isNotBlank() }.joinToString(", ")
                    val address = listOf(label(found.kind), where).filter { it.isNotBlank() }.joinToString(" · ")
                    Place.of(found.name, address, found.location, PlaceKind.POI)
                }
        }
    }

    private companion object {
        const val MAX_RESULTS = 8
    }
}
