package com.masar.navigation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.SystemClock
import com.masar.data.routing.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Bilan du trajet en cours (compteurs, batterie, fluidité) ; rien ne quitte le téléphone. */
internal class TripDiagnostics(context: Context) {
    private val appContext = context.applicationContext
    private val quality = TripQuality()
    private var running = false

    fun start() {
        quality.start(SystemClock.elapsedRealtime(), battery().first)
        FrameStats.reset()
        running = true
    }

    fun onFix(fix: NavigationFix, gyro: Boolean, carSpeed: Boolean) {
        if (running) quality.onFix(SystemClock.elapsedRealtime(), fix, gyro, carSpeed)
    }

    fun onEstimated() {
        if (running) quality.onEstimated()
    }

    fun onReroute() {
        if (running) quality.onReroute()
    }

    /** Fin du trajet : le bilan (null si trop court ou déjà fait). */
    fun finish(simulated: Boolean): TripQualityReport? {
        if (!running) return null
        running = false
        val (level, charging) = battery()
        return quality.report(
            nowMs = SystemClock.elapsedRealtime(),
            epochMs = System.currentTimeMillis(),
            battery = level,
            charging = charging,
            jankPercent = FrameStats.jankPercent(),
            simulated = simulated,
        )
    }

    private fun battery(): Pair<Int?, Boolean> {
        val manager = appContext.getSystemService(BatteryManager::class.java)
        val level = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..FULL }
        val status = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        }.getOrNull()
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return level to charging
    }

    private companion object {
        const val FULL = 100
    }
}

/**
 * Positions simulées, une par seconde, le long de l'itinéraire en cours ([route] : celui du moteur, qui change
 * après un recalcul). Aucune position quand le scénario coupe le signal (tunnel).
 */
internal fun simulatedLocations(scenario: SimulationScenario, route: () -> Route?): Flow<Location> = flow {
    val simulator = TripSimulator(scenario)
    while (!simulator.finished) {
        delay(SIMULATION_TICK_MS)
        val fix = route()?.let { simulator.step(it, SIMULATION_TICK_MS / MS_PER_SECOND) }
        if (fix == null || !fix.signal) continue
        emit(
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = fix.position.latitude
                longitude = fix.position.longitude
                accuracy = fix.accuracyMeters
                speed = fix.speedMps.toFloat()
                bearing = fix.bearingDegrees.toFloat()
                speedAccuracyMetersPerSecond = SIMULATED_SPEED_ACCURACY
                bearingAccuracyDegrees = SIMULATED_BEARING_ACCURACY
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
    }
}

private const val SIMULATION_TICK_MS = 1_000L
private const val MS_PER_SECOND = 1_000.0
private const val SIMULATED_SPEED_ACCURACY = 0.3f
private const val SIMULATED_BEARING_ACCURACY = 3f
