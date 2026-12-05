package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route

/**
 * Vue d'un échangeur (logique pure, testée) : pour une sortie ou une bifurcation de voie rapide, de quel côté
 * part la bretelle, sous quel angle, combien de voies avant et après, et lesquelles prendre. Dessinée en
 * schéma, à partir de l'itinéraire seul (aucune image à télécharger).
 */
data class JunctionPlan(
    val exitOnRight: Boolean,
    /** Angle de la bretelle par rapport à la route (degrés, 10 à 60). */
    val branchDegrees: Double,
    val mainLanes: Int,
    val branchLanes: Int,
    /** Voies conseillées sur la chaussée principale (0 = la plus à gauche), vide si inconnu. */
    val recommendedLanes: Set<Int>,
    val exitNumber: String?,
    val toward: List<String>,
) {
    companion object {
        private val EXITS = setOf(
            ManeuverType.EXIT_RIGHT,
            ManeuverType.EXIT_LEFT,
            ManeuverType.SLIGHT_RIGHT,
            ManeuverType.SLIGHT_LEFT,
        )
        private const val LOOK_METERS = 120.0
        private const val MIN_DEGREES = 10.0
        private const val MAX_DEGREES = 60.0
        private const val DEFAULT_MAIN_LANES = 2
        private const val MAX_MAIN_LANES = 5
        private const val MAX_BRANCH_LANES = 3
        private const val FULL_CIRCLE = 360.0
        private const val HALF_CIRCLE = 180.0

        /** Plan de l'échangeur de la manœuvre [index], ou null si ce n'est pas une sortie de voie rapide. */
        fun of(route: Route, index: Int): JunctionPlan? {
            val maneuver = route.maneuvers.getOrNull(index) ?: return null
            if (maneuver.type !in EXITS) return null
            val shapeIndex = maneuver.beginShapeIndex.coerceIn(0, route.geometry.points.lastIndex)
            val lanesBefore = route.lanesAt((shapeIndex - 1).coerceAtLeast(0))
            val guidance = route.laneGuidance[index]
            // Voie rapide : un panneau de sortie, ou au moins deux voies avant la bretelle.
            val fastRoad = maneuver.hasSign || (lanesBefore ?: guidance?.size ?: 0) >= 2
            if (!fastRoad) return null
            val turn = turnAt(route, shapeIndex)
            val right = when (maneuver.type) {
                ManeuverType.EXIT_RIGHT, ManeuverType.SLIGHT_RIGHT -> true
                else -> false
            }
            val geometry = route.geometry
            val mainLanes = (guidance?.size ?: lanesBefore ?: DEFAULT_MAIN_LANES).coerceIn(1, MAX_MAIN_LANES)
            val recommended = guidance?.withIndex()?.filter { it.value.valid }?.map { it.index }?.toSet().orEmpty()
            val branchLanes = route.lanesAt((shapeIndex + 1).coerceAtMost(geometry.points.lastIndex))
                ?.takeIf { recommended.isEmpty() }
                ?: recommended.size.takeIf { it > 0 }
                ?: 1
            return JunctionPlan(
                exitOnRight = right,
                branchDegrees = kotlin.math.abs(turn ?: MIN_DEGREES * 2).coerceIn(MIN_DEGREES, MAX_DEGREES),
                mainLanes = mainLanes,
                branchLanes = branchLanes.coerceIn(1, MAX_BRANCH_LANES),
                recommendedLanes = recommended,
                exitNumber = maneuver.exitNumber,
                toward = maneuver.exitToward,
            )
        }

        /** Virage de la route autour du point [shapeIndex], mesuré 120 m avant et après (null si trop court). */
        private fun turnAt(route: Route, shapeIndex: Int): Double? {
            val geometry = route.geometry
            val along = geometry.cumulativeMeters[shapeIndex]
            val before = geometry.pointAt((along - LOOK_METERS).coerceAtLeast(0.0))
            val at = geometry.pointAt(along)
            val after = geometry.pointAt((along + LOOK_METERS).coerceAtMost(geometry.lengthMeters))
            if (before == at || at == after) return null
            return signedTurn(GeoMath.bearingDegrees(before, at), GeoMath.bearingDegrees(at, after))
        }

        /** Virage de [from] vers [to] : positif à droite, négatif à gauche (degrés). */
        fun signedTurn(from: Double, to: Double): Double {
            var d = (to - from) % FULL_CIRCLE
            if (d > HALF_CIRCLE) d -= FULL_CIRCLE
            if (d < -HALF_CIRCLE) d += FULL_CIRCLE
            return d
        }
    }
}
