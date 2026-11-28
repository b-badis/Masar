package com.masar.navigation

import com.masar.data.routing.Lane

enum class LaneSide { LEFT, MIDDLE, RIGHT }

/** Conseil de voie résumé : « les 2 voies de droite ». */
data class LaneAdvice(val side: LaneSide, val count: Int)

object LaneAdvisor {

    private const val MIN_LANES = 2

    /**
     * Résume les voies conseillées. Rien à dire si toutes les voies conviennent (ou aucune), ou si
     * les voies conseillées ne sont pas contiguës (cas rare et ambigu à l'oral).
     */
    fun advise(lanes: List<Lane>?): LaneAdvice? {
        if (lanes == null || lanes.size < MIN_LANES) return null
        val valid = lanes.indices.filter { lanes[it].valid }
        if (valid.isEmpty() || valid.size == lanes.size) return null
        if (valid.last() - valid.first() + 1 != valid.size) return null
        val side = when {
            valid.first() == 0 -> LaneSide.LEFT
            valid.last() == lanes.size - 1 -> LaneSide.RIGHT
            else -> LaneSide.MIDDLE
        }
        return LaneAdvice(side, valid.size)
    }
}
