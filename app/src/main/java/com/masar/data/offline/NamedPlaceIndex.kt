package com.masar.data.offline

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.search.SearchRepository

/** Un lieu nommé d'un pack : [kind] est un genre du pack (« sport », « health »…) ou une PoiCategory. */
data class NamedPlace(val name: String, val kind: String, val street: String, val city: String, val location: GeoPoint)

internal class NamedRow(
    val lat: Double,
    val lon: Double,
    val name: String,
    val kind: String,
    val street: String,
    val city: String,
)

/**
 * Recherche par nom dans un pack hors ligne (gymnases, centres médicaux, écoles, mairies, pharmacies…) :
 * sans réseau, en quelques millisecondes. Un mot tapé correspond au début d'un mot du nom, de la ville ou du
 * genre (« piscine » trouve « Centre aquatique X »). Clés normalisées au premier usage seulement.
 */
class NamedPlaceIndex internal constructor(rows: List<NamedRow>) {
    private val lats = DoubleArray(rows.size) { rows[it].lat }
    private val lons = DoubleArray(rows.size) { rows[it].lon }
    private val names = Array(rows.size) { rows[it].name }
    private val kinds = Array(rows.size) { rows[it].kind.intern() }
    private val streets = Array(rows.size) { rows[it].street }
    private val cities = Array(rows.size) { rows[it].city }
    private val nameKeys by lazy { Array(names.size) { key(names[it]) } }
    private val cityKeys by lazy { Array(cities.size) { key(cities[it]) } }

    val size: Int get() = names.size

    /**
     * Lieux dont au moins la moitié des mots tapés se retrouvent (dont un dans le nom ou le genre), les plus
     * complets puis les plus proches d'abord. [label] donne le libellé d'un genre dans la langue de l'appli.
     */
    fun search(query: String, near: GeoPoint?, label: (String) -> String, limit: Int): List<NamedPlace> {
        val words = SearchRepository.words(query).map { " $it" }
        if (words.isEmpty()) return emptyList()
        val needed = maxOf(1, (words.size + 1) / 2)
        val labelKeys = HashMap<String, String>()
        val hits = ArrayList<Pair<Int, Int>>()
        for (i in names.indices) {
            val labelKey = labelKeys.getOrPut(kinds[i]) { key(label(kinds[i])) }
            var inNameOrKind = 0
            var inCity = 0
            for (word in words) {
                when {
                    nameKeys[i].contains(word) || labelKey.contains(word) -> inNameOrKind++
                    cityKeys[i].contains(word) -> inCity++
                }
            }
            if (inNameOrKind > 0 && inNameOrKind + inCity >= needed) hits += i to inNameOrKind + inCity
        }
        val distance = { i: Int -> near?.let { GeoMath.distanceMeters(it, GeoPoint(lats[i], lons[i])) } ?: 0.0 }
        return hits.sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { distance(it.first) })
            .take(limit)
            .map { (i) -> NamedPlace(names[i], kinds[i], streets[i], cities[i], GeoPoint(lats[i], lons[i])) }
    }

    private companion object {
        val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

        fun key(text: String) = " " + SearchRepository.normalize(text).replace(SEPARATORS, " ")
    }
}
