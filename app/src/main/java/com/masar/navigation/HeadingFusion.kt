package com.masar.navigation

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cap de la voiture par le gyroscope, recalé sur le GPS (logique pure, testée, sans Android).
 *
 * Le capteur donne seulement de combien la voiture tourne ([onTurn]) ; le cap qu'il en déduit a une origine
 * arbitraire (et dépend du support). Tant que le GPS est fiable (vitesse, précision, cap précis), on mesure
 * l'écart moyen entre les deux ; ensuite, à l'arrêt, au pas ou dans un tunnel, le cap affiché est celui du
 * capteur corrigé de cet écart. Sans recalage depuis 60 s, la dérive le rend inconnu.
 * Un téléphone tourné à la main (rotation rapide sans virage vu par le GPS) remet le recalage à zéro.
 */
class HeadingFusion {
    /** Cap du capteur (degrés, origine arbitraire), cumul des rotations. */
    private var sensorHeading = 0.0
    private var hasSensor = false

    /** Écart moyen (cap GPS − cap capteur), en moyenne circulaire glissante. */
    private var offsetSin = 0.0
    private var offsetCos = 0.0
    private var calibratedAtMs: Long? = null

    private var lastTurnMs: Long? = null
    private var fastSinceMs: Long? = null
    private var fastRotation = 0.0

    /** Rotation rapide en cours d'examen : vrai virage (le GPS le confirmera) ou téléphone bougé ? */
    private var suspect = false
    private var suspectRotation = 0.0
    private var lastGpsBearing: Double? = null
    private var suspectFromBearing: Double? = null

    @Synchronized
    fun reset() {
        sensorHeading = 0.0
        hasSensor = false
        resetCalibration()
        lastTurnMs = null
        fastSinceMs = null
        suspect = false
        lastGpsBearing = null
    }

    /** Rotation du téléphone autour de la verticale depuis la mesure précédente (degrés, sens horaire). */
    @Synchronized
    fun onTurn(timeMs: Long, deltaDegrees: Double) {
        hasSensor = true
        sensorHeading = normalize(sensorHeading + deltaDegrees)
        val previous = lastTurnMs
        lastTurnMs = timeMs
        if (previous == null || timeMs <= previous) return
        val rate = abs(deltaDegrees) * MS_PER_SECOND / (timeMs - previous)
        if (suspect) suspectRotation += deltaDegrees
        if (rate < HAND_RATE_DEG_S) {
            fastSinceMs = null
            fastRotation = 0.0
            return
        }
        val since = fastSinceMs ?: previous.also {
            fastSinceMs = it
            fastRotation = 0.0
            suspectFromBearing = lastGpsBearing
        }
        fastRotation += deltaDegrees
        if (!suspect && timeMs - since > HAND_MIN_MS) {
            // Plus de 60°/s pendant 0,3 s : rare en voiture. Cap masqué jusqu'à ce que le GPS tranche.
            suspect = true
            suspectRotation = fastRotation
        }
    }

    /** Position GPS : recalage seulement quand elle est sûre (en roulant, précise, cap précis). */
    @Synchronized
    fun onGps(
        timeMs: Long,
        speedMps: Float?,
        accuracyMeters: Float,
        bearingDegrees: Float?,
        bearingAccuracyDegrees: Float?,
    ) {
        val bearing = bearingDegrees ?: return
        val reliable = (speedMps ?: 0f) > CALIBRATION_MIN_MPS &&
            accuracyMeters < CALIBRATION_MAX_ACCURACY_M &&
            (bearingAccuracyDegrees ?: Float.MAX_VALUE) < CALIBRATION_MAX_BEARING_ERROR
        if (!reliable) return
        if (suspect) {
            // Le GPS a-t-il vu la voiture tourner d'autant ? Sinon, le téléphone a été bougé à la main ou dans
            // le support : l'ancien écart ne vaut plus rien.
            val from = suspectFromBearing
            val gpsTurn = if (from == null) 0.0 else angleBetween(from, bearing.toDouble())
            if (gpsTurn < abs(suspectRotation) * CONFIRMED_SHARE) resetCalibration()
            suspect = false
            fastSinceMs = null
            fastRotation = 0.0
        }
        lastGpsBearing = bearing.toDouble()
        if (!hasSensor) return
        val offset = Math.toRadians(bearing - sensorHeading)
        if (calibratedAtMs == null) {
            offsetSin = sin(offset)
            offsetCos = cos(offset)
        } else {
            offsetSin += OFFSET_SMOOTHING * (sin(offset) - offsetSin)
            offsetCos += OFFSET_SMOOTHING * (cos(offset) - offsetCos)
        }
        calibratedAtMs = timeMs
    }

