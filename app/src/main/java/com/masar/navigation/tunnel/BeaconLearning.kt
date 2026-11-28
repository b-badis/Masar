package com.masar.navigation.tunnel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Observation brute pendant un passage : balise, puissance, instant, abscisse estimée à ce moment. */
data class Observation(val key: String, val rssi: Int, val timeMs: Long, val estimatedS: Double)

/**
 * Apprentissage des balises (logique pure, testée unitairement), d'après le plan « Positionnement dans les
 * tunnels avec mémorisation des balises » : recalage à la sortie, placement au pic de RSSI, fusion pondérée
 * par 1/σ², confirmation après 3 passages concordants, rejet des mesures incohérentes, gestion des disparitions.
 */
object BeaconLearning {

    const val MEASURE_SIGMA_M = 20.0
    private const val AGREEMENT_M = 15.0
    private const val CONFIRM_AFTER = 3
    private const val REJECT_SIGMAS = 3.0
    private const val MIN_REJECT_M = 15.0
    private const val MIN_SIGMA_M = 3.0
    private const val GONE_AFTER_MISSES = 3
    private const val MIN_SCALE = 0.5
    private const val MAX_SCALE = 2.0
    private const val SMOOTHING_WINDOW_MS = 1_000L
    private const val MIN_PEAK_OBSERVATIONS = 3
    private const val RSSI_FLOOR = 100

    /** Recalage à la sortie : on étire ou comprime toutes les abscisses pour que l'estimation tombe juste. */
    fun calibrate(observations: List<Observation>, estimatedExitS: Double, trueExitS: Double): List<Observation> {
        if (estimatedExitS <= 0.0 || trueExitS <= 0.0) return observations
        val scale = (trueExitS / estimatedExitS).coerceIn(MIN_SCALE, MAX_SCALE)
        return observations.map { it.copy(estimatedS = it.estimatedS * scale) }
    }

    /**
     * Position d'une balise sur un passage : abscisse au pic du RSSI lissé (~1 s) ; sans pic net
     * (peu de trames), moyenne des abscisses pondérée par la puissance reçue.
     */
    fun place(observations: List<Observation>): Double? {
        if (observations.isEmpty()) return null
        val sorted = observations.sortedBy { it.timeMs }
        if (sorted.size < MIN_PEAK_OBSERVATIONS) {
            val weights = sorted.map { (it.rssi + RSSI_FLOOR).coerceAtLeast(1).toDouble() }
            return sorted.zip(weights).sumOf { (o, w) -> o.estimatedS * w } / weights.sum()
        }
        val smoothed = sorted.map { center ->
            sorted.filter { abs(it.timeMs - center.timeMs) <= SMOOTHING_WINDOW_MS / 2 }.map { it.rssi }.average()
        }
        val peak = smoothed.indices.maxBy { smoothed[it] }
        return sorted[peak].estimatedS
    }

    /** Fusion d'une nouvelle mesure avec la balise connue ; null pour une mesure rejetée. */
    fun consolidate(
        existing: BeaconRecord?,
        tunnelKey: String,
        key: String,
        measuredS: Double,
        nowMs: Long,
        measureSigma: Double = MEASURE_SIGMA_M,
    ): BeaconRecord? {
        if (existing == null || existing.status == BeaconStatus.GONE) {
            return BeaconRecord(tunnelKey, key, measuredS, measureSigma, 1, 1, BeaconStatus.CANDIDATE, nowMs)
        }
        val gap = abs(measuredS - existing.s)
        if (existing.passes >= 2 && gap > max(REJECT_SIGMAS * existing.sigma, MIN_REJECT_M)) return null
        val w1 = 1 / (existing.sigma * existing.sigma)
        val w2 = 1 / (measureSigma * measureSigma)
        val s = (existing.s * w1 + measuredS * w2) / (w1 + w2)
        val sigma = sqrt(1 / (w1 + w2)).coerceAtLeast(MIN_SIGMA_M)
        val agreements = if (gap <= AGREEMENT_M) existing.agreements + 1 else existing.agreements
        val status = if (agreements >= CONFIRM_AFTER) BeaconStatus.CONFIRMED else existing.status
        return existing.copy(
            s = s,
            sigma = sigma,
            agreements = agreements,
            passes = existing.passes + 1,
            status = status,
            lastSeenMs = nowMs,
            missed = 0,
        )
    }

    /**
     * Après un passage : une balise connue non vue, alors que d'autres balises du même tunnel l'ont été,
     * compte un passage manqué ; au bout de 3, elle est considérée disparue (pile vide, remplacement).
     */
    fun markMissed(known: List<BeaconRecord>, seenKeys: Set<String>): List<BeaconRecord> {
        if (seenKeys.isEmpty()) return known
        return known.map { record ->
            when {
                record.key in seenKeys -> record
                record.status == BeaconStatus.GONE -> record
                record.missed + 1 >= GONE_AFTER_MISSES -> record.copy(
                    missed = record.missed + 1,
                    status = BeaconStatus.GONE,
                )
                else -> record.copy(missed = record.missed + 1)
            }
        }
    }
}
