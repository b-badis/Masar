package com.masar.data.routing

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint

/**
 * Ordre des étapes qui raccourcit le trajet (à vol d'oiseau : bonne approximation pour quelques étapes,
 * sans appel réseau). Toutes les permutations jusqu'à [MAX_EXACT] étapes, au-delà : plus proche voisin.
 */
object StopOrder {
    const val MAX_STOPS = 5
    private const val MAX_EXACT = 6

    fun <T> optimize(from: GeoPoint, stops: List<T>, to: GeoPoint, location: (T) -> GeoPoint): List<T> {
        if (stops.size < 2) return stops
        if (stops.size > MAX_EXACT) return nearestNeighbor(from, stops, location)
        return permutations(stops).minBy { length(from, it.map(location), to) }
    }

    fun length(from: GeoPoint, stops: List<GeoPoint>, to: GeoPoint): Double =
        (listOf(from) + stops + to).zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }.sum()

    private fun <T> nearestNeighbor(from: GeoPoint, stops: List<T>, location: (T) -> GeoPoint): List<T> {
        val left = stops.toMutableList()
        val ordered = mutableListOf<T>()
        var here = from
        while (left.isNotEmpty()) {
            val next = left.minBy { GeoMath.distanceMeters(here, location(it)) }
            left.remove(next)
            ordered += next
            here = location(next)
        }
        return ordered
    }

    private fun <T> permutations(items: List<T>): List<List<T>> = if (items.size <= 1) {
        listOf(items)
    } else {
        items.indices.flatMap { i ->
            permutations(items.take(i) + items.drop(i + 1)).map { listOf(items[i]) + it }
        }
    }
}
