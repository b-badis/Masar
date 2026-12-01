package com.masar.navigation

/**
 * Retard constaté sur la route (logique pure, testée) : compare, sur les 3 dernières minutes, le temps réellement
 * passé au temps prévu pour la distance parcourue. Un vrai ralentissement (bouchon, travaux) repousse l'heure
 * d'arrivée en supposant qu'il dure encore un peu ; un simple feu rouge ne la change pas.
 */
class EtaPace(private val windowMs: Long = WINDOW_MS) {
    private val samples = ArrayDeque<Pair<Long, Double>>()

    fun reset() = samples.clear()

    /** [remainingSeconds] prévu à l'instant [nowMs] ; renvoie le retard à ajouter (secondes, arrondi à 30 s). */
    fun update(nowMs: Long, remainingSeconds: Double): Int {
        samples.addLast(nowMs to remainingSeconds)
        while (samples.size > 1 && nowMs - samples.first().first > windowMs) samples.removeFirst()
        val (startMs, startRemaining) = samples.first()
        val elapsed = (nowMs - startMs) / MS_PER_SECOND
        if (elapsed < MIN_ELAPSED_S) return 0
        val consumed = (startRemaining - remainingSeconds).coerceAtLeast(0.0)
        // Part du temps perdu : 0 quand on roule comme prévu, proche de 1 à l'arrêt dans un bouchon.
        val slow = ((elapsed - consumed) / elapsed).coerceIn(0.0, MAX_SLOW)
        if (slow < SLOW_THRESHOLD) return 0
        val horizon = remainingSeconds.coerceAtMost(HORIZON_S)
        val delay = horizon * (slow - SLOW_THRESHOLD) / (1 - slow)
        return ((delay / ROUNDING_S).toInt() * ROUNDING_S.toInt()).coerceAtMost(MAX_DELAY_S)
    }

    private companion object {
        const val WINDOW_MS = 180_000L
        const val MS_PER_SECOND = 1_000.0
        const val MIN_ELAPSED_S = 60.0
        const val SLOW_THRESHOLD = 0.35
        const val MAX_SLOW = 0.9
        const val HORIZON_S = 300.0
        const val ROUNDING_S = 30.0
        const val MAX_DELAY_S = 1_800
    }
}

/**
 * Temps restant affiché (secondes) : trafic en direct TomTom quand il est connu, sinon l'estimation de
 * l'itinéraire corrigée par mes habitudes ([habit]), les incidents et le ralentissement constaté.
 */
fun NavigationState.Active.remainingSeconds(habit: Double = 1.0): Double {
    val base = progress?.remainingSeconds ?: route.durationSeconds
    val ratio = liveTrafficRatio
    return if (ratio != null) {
        base * ratio
    } else {
        base * habit + trafficDelaySeconds + paceDelaySeconds
    }
}
