package com.masar.navigation

import android.content.Context
import android.os.SystemClock
import com.masar.core.sensors.HeadingSensor
import com.masar.data.location.LocationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Gyroscope du téléphone et compteur de la voiture (Android Auto) au service du guidage. Actifs seulement
 * pendant un trajet ([start] / [stop]). Sans capteur ni voiture, tout se comporte comme avec le GPS seul.
 */
internal class NavigationSensors(context: Context, private val carSpeed: StateFlow<CarSpeed?>) {
    private val fusion = HeadingFusion()
    private val headingSensor = HeadingSensor(context, fusion)
    private val branchDoubt = BranchDoubt()
    private val odometer = CarOdometer()
    private val stillness = CarStillness()

    fun start(scope: CoroutineScope) {
        fusion.reset()
        odometer.reset()
        branchDoubt.reset()
        headingSensor.start()
        scope.launch { carSpeed.collect { speed -> speed?.let(odometer::onSpeed) } }
    }

    fun stop() {
        headingSensor.stop()
        fusion.reset()
        LocationRepository.carStopped = false
    }

    /**
     * Le cap du GPS recale le gyroscope ; la vitesse de la voiture (récente) remplace le Doppler du GPS, avec le
     * cap du GPS ou, à défaut, celui du gyroscope. Sans capteur ni Android Auto, la position est inchangée.
     */
    fun enrich(raw: NavigationFix, timeMs: Long): NavigationFix {
        fusion.onGps(
            timeMs,
            raw.speedMetersPerSecond,
            raw.accuracyMeters,
            raw.bearingDegrees,
            raw.bearingAccuracyDegrees,
        )
        val fused = fusion.heading(timeMs)
        if (raw.accuracyMeters <= RELIABLE_ACCURACY_M) branchDoubt.reset()
        val car = CarSpeed.fresh(carSpeed.value, SystemClock.elapsedRealtime())
            ?: return raw.copy(fusedBearingDegrees = fused)
        return raw.copy(
            speedMetersPerSecond = car,
            speedAccuracyMps = kotlin.math.sqrt(CarSpeed.VARIANCE).toFloat(),
            bearingDegrees = raw.bearingDegrees ?: fused,
            fusedBearingDegrees = fused,
        )
    }

    /** Tour d'estime (chaque seconde) : arrêt franc de la voiture, et distance qu'elle a parcourue depuis. */
    fun tick(nowMs: Long): Double? {
        LocationRepository.carStopped = stillness.update(carSpeed.value, nowMs)
        return odometer.take(nowMs)
    }

    fun hasCarSpeed(nowMs: Long): Boolean = CarSpeed.fresh(carSpeed.value, nowMs) != null

    /** Vitesse de la voiture si elle la transmet, sinon [gpsSpeed]. */
    fun speed(nowMs: Long, gpsSpeed: Double): Double = CarSpeed.fresh(carSpeed.value, nowMs)?.toDouble() ?: gpsSpeed

    /** Estimation douteuse : juste après un embranchement, le gyroscope montre un cap écarté de la route. */
    fun isUncertain(nowMs: Long, tracker: RouteProgressTracker, along: Double): Boolean = branchDoubt.update(
        nowMs,
        fusion.heading(nowMs),
        tracker.roadBearingAt(along),
        tracker.isNearBranch(along),
    )

    private companion object {
        const val RELIABLE_ACCURACY_M = 20f
    }
}
