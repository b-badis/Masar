package com.masar.navigation.tunnel

import kotlin.math.max

/**
 * Un passage dans un tunnel : estimation à une dimension (abscisse [s] depuis l'entrée) par un filtre
 * de Kalman, corrigée au passage des balises confirmées, et enregistrement des trames pour l'apprentissage.
 */
class TunnelSession(
    val tunnelKey: String,
    /** Distance le long de l'itinéraire à l'entrée du tunnel (m). */
    val entryAlongMeters: Double,
    val lengthMeters: Double,
    known: List<BeaconRecord>,
    startTimeMs: Long,
) {
    private val confirmed = known.filter { it.status == BeaconStatus.CONFIRMED }.associateBy { it.key }
    private val knownInTunnel = known
    private val observations = mutableListOf<Observation>()
    private val peaks = mutableMapOf<String, PeakTracker>()
    private val corrected = mutableSetOf<String>()

    private var s = 0.0
    private var lastTimeMs = startTimeMs

    /** Incertitude au dernier recalage (entrée ou balise) ; elle grandit ensuite avec la distance parcourue. */
    private var baseVariance = ENTRY_SIGMA_M * ENTRY_SIGMA_M
    private var sinceFixMeters = 0.0
    private val variance: Double
        get() = baseVariance + (DRIFT_RATIO * sinceFixMeters) * (DRIFT_RATIO * sinceFixMeters)

    /** Vrai dès qu'une balise confirmée a recalé la position. */
    var beaconAssisted = false
        private set

    /** Prédiction : la position avance à la vitesse connue ; l'incertitude grandit avec le temps. */
    fun predict(nowMs: Long, speedMps: Double): Double {
        val dt = max(0L, nowMs - lastTimeMs) / MS_PER_SECOND
        lastTimeMs = nowMs
        val step = speedMps * dt
        s = (s + step).coerceIn(0.0, lengthMeters)
        sinceFixMeters += step
        return s
    }

    /** Trame reçue : enregistrée pour l'apprentissage ; au pic d'une balise confirmée, la position est recalée. */
    fun onSighting(sighting: BeaconSighting, speedMps: Double) {
        observations += Observation(sighting.key, sighting.rssi, sighting.timeMs, s)
        val tracker = peaks.getOrPut(sighting.key) { PeakTracker() }
        val peakTime = tracker.add(sighting.rssi, sighting.timeMs) ?: return
        val beacon = confirmed[sighting.key] ?: return
        if (!corrected.add(sighting.key)) return
        // Au pic, le véhicule était à l'abscisse de la balise ; il a avancé depuis.
        val measured = beacon.s + speedMps * (sighting.timeMs - peakTime) / MS_PER_SECOND
        val measureSigma = beacon.sigma + BEACON_EXTRA_SIGMA_M
        val prior = variance
        val gain = prior / (prior + measureSigma * measureSigma)
        s = (s + gain * (measured - s)).coerceIn(0.0, lengthMeters)
        baseVariance = (1 - gain) * prior
        sinceFixMeters = 0.0
        beaconAssisted = true
    }

    /**
     * Fin du passage : recalage sur la vraie distance parcourue (premier GPS fiable après la sortie),
     * placement de chaque balise vue, fusion avec la mémoire. Renvoie les balises à jour pour ce tunnel.
     */
    fun finish(trueExitS: Double, nowMs: Long): List<BeaconRecord> {
        val calibrated = BeaconLearning.calibrate(observations, estimatedExitS = s, trueExitS = trueExitS)
        val byKey = calibrated.groupBy { it.key }
        val existing = knownInTunnel.associateBy { it.key }.toMutableMap()
        byKey.forEach { (key, obs) ->
            val position = BeaconLearning.place(obs) ?: return@forEach
            BeaconLearning.consolidate(existing[key], tunnelKey, key, position, nowMs)?.let { existing[key] = it }
        }
        val updated = BeaconLearning.markMissed(existing.values.toList(), byKey.keys)
        return updated
    }

    val observationCount: Int get() = observations.size

    /** Détecte le pic de puissance d'une balise : la moyenne glissante redescend de 3 dB sous son maximum. */
    private class PeakTracker {
        private val recent = ArrayDeque<Pair<Long, Int>>()
        private var maxSmoothed = Double.NEGATIVE_INFINITY
        private var maxTime = 0L
        private var reported = false

        fun add(rssi: Int, timeMs: Long): Long? {
            recent.addLast(timeMs to rssi)
            while (recent.isNotEmpty() && timeMs - recent.first().first > WINDOW_MS) recent.removeFirst()
            val smoothed = recent.map { it.second }.average()
            if (smoothed > maxSmoothed) {
                maxSmoothed = smoothed
                maxTime = timeMs
            }
            if (!reported && recent.size >= MIN_SAMPLES && smoothed <= maxSmoothed - DROP_DB) {
                reported = true
                return maxTime
            }
            return null
        }
    }

    private companion object {
        const val MS_PER_SECOND = 1000.0
        const val ENTRY_SIGMA_M = 10.0

        /** Dérive d'une estimation à l'aveugle : ~10 % de la distance parcourue sans recalage. */
        const val DRIFT_RATIO = 0.1
        const val BEACON_EXTRA_SIGMA_M = 10.0
        const val WINDOW_MS = 1_000L
        const val MIN_SAMPLES = 2
        const val DROP_DB = 3.0
    }
}