    /** Cap fusionné (degrés, 0 = nord), ou null : pas de capteur, jamais recalé, ou recalage trop ancien. */
    @Synchronized
    fun heading(nowMs: Long): Float? {
        val calibrated = calibratedAtMs ?: return null
        if (!hasSensor || suspect || nowMs - calibrated > MAX_UNCALIBRATED_MS) return null
        val offset = Math.toDegrees(atan2(offsetSin, offsetCos))
        return normalize(sensorHeading + offset).toFloat()
    }

    private fun resetCalibration() {
        calibratedAtMs = null
        offsetSin = 0.0
        offsetCos = 0.0
    }

    companion object {
        private const val MS_PER_SECOND = 1_000.0
        private const val FULL_CIRCLE = 360.0
        const val CALIBRATION_MIN_MPS = 8f
        const val CALIBRATION_MAX_ACCURACY_M = 10f
        const val CALIBRATION_MAX_BEARING_ERROR = 10f
        const val MAX_UNCALIBRATED_MS = 60_000L
        private const val OFFSET_SMOOTHING = 0.2
        private const val HAND_RATE_DEG_S = 60.0
        private const val HAND_MIN_MS = 300L
        private const val CONFIRMED_SHARE = 0.5

        fun normalize(degrees: Double): Double = ((degrees % FULL_CIRCLE) + FULL_CIRCLE) % FULL_CIRCLE

        fun angleBetween(a: Double, b: Double): Double {
            val d = abs(a - b) % FULL_CIRCLE
            return if (d > FULL_CIRCLE / 2) FULL_CIRCLE - d else d
        }

        /**
         * Rotation autour de la verticale entre deux orientations du téléphone (matrices 3×3 ligne par ligne,
         * repère téléphone → repère terrestre, comme `SensorManager.getRotationMatrixFromVector`). Le résultat
         * ne dépend pas de la façon dont le téléphone est posé. Degrés, sens horaire vu du dessus (comme un cap).
         */
        @Suppress("MagicNumber") // Indices d'une matrice 3×3.
        fun yawDelta(previous: FloatArray, current: FloatArray): Double {
            // ΔR = R₂·R₁ᵀ : rotation dans le repère terrestre ; on garde sa composante autour de l'axe vertical.
            fun d(i: Int, j: Int): Double = (0..2).sumOf { k -> current[i * 3 + k].toDouble() * previous[j * 3 + k] }
            val ccw = atan2(d(1, 0) - d(0, 1), d(0, 0) + d(1, 1))
            return -Math.toDegrees(ccw)
        }
    }
}

/**
 * Doute sur la position estimée dans un tunnel (logique pure) : juste après un embranchement du tracé, si le
 * gyroscope indique un cap écarté de plus de 35° de la route pendant plus de 3 s, la voiture a sans doute pris
 * l'autre branche. Rien n'est recalculé : on attend la première position GPS fiable.
 */
class BranchDoubt {
    private var divergingSinceMs: Long? = null
    var uncertain: Boolean = false
        private set

    fun reset() {
        divergingSinceMs = null
        uncertain = false
    }

    fun update(nowMs: Long, fusedHeading: Float?, roadBearing: Float?, nearBranch: Boolean): Boolean {
        if (uncertain) return true
        val diverging = fusedHeading != null &&
            roadBearing != null &&
            nearBranch &&
            HeadingFusion.angleBetween(fusedHeading.toDouble(), roadBearing.toDouble()) > DIVERGING_DEGREES
        if (!diverging) {
            divergingSinceMs = null
            return false
        }
        val since = divergingSinceMs ?: nowMs.also { divergingSinceMs = it }
        uncertain = nowMs - since > DIVERGING_MS
        return uncertain
    }

    private companion object {
        const val DIVERGING_DEGREES = 35.0
        const val DIVERGING_MS = 3_000L
    }
}
