package com.masar.navigation

/**
 * Vitesse transmise par la voiture via Android Auto (compteur de la voiture), horodatée en temps écoulé depuis
 * le démarrage du téléphone (ms). Reste sur le téléphone : ni enregistrée ni envoyée.
 */
data class CarSpeed(val metersPerSecond: Float, val elapsedMs: Long) {
    /** Valeur récente (moins de 2 s) ; au-delà, on la considère absente. */
    fun isFresh(nowMs: Long): Boolean = nowMs - elapsedMs in 0..MAX_AGE_MS

    companion object {
        const val MAX_AGE_MS = 2_000L

        /** Confiance dans le compteur de la voiture (m²/s²) : bien meilleure que le Doppler du GPS en ville. */
        const val VARIANCE = 0.1

        /** La vitesse de la voiture si elle est récente, sinon null (comportement d'avant). */
        fun fresh(speed: CarSpeed?, nowMs: Long): Float? = speed?.takeIf { it.isFresh(nowMs) }?.metersPerSecond
    }
}

/**
 * Distance parcourue d'après la vitesse de la voiture (logique pure, testée) : intégrée à chaque mesure, elle
 * suit freinages et accélérations dans un tunnel, là où une vitesse supposée constante dérive vite.
 */
class CarOdometer {
    private var last: CarSpeed? = null
    private var pending = 0.0

    fun reset() {
        last = null
        pending = 0.0
    }

    fun onSpeed(speed: CarSpeed) {
        val previous = last
        last = speed
        if (previous == null || !previous.isFresh(speed.elapsedMs)) return
        val dt = (speed.elapsedMs - previous.elapsedMs) / MS_PER_SECOND
        if (dt <= 0) return
        pending += (previous.metersPerSecond + speed.metersPerSecond) / 2 * dt
    }

    /** Distance parcourue depuis le dernier appel (m), ou null si la voiture ne transmet plus sa vitesse. */
    fun take(nowMs: Long): Double? {
        if (last?.isFresh(nowMs) != true) {
            pending = 0.0
            return null
        }
        return pending.also { pending = 0.0 }
    }

    private companion object {
        const val MS_PER_SECOND = 1_000.0
    }
}

/** Voiture arrêtée selon son compteur (vitesse nulle depuis plus de 3 s) : le GPS peut ralentir son rythme. */
class CarStillness {
    private var stoppedSinceMs: Long? = null

    fun update(speed: CarSpeed?, nowMs: Long): Boolean {
        val value = CarSpeed.fresh(speed, nowMs)
        if (value == null || value > STOPPED_MPS) {
            stoppedSinceMs = null
            return false
        }
        val since = stoppedSinceMs ?: (speed?.elapsedMs ?: nowMs).also { stoppedSinceMs = it }
        return nowMs - since > STOPPED_MS
    }

    private companion object {
        const val STOPPED_MPS = 0.1f
        const val STOPPED_MS = 3_000L
    }
}
