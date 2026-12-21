package com.masar.data.search

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import java.io.IOException
import java.text.Normalizer
import kotlin.math.log10
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException

/**
 * Interroge toutes les sources en parallèle et fusionne les résultats (docs/FEATURES.md, M1).
 * Une source en panne ou trop lente (5 s) est ignorée ; l'erreur n'est remontée que si toutes échouent.
 * [onPartial] reçoit les résultats déjà classés dès qu'une source répond : la liste s'affiche sans attendre
 * la plus lente.
 */
class SearchRepository(private val sources: List<PlaceSource>, private val timeoutMs: Long = SOURCE_TIMEOUT_MS) {

    suspend fun search(query: String, near: GeoPoint?, onPartial: (List<Place>) -> Unit = {}): Outcome<List<Place>> =
        coroutineScope {
            val received = MutableList<List<Place>?>(sources.size) { null }
            val lock = Mutex()
            val results = sources.mapIndexed { index, source ->
                async {
                    val result = try {
                        Result.success(withTimeout(timeoutMs) { source.search(query, near) })
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        Result.failure(e)
                    } catch (e: IOException) {
                        Result.failure(e)
                    } catch (e: SerializationException) {
                        Result.failure(e)
                    } catch (e: IllegalArgumentException) {
                        Result.failure(e)
                    }
                    result.getOrNull()?.let { places ->
                        lock.withLock {
                            received[index] = places
                            onPartial(rank(query, received.filterNotNull(), near))
                        }
                    }
                    result
                }
            }.awaitAll()
            if (results.all { it.isFailure }) {
                Outcome.Failure(AppError.Network)
            } else {
                Outcome.Success(rank(query, results.map { it.getOrDefault(emptyList()) }, near))
            }
        }

    companion object {
        private const val SOURCE_TIMEOUT_MS = 5_000L
        private const val DUPLICATE_DISTANCE_METERS = 50.0

        /** Même nom à moins de 200 m : le même lieu vu par deux sources (IGN et OpenStreetMap). */
        private const val SAME_POI_DISTANCE_METERS = 200.0
        private const val MAX_RESULTS = 10
        private const val ADDRESS_WORD = 0.9
        private const val ALL_WORDS_BONUS = 0.2
        private const val STARTS_WITH_BONUS = 0.2
        private const val DISTANCE_WEIGHT = 0.25
        private const val RANK_WEIGHT = 0.02
        private const val METERS_PER_KM = 1_000.0
        private const val FAR_METERS = 1_000_000.0

        /** Mots qui ne départagent rien (« centre de santé », « rue de la paix »). */
        private val STOP_WORDS = setOf("de", "du", "des", "la", "le", "les", "d", "l", "a", "au", "aux", "et", "en")

        /** Ancienne fusion (alternance des sources), gardée pour les appels sans requête. */
        fun merge(perSource: List<List<Place>>): List<Place> = rank("", perSource, near = null)

        /**
         * Classe les résultats de toutes les sources ensemble : d'abord ceux dont le nom contient tous les mots
         * tapés (« gymnase jean moulin »), puis les plus proches de moi — un gymnase à 1 km passe avant un
         * lieu-dit « Gymnase » à 600 km. À score égal, l'ordre de chaque source et l'alternance entre
         * sources départagent. Logique pure, testée.
         */
        fun rank(query: String, perSource: List<List<Place>>, near: GeoPoint?): List<Place> {
            val words = words(query)
            val scored = perSource.flatMapIndexed { sourceIndex, list ->
                list.mapIndexed { rank, place ->
                    val order = rank * perSource.size + sourceIndex
                    Triple(place, score(place, query, words, near) - rank * RANK_WEIGHT, order)
                }
            }
            val merged = mutableListOf<Place>()
            // Un lieu à l'autre bout du monde (homonyme outre-mer, siège lointain) est écarté s'il y a mieux près.
            val far = { place: Place ->
                near != null && GeoMath.distanceMeters(near, place.location) > FAR_METERS
            }
            val hasNear = scored.any { !far(it.first) }
            scored.filterNot {
                hasNear && far(it.first)
            }.sortedWith(compareByDescending<Triple<Place, Double, Int>> { it.second }.thenBy { it.third })
                .forEach { (candidate) -> if (merged.none { it.isDuplicateOf(candidate) }) merged += candidate }
            return merged.take(MAX_RESULTS)
        }

        private fun score(place: Place, query: String, words: List<String>, near: GeoPoint?): Double {
            var score = 0.0
            if (words.isNotEmpty()) {
                val name = tokens(place.name)
                val address = tokens(place.address)
                val found = words.map { w ->
                    when {
                        name.any { it.startsWith(w) } -> 1.0
                        address.any { it.startsWith(w) } -> ADDRESS_WORD
                        else -> 0.0
                    }
                }
                score += found.sum() / words.size
                if (found.all { it > 0.0 }) score += ALL_WORDS_BONUS
                if (normalize(place.name).startsWith(normalize(query))) score += STARTS_WITH_BONUS
            }
            if (near != null) {
                val km = GeoMath.distanceMeters(near, place.location) / METERS_PER_KM
                score -= DISTANCE_WEIGHT * log10(1 + km)
            }
            return score
        }

        /** Mots qui comptent dans une requête (sans accents ni « de », « la »…). */
        fun words(text: String) = tokens(text).filter { it !in STOP_WORDS }

        private fun tokens(text: String) = normalize(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

        private fun Place.isDuplicateOf(other: Place): Boolean {
            val distance = GeoMath.distanceMeters(location, other.location)
            if (normalize(name) == normalize(other.name)) {
                val bothPois = kind != PlaceKind.ADDRESS && other.kind != PlaceKind.ADDRESS
                return distance < if (bothPois) SAME_POI_DISTANCE_METERS else DUPLICATE_DISTANCE_METERS
            }
            return false
        }

        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()
    }
}
