package com.masar.navigation

import java.util.Locale

/** Tournures qui rendent les instructions plus naturelles (« Au feu, tournez à droite »). */
interface GuidanceWording {
    /** [instruction] précédée du feu où tourner (rang 1 à 3), ou null au-delà (trop long à compter). */
    fun atTrafficLight(ordinal: Int, instruction: String): String?

    /** ZFE interdite à la vignette de la voiture, à [meters] devant. */
    fun zfeAhead(meters: Double): String

    companion object {
        fun of(phrases: Phrases): GuidanceWording = if (phrases === EnglishPhrases) EnglishWording else FrenchWording
    }
}

object FrenchWording : GuidanceWording {
    override fun atTrafficLight(ordinal: Int, instruction: String): String? {
        val light = when (ordinal) {
            1 -> "Au feu"
            SECOND -> "Au deuxième feu"
            THIRD -> "Au troisième feu"
            else -> return null
        }
        return "$light, ${instruction.replaceFirstChar { it.lowercase(Locale.FRANCE) }}"
    }

    override fun zfeAhead(meters: Double): String {
        val distance = FrenchPhrases.inDistance(meters, "").trimEnd(' ', ',').lowercase(Locale.FRANCE)
        return "Attention, zone à faibles émissions $distance, interdite à votre vignette Crit'Air."
    }
}

object EnglishWording : GuidanceWording {
    override fun atTrafficLight(ordinal: Int, instruction: String): String? {
        val light = when (ordinal) {
            1 -> "At the traffic light"
            SECOND -> "At the second traffic light"
            THIRD -> "At the third traffic light"
            else -> return null
        }
        return "$light, ${instruction.replaceFirstChar { it.lowercase(Locale.US) }}"
    }

    override fun zfeAhead(meters: Double): String {
        val distance = EnglishPhrases.inDistance(meters, "").trimEnd(' ', ',').lowercase(Locale.US)
        return "Caution, low emission zone $distance, not allowed for your Crit'Air sticker."
    }
}

private const val SECOND = 2
private const val THIRD = 3
