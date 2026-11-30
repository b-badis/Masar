package com.masar.navigation

import com.masar.data.routing.Lane
import com.masar.data.routing.Maneuver

/**
 * Choisit quoi annoncer et quand (logique pure, testée unitairement).
 * Les distances d'annonce dépendent de la vitesse (docs/FEATURES.md, C2) ; chaque annonce n'est dite qu'une fois.
 */
class AnnouncementPlanner(
    private val maneuvers: List<Maneuver>,
    private val phrases: Phrases,
    /** Voies conseillées pour une manœuvre (chargées après coup : lues à chaque annonce). */
    private val lanesFor: (Int) -> List<Lane>? = { null },
) {

    private val spoken = mutableMapOf<Int, MutableSet<Int>>()

    /** Annonce de départ (« Roulez vers le nord sur… »). */
    fun departure(): String? = maneuvers.firstOrNull()?.let { it.verbalPre ?: it.instruction }?.ifBlank { null }

    fun next(progress: RouteProgress): String? {
        if (progress.isOffRoute || progress.hasArrived) return null
        val index = progress.nextManeuverIndex
        val maneuver = maneuvers.getOrNull(index) ?: return null
        val distance = progress.distanceToNextManeuverMeters
        val thresholds = thresholdsFor(progress.speedKmh ?: 0)
        val done = spoken.getOrPut(index) { mutableSetOf() }
        // Le seuil franchi le plus proche de la manœuvre ; les seuils plus lointains déjà dépassés sont ignorés.
        val crossed = thresholds.filter { distance <= it && it !in done }
        if (crossed.isEmpty()) return null
        val threshold = crossed.min()
        done += thresholds.filter { it >= threshold }
        val isFinal = threshold == thresholds.min()
        val instruction = if (isFinal) {
            maneuver.verbalPre ?: maneuver.instruction
        } else {
            phrases.inDistance(distance, maneuver.verbalAlert ?: maneuver.verbalPre ?: maneuver.instruction)
        }.ifBlank { return null }
        // Conseil de voie sur les annonces anticipées : c'est là qu'on a le temps de se placer.
        val lanes = if (isFinal) null else LaneAdvisor.advise(lanesFor(index))?.let(phrases::lanes)
        return listOfNotNull(instruction, lanes).joinToString(" ")
    }

    companion object {
        private const val HIGHWAY_KMH = 90
        private const val ROAD_KMH = 50

        /** Distances d'annonce (m), de la plus lointaine à la plus proche. */
        @Suppress("MagicNumber") // Table de réglage, documentée dans FEATURES C2.
        fun thresholdsFor(speedKmh: Int): List<Int> {
            val table = when {
                speedKmh >= HIGHWAY_KMH -> listOf(2000, 1000, 400)
                speedKmh >= ROAD_KMH -> listOf(800, 300, 100)
                else -> listOf(300, 50)
            }
            // Dernière annonce au moins 6 s avant la manœuvre, quelle que soit la vitesse (le temps de réagir).
            val reaction = (speedKmh / KMH_PER_MPS * REACTION_SECONDS).toInt()
            val final = maxOf(table.last(), reaction)
            return table.dropLast(1).filter { it > final } + final
        }

        private const val KMH_PER_MPS = 3.6
        private const val REACTION_SECONDS = 6
    }
}
