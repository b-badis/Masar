package com.morched.data.search

import com.morched.core.common.AppError
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoMath
import com.morched.core.geo.GeoPoint
import java.io.IOException
import java.text.Normalizer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException

/**
 * Interroge toutes les sources en parallèle et fusionne les résultats (docs/FEATURES.md, M1).
 * Une source en panne est ignorée ; l'erreur n'est remontée que si toutes échouent.
 */
class SearchRepository(private val sources: List<PlaceSource>) {

    suspend fun search(query: String, near: GeoPoint?): Outcome<List<Place>> = coroutineScope {
        val results = sources.map { source ->
            async {
                try {
                    Result.success(source.search(query, near))
                } catch (e: IOException) {
                    Result.failure(e)
                } catch (e: SerializationException) {
                    Result.failure(e)
                } catch (e: IllegalArgumentException) {
                    Result.failure(e)
                }
            }
        }.awaitAll()
        if (results.all { it.isFailure }) {
            Outcome.Failure(AppError.Network)
        } else {
            Outcome.Success(merge(results.map { it.getOrDefault(emptyList()) }))
        }
    }

    companion object {
        private const val DUPLICATE_DISTANCE_METERS = 50.0
        private const val MAX_RESULTS = 10

        /** Fusionne en alternant les sources (la meilleure réponse de chacune d'abord) et retire les doublons. */
        fun merge(perSource: List<List<Place>>): List<Place> {
            val merged = mutableListOf<Place>()
            val maxSize = perSource.maxOfOrNull { it.size } ?: 0
            for (rank in 0 until maxSize) {
                for (list in perSource) {
                    val candidate = list.getOrNull(rank) ?: continue
                    if (merged.none { it.isDuplicateOf(candidate) }) merged += candidate
                }
            }
            return merged.take(MAX_RESULTS)
        }

        private fun Place.isDuplicateOf(other: Place): Boolean = normalize(name) == normalize(other.name) &&
            GeoMath.distanceMeters(location, other.location) < DUPLICATE_DISTANCE_METERS

        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()
    }
}
