package com.masar.data.offline

import com.masar.core.geo.GeoPoint

/** Cartes et lieux hors ligne manquants pour un trajet : « Télécharger pour ce trajet ». */
data class RouteDownload(val maps: List<MapInfo>, val packs: List<PackInfo>) {
    val bytes: Long get() = maps.sumOf { it.bytes } + packs.sumOf { it.bytes }
    val regions: Int get() = (maps.map { it.region } + packs.map { it.region }).distinct().size
    val isEmpty: Boolean get() = maps.isEmpty() && packs.isEmpty()
}

object RouteDownloads {
    /** Régions traversées par [samples] (points du trajet) qui ne sont pas encore sur le téléphone. */
    fun missing(
        samples: List<GeoPoint>,
        mapCatalog: List<MapInfo>,
        installedMaps: List<MapInfo>,
        packCatalog: List<PackInfo>,
        installedPacks: List<PackInfo>,
    ): RouteDownload {
        val haveMaps = installedMaps.map { it.region }.toSet()
        val havePacks = installedPacks.map { it.region }.toSet()
        val maps = mapCatalog.filter { it.region !in haveMaps && samples.any(it::covers) }
        val packs = packCatalog.filter { info ->
            info.region !in havePacks && info.bbox.size == BBOX_SIZE && samples.any { info.covers(it) }
        }
        return RouteDownload(maps, packs)
    }

    private const val BBOX_SIZE = 4
    private const val S = 0
    private const val W = 1
    private const val N = 2
    private const val E = 3

    private fun PackInfo.covers(point: GeoPoint): Boolean =
        point.latitude in bbox[S]..bbox[N] && point.longitude in bbox[W]..bbox[E]
}
