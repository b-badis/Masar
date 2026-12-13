package com.masar.navigation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.SystemClock
import com.masar.core.crash.DiagnosticLog
import com.masar.data.routing.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Bilan du trajet en cours (compteurs, batterie, fluidité) ; rien ne quitte le téléphone. */
internal class TripDiagnostics(context: Context) {
    private val appContext = context.applicationContext
    private val quality = TripQuality()
    private var running = false

    private var lastFixMs = 0L

    /** Début du guidage : simulé ([scenario]), rejoué ([replayed]) ou réel, itinéraire de [meters]. */
    fun start(scenario: SimulationScenario?, replayed: Boolean, meters: Double) {
        val kind = if (replayed) {
            "rejoué"
        } else if (scenario != null) {
            "simulé"
        } else {
            "réel"
        }
        val km = (meters / M_PER_KM).toInt()
        val (level, charging) = battery()
        quality.start(SystemClock.elapsedRealtime(), level)
        FrameStats.reset()
        running = true
        lastFixMs = 0L
        DiagnosticLog.add(
            "guidage $kind démarré · $km km · batterie ${level ?: "?"} %${if (charging) " (en charge)" else ""}",
        )
    }

    fun onFix(fix: NavigationFix, gyro: Boolean, carSpeed: Boolean) {
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        val gap = now - lastFixMs
        if (lastFixMs > 0 && gap >= GPS_GAP_MS) DiagnosticLog.add("GPS retrouvé après ${gap / MS_PER_S} s")
        lastFixMs = now
        quality.onFix(now, fix, gyro, carSpeed)
    }

    fun onRerouteFailed(reason: String) {
        if (running) DiagnosticLog.add("recalcul impossible : $reason")
    }

    fun onEstimated() {
        if (running) quality.onEstimated()
    }

    fun onReroute(insistent: Boolean) {
        if (!running) return
        quality.onReroute()
        DiagnosticLog.add(if (insistent) "recalcul (rapproché du précédent)" else "recalcul")
    }

    /** Fin du trajet : le bilan (null si trop court ou déjà fait). */
    fun finish(simulated: Boolean): TripQualityReport? {
        if (!running) return null
        running = false
        val (level, charging) = battery()
        DiagnosticLog.flushCounts()
        return quality.report(
            nowMs = SystemClock.elapsedRealtime(),
            epochMs = System.currentTimeMillis(),
            battery = level,
            charging = charging,
            jankPercent = FrameStats.jankPercent(),
            simulated = simulated,
        ).also { report ->
            DiagnosticLog.add(
                "guidage terminé" + report?.let {
                    " · ${it.durationSeconds / SECONDS_PER_MIN} min · ${it.reroutes} recalculs" +
                        " · ${it.signalLosses} pertes GPS"
                }.orEmpty(),
            )
        }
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
        const val GPS_GAP_MS = 5_000L
        const val MS_PER_S = 1_000L
        const val SECONDS_PER_MIN = 60
        const val M_PER_KM = 1_000.0
    }
}

/** Trajet enregistré sur ce téléphone, rejoué [speed] fois plus vite (Réglages › Outils de test). */
class TraceReplay(val points: List<com.masar.data.location.TracePoint>, val speed: Int)

/** Positions d'essai : trajet rejoué, scénario simulé, ou null (vrai GPS). */
internal fun testLocations(scenario: SimulationScenario?, replay: TraceReplay?, route: () -> Route?): Flow<Location>? =
    when {
        replay != null -> replayedLocations(replay)
        scenario != null -> simulatedLocations(scenario, route)
        else -> null
    }

/**
 * Rejoue les positions enregistrées avec leurs écarts de temps (divisés par la vitesse de rejeu). L'horloge des
 * positions suit celle de l'enregistrement : le guidage voit les vraies vitesses, même en accéléré.
 */
internal fun replayedLocations(replay: TraceReplay): Flow<Location> = flow {
    val points = replay.points
    val first = points.firstOrNull() ?: return@flow
    val baseNanos = SystemClock.elapsedRealtimeNanos()
    var previous = first.timeMs
    points.forEach { point ->
        val gap = (point.timeMs - previous).coerceIn(0L, MAX_REPLAY_GAP_MS)
        previous = point.timeMs
        if (gap > 0) delay(gap / replay.speed.coerceAtLeast(1))
        emit(
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = point.latitude
                longitude = point.longitude
                point.accuracy?.let { accuracy = it }
                point.speed?.let { speed = it }
                point.bearing?.let { bearing = it }
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = baseNanos + (point.timeMs - first.timeMs) * NANOS_PER_MILLI
            },
        )
    }
}

private const val MAX_REPLAY_GAP_MS = 60_000L
private const val NANOS_PER_MILLI = 1_000_000L

/**
 * Positions simulées, une par seconde, le long de l'itinéraire en cours ([route] : celui du moteur, qui change
 * après un recalcul). Aucune position quand le scénario coupe le signal (tunnel).
 */
private fun simulatedLocations(scenario: SimulationScenario, route: () -> Route?): Flow<Location> = flow {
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
