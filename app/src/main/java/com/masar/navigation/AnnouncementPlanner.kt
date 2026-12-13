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
    /** Mode « messages importants » : pas d'annonce lointaine ni de conseil de voie. */
    private val importantOnly: () -> Boolean = { false },
    /** Rang du feu où se fait la manœuvre (index, position le long du tracé), ou null (chargé après coup). */
    private val lightAt: (Int, Double) -> Int? = { _, _ -> null },
    private val wording: GuidanceWording = GuidanceWording.of(phrases),
) {

    /**
     * Étapes déjà dites pour chaque manœuvre, comptées depuis la manœuvre (0 : la dernière annonce, 1 : celle
     * d'avant…). Pas les distances : elles changent avec la vitesse, et une même annonce serait répétée.
     */
    private val spoken = mutableMapOf<Int, MutableSet<Int>>()

    /** Annonce de départ (« Roulez vers le nord sur… »). */
    fun departure(): String? = maneuvers.firstOrNull()?.let { it.verbalPre ?: it.instruction }?.ifBlank { null }

    /** Manœuvres [indices] à ne pas annoncer (juste après un recalcul, trop proches pour réagir). */
    fun mute(indices: Collection<Int>) {
        indices.forEach { spoken.getOrPut(it) { mutableSetOf() } += 0..MUTED_STAGES }
    }

    fun next(progress: RouteProgress): String? {
        if (progress.isOffRoute || progress.hasArrived) return null
        val index = progress.nextManeuverIndex
        val maneuver = maneuvers.getOrNull(index) ?: return null
        val stage = newStage(index, progress) ?: return null
        val isFinal = stage == 0
        val light = lightAt(index, progress.distanceAlongMeters)
        fun atLight(text: String) = light?.let { wording.atTrafficLight(it, text) } ?: text
        val instruction = if (isFinal) {
            atLight(maneuver.verbalPre ?: maneuver.instruction)
        } else {
            phrases.inDistance(
                spokenDistance(progress),
                atLight(maneuver.verbalAlert ?: maneuver.verbalPre ?: maneuver.instruction),
            )
        }
        // Conseil de voie sur les annonces anticipées : c'est là qu'on a le temps de se placer.
        val lanes = if (isFinal || importantOnly()) null else LaneAdvisor.advise(lanesFor(index))?.let(phrases::lanes)
        return listOfNotNull(instruction, lanes).joinToString(" ").ifBlank { null }
    }

    /** Étape à annoncer maintenant pour la manœuvre [index], ou null (rien de franchi, ou déjà dit). */
    private fun newStage(index: Int, progress: RouteProgress): Int? {
        val all = thresholdsFor(progress.speedKmh ?: 0)
        // Messages importants : seulement les deux dernières annonces de chaque manœuvre.
        val thresholds = if (importantOnly()) all.takeLast(IMPORTANT_STAGES) else all
        val distance = spokenDistance(progress)
        // Étape franchie la plus proche de la manœuvre ; les étapes plus lointaines sont alors sautées.
        val crossed = thresholds.indices.reversed().firstOrNull { i -> distance <= thresholds[i] } ?: return null
        val stage = thresholds.lastIndex - crossed
        val done = spoken.getOrPut(index) { mutableSetOf() }
        if (done.any { it <= stage }) return null
        done += stage..thresholds.lastIndex
        return stage
    }

    /**
     * Distance au moment où la voix parlera : la synthèse met environ une seconde à démarrer, pendant laquelle
     * on avance encore. Sans cela, « dans 100 m » est entendu à 85 m sur une nationale.
     */
    private fun spokenDistance(progress: RouteProgress): Double {
        val speedMps = (progress.speedKmh ?: 0) / KMH_PER_MPS
        return (progress.distanceToNextManeuverMeters - speedMps * SPEECH_LATENCY_SECONDS).coerceAtLeast(0.0)
    }

    companion object {
        private const val SPEECH_LATENCY_SECONDS = 1.0
        private const val MUTED_STAGES = 10
        private const val IMPORTANT_STAGES = 2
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
