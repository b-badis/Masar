package com.masar.data.location

/**
 * Tri des positions reçues (logique pure, testée) : plusieurs sources (GPS, Wi-Fi, antennes) peuvent répondre
 * en même temps. Une position nettement moins précise qu'une bonne position toute récente est écartée,
 * de même qu'une position plus ancienne que la dernière gardée : la flèche ne saute plus d'une source à l'autre.
 */
class FixFilter(private val freshMs: Long = FRESH_MS) {
    private var lastTimeMs = Long.MIN_VALUE
    private var lastAccuracy = Float.MAX_VALUE

    /** [timeMs] : horloge monotone de la position ; [accuracy] : rayon de précision en mètres (null : inconnu). */
    fun accept(timeMs: Long, accuracy: Float?): Boolean {
        if (timeMs <= lastTimeMs) return false
        val acc = accuracy ?: UNKNOWN_ACCURACY
        val recentGood = timeMs - lastTimeMs < freshMs && lastAccuracy <= GOOD_ACCURACY_M
        if (recentGood && acc > maxOf(lastAccuracy * WORSE_FACTOR, GOOD_ACCURACY_M)) return false
        lastTimeMs = timeMs
        lastAccuracy = acc
        return true
    }

    private companion object {
        const val FRESH_MS = 3_000L
        const val GOOD_ACCURACY_M = 25f
        const val WORSE_FACTOR = 2.5f
        const val UNKNOWN_ACCURACY = 100f
    }
}
