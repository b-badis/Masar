package com.masar.navigation

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import kotlinx.serialization.Serializable

/**
 * Bilan d'un trajet, gardé sur le téléphone seulement (ni envoyé ni partagé sans action de l'utilisateur) :
 * précision du GPS, coupures, recalculs, apport du gyroscope et de la voiture, saccades, batterie.
 */
@Serializable
data class TripQualityReport(
    val endedEpochMs: Long,
    val durationSeconds: Int,
    val distanceMeters: Int,
    val meanAccuracyMeters: Float,
    val signalLosses: Int,
    val longestLossSeconds: Int,
    val estimatedSeconds: Int,
    val reroutes: Int,
    val gyroPercent: Int,
    val carSpeedPercent: Int,
    /** Images de la carte trop lentes (%), null si non mesuré. */
    val jankPercent: Float? = null,
    /** Batterie consommée par heure (%), null si le téléphone chargeait. */
    val batteryPerHour: Float? = null,
    val simulated: Boolean = false,
)

/** Compteurs d'un trajet en cours (logique pure, testée). */
class TripQuality {
    private var startMs = 0L
    private var lastFixMs: Long? = null
    private var lastPosition: GeoPoint? = null
    private var fixes = 0
    private var accuracySum = 0.0
    private var distance = 0.0
    private var losses = 0
    private var longestLossMs = 0L
    private var estimated = 0
    private var reroutes = 0
    private var gyroFixes = 0
    private var carFixes = 0
    private var startBattery: Int? = null

    fun start(nowMs: Long, battery: Int?) {
        startMs = nowMs
        lastFixMs = null
        lastPosition = null
        fixes = 0
        accuracySum = 0.0
        distance = 0.0
        losses = 0
        longestLossMs = 0
        estimated = 0
        reroutes = 0
        gyroFixes = 0
        carFixes = 0
        startBattery = battery
    }

    fun onFix(nowMs: Long, fix: NavigationFix, gyro: Boolean, carSpeed: Boolean) {
        lastFixMs?.let { last ->
            val gap = nowMs - last
            if (gap >= LOSS_MS) {
                losses++
                longestLossMs = maxOf(longestLossMs, gap)
            }
        }
        lastFixMs = nowMs
        fixes++
        accuracySum += fix.accuracyMeters.coerceAtMost(MAX_COUNTED_ACCURACY)
        if (gyro) gyroFixes++
        if (carSpeed) carFixes++
        if (fix.accuracyMeters <= RELIABLE_M) {
            lastPosition?.let { distance += GeoMath.distanceMeters(it, fix.position) }
            lastPosition = fix.position
        }
    }

    fun onEstimated() {
        estimated++
    }

    fun onReroute() {
        reroutes++
    }

    /** Bilan, ou null pour un trajet trop court (moins d'une minute) pour dire quoi que ce soit. */
    fun report(
        nowMs: Long,
        epochMs: Long,
        battery: Int?,
        charging: Boolean,
        jankPercent: Float?,
        simulated: Boolean,
    ): TripQualityReport? {
        val durationMs = nowMs - startMs
        if (durationMs < MIN_DURATION_MS || fixes == 0) return null
        val hours = durationMs / MS_PER_HOUR
        val used = startBattery?.let { start -> battery?.let { start - it } }
        return TripQualityReport(
            endedEpochMs = epochMs,
            durationSeconds = (durationMs / MS_PER_SECOND).toInt(),
            distanceMeters = distance.toInt(),
            meanAccuracyMeters = (accuracySum / fixes).toFloat(),
            signalLosses = losses,
            longestLossSeconds = (longestLossMs / MS_PER_SECOND).toInt(),
            estimatedSeconds = estimated,
            reroutes = reroutes,
            gyroPercent = gyroFixes * PERCENT / fixes,
            carSpeedPercent = carFixes * PERCENT / fixes,
            jankPercent = jankPercent,
            batteryPerHour = used?.takeIf { !charging && it >= 0 && hours >= MIN_BATTERY_HOURS }
                ?.let { (it / hours).toFloat() },
            simulated = simulated,
        )
    }

    private companion object {
        const val LOSS_MS = 5_000L
        const val MIN_DURATION_MS = 60_000L
        const val MS_PER_SECOND = 1_000L
        const val MS_PER_HOUR = 3_600_000.0
        const val MIN_BATTERY_HOURS = 0.1
        const val PERCENT = 100
        const val RELIABLE_M = 20f
        const val MAX_COUNTED_ACCURACY = 100f
    }
}

/**
 * Images affichées et images trop lentes (comptées par l'activité) : la fluidité réelle de la carte pendant
 * le trajet, sur le téléphone de l'utilisateur.
 */
object FrameStats {
    @Volatile private var frames = 0L

    @Volatile private var janky = 0L

    fun record(isJank: Boolean) {
        frames++
        if (isJank) janky++
    }

    fun reset() {
        frames = 0
        janky = 0
    }

    /** Part d'images trop lentes (%), ou null si trop peu d'images mesurées. */
    fun jankPercent(): Float? = if (frames < MIN_FRAMES) null else janky * PERCENT / frames.toFloat()

    private const val MIN_FRAMES = 100
    private const val PERCENT = 100f
}
