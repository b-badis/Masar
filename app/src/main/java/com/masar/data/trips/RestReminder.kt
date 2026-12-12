package com.masar.data.trips

/**
 * Pause conseillée toutes les 2 h de conduite (recommandation de la Sécurité routière). Calcul pur, testé :
 * un arrêt d'au moins 15 min compte comme une pause ; « Plus tard » reporte le rappel de 20 min.
 * Longs trajets (France–Tunisie) : la traversée en ferry compte comme une pause, et la nuit (0 h – 6 h)
 * la pause est conseillée toutes les 1 h 30.
 */
class RestReminder(
    private val drivingLimitMs: Long = DRIVING_LIMIT_MS,
    private val restMs: Long = REST_MS,
    private val snoozeMs: Long = SNOOZE_MS,
) {
    private var drivingSinceMs: Long? = null
    private var stoppedSinceMs: Long? = null
    private var nextReminderMs: Long? = null

    fun reset() {
        drivingSinceMs = null
        stoppedSinceMs = null
        nextReminderMs = null
    }

    /** Appelé régulièrement pendant le guidage ; vrai quand il faut proposer une pause (une fois). */
    fun check(nowMs: Long, moving: Boolean, onFerry: Boolean = false, night: Boolean = false): Boolean {
        if (onFerry) {
            // À bord : je ne conduis pas ; à la descente, le compteur repart de zéro.
            drivingSinceMs = nowMs
            stoppedSinceMs = null
            nextReminderMs = null
            return false
        }
        val since = drivingSinceMs ?: nowMs.also { drivingSinceMs = it }
        if (!moving) {
            val stopped = stoppedSinceMs ?: nowMs.also { stoppedSinceMs = it }
            if (nowMs - stopped >= restMs) {
                drivingSinceMs = nowMs
                nextReminderMs = null
            }
            return false
        }
        stoppedSinceMs = null
        val due = nextReminderMs ?: (since + if (night) NIGHT_LIMIT_MS.coerceAtMost(drivingLimitMs) else drivingLimitMs)
        if (nowMs < due) return false
        nextReminderMs = Long.MAX_VALUE // plus de rappel tant que je n'ai pas répondu
        return true
    }

    /** « Plus tard » : nouveau rappel dans 20 min. */
    fun snooze(nowMs: Long) {
        nextReminderMs = nowMs + snoozeMs
    }

    /** Je m'arrête à l'aire proposée : le compteur repartira après la pause. */
    fun accepted(nowMs: Long) {
        nextReminderMs = nowMs + drivingLimitMs
    }

    companion object {
        const val DRIVING_LIMIT_MS = 2 * 60 * 60 * 1_000L
        const val NIGHT_LIMIT_MS = 90 * 60 * 1_000L
        const val REST_MS = 15 * 60 * 1_000L
        const val SNOOZE_MS = 20 * 60 * 1_000L
    }
}
