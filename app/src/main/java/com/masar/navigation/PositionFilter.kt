package com.masar.navigation

import com.masar.core.geo.GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Filtre de Kalman à vitesse constante (logique pure, testée) : lisse les positions GPS en pesant chacune
 * selon sa précision annoncée, et combine la vitesse Doppler du GPS. Une position aberrante isolée
 * (rebond sur un immeuble) ne fait plus sauter la flèche ; une vraie position est suivie en une à deux mesures.
 */
class PositionFilter(
    /** Variation de vitesse plausible en voiture (m/s²) : plus grand, le filtre suit plus vite. */
    private val accelerationNoise: Double = 3.0,
) {
    private var origin: GeoPoint? = null
    private var lastMs = 0L
    private val east = Axis()
    private val north = Axis()

    fun reset() {
        origin = null
    }

    /** Ajoute une mesure ; renvoie la position filtrée, sa vitesse (m/s) et son cap (null à l'arrêt). */
    fun update(fix: NavigationFix, timeMs: Long): Filtered {
        val start = origin
        val accuracy = fix.accuracyMeters.toDouble().coerceIn(MIN_ACCURACY_M, MAX_ACCURACY_M)
        if (start == null || timeMs <= lastMs) {
            origin = fix.position
            lastMs = timeMs
            east.init(0.0, accuracy)
            north.init(0.0, accuracy)
            fix.velocity()?.let { (ve, vn) ->
                east.v = ve
                north.v = vn
            }
            return Filtered(fix.position, fix.speedMetersPerSecond?.toDouble(), fix.bearingDegrees)
        }
        val dt = ((timeMs - lastMs) / MS_PER_SECOND).coerceAtMost(MAX_DT_S)
        lastMs = timeMs
        val (x, y) = toLocal(start, fix.position)
        // Saut énorme (nouvelle source, sortie de tunnel) : on repart de la mesure plutôt que de la lisser.
        if (hypot(x - east.p - east.v * dt, y - north.p - north.v * dt) > RESET_DISTANCE_M) {
            origin = null
            return update(fix, timeMs)
        }
        val q = accelerationNoise * accelerationNoise
        east.predict(dt, q)
        north.predict(dt, q)
        east.correctPosition(x, accuracy * accuracy)
        north.correctPosition(y, accuracy * accuracy)
        fix.velocity()?.let { (ve, vn) ->
            val variance = fix.velocityVariance()
            east.correctVelocity(ve, variance)
            north.correctVelocity(vn, variance)
        }
        val speed = hypot(east.v, north.v)
        val bearing = if (speed >= MIN_HEADING_MPS) {
            ((Math.toDegrees(atan2(east.v, north.v)) + FULL_CIRCLE) % FULL_CIRCLE).toFloat()
        } else {
            fix.bearingDegrees
        }
        return Filtered(toGeo(start, east.p, north.p), speed, bearing)
    }

    data class Filtered(val position: GeoPoint, val speedMps: Double?, val bearingDegrees: Float?)

    /** Un axe (est ou nord) : position, vitesse et leur covariance 2×2. */
    private class Axis {
        var p = 0.0
        var v = 0.0
        private var pp = 0.0
        private var pv = 0.0
        private var vv = 0.0

        fun init(position: Double, accuracy: Double) {
            p = position
            v = 0.0
            pp = accuracy * accuracy
            pv = 0.0
            vv = INITIAL_SPEED_VARIANCE
        }

        fun predict(dt: Double, q: Double) {
            p += v * dt
            val dt2 = dt * dt
            // Bruit de processus d'une accélération aléatoire : Q = q·[[dt⁴/4, dt³/2], [dt³/2, dt²]].
            pp += dt * (2 * pv + dt * vv) + q * dt2 * dt2 * QUARTER
            pv += dt * vv + q * dt2 * dt * HALF
            vv += q * dt2
        }

        fun correctPosition(measured: Double, variance: Double) {
            val s = pp + variance
            val kp = pp / s
            val kv = pv / s
            val innovation = measured - p
            p += kp * innovation
            v += kv * innovation
            val newPp = (1 - kp) * pp
            val newPv = (1 - kp) * pv
            vv -= kv * pv
            pp = newPp
            pv = newPv
        }

        fun correctVelocity(measured: Double, variance: Double) {
            val s = vv + variance
            val kp = pv / s
            val kv = vv / s
            val innovation = measured - v
            p += kp * innovation
            v += kv * innovation
            pp -= kp * pv
            val newPv = (1 - kv) * pv
            vv = (1 - kv) * vv
            pv = newPv
        }
    }

    private companion object {
        const val MS_PER_SECOND = 1_000.0
        const val QUARTER = 0.25
        const val HALF = 0.5
        const val STILL_MPS = 0.5
        const val MAX_DT_S = 5.0
        const val MIN_ACCURACY_M = 3.0
        const val MAX_ACCURACY_M = 100.0
        const val RESET_DISTANCE_M = 150.0
        const val DOPPLER_SIGMA = 0.5
        const val DOPPLER_VARIANCE = DOPPLER_SIGMA * DOPPLER_SIGMA

        /** Compteur de la voiture (Android Auto) : la mesure de vitesse la plus sûre. */
        const val MIN_VELOCITY_VARIANCE = CarSpeed.VARIANCE
        const val INITIAL_SPEED_VARIANCE = 100.0
        const val MIN_HEADING_MPS = 2.0
        const val FULL_CIRCLE = 360.0
        const val METERS_PER_DEGREE = 111_320.0

        /**
         * Confiance dans la vitesse du GPS : son incertitude annoncée (vitesse et cap) quand il la donne.
         * Un cap incertain à grande vitesse fausse beaucoup la direction du mouvement.
         */
        fun NavigationFix.velocityVariance(): Double {
            val speedAcc = speedAccuracyMps?.toDouble()
            val bearingAcc = bearingAccuracyDegrees?.toDouble()
            if (speedAcc == null && bearingAcc == null) return DOPPLER_VARIANCE
            val speed = speedMetersPerSecond?.toDouble() ?: 0.0
            val along = speedAcc ?: DOPPLER_SIGMA
            val across = speed * Math.toRadians(bearingAcc ?: 0.0)
            return (along * along + across * across).coerceAtLeast(MIN_VELOCITY_VARIANCE)
        }

        fun NavigationFix.velocity(): Pair<Double, Double>? {
            val speed = speedMetersPerSecond?.toDouble() ?: return null
            val bearing = bearingDegrees?.toDouble() ?: return if (speed < STILL_MPS) 0.0 to 0.0 else null
            val rad = Math.toRadians(bearing)
            return speed * sin(rad) to speed * cos(rad)
        }

        fun toLocal(origin: GeoPoint, point: GeoPoint): Pair<Double, Double> {
            val x = (point.longitude - origin.longitude) * METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude))
            val y = (point.latitude - origin.latitude) * METERS_PER_DEGREE
            return x to y
        }

        fun toGeo(origin: GeoPoint, x: Double, y: Double) = GeoPoint(
            latitude = origin.latitude + y / METERS_PER_DEGREE,
            longitude = origin.longitude + x / (METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude))),
        )
    }
}
