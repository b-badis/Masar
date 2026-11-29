package com.masar

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat

/** Sens de la vibration : reconnaissable sans regarder l'écran ni entendre la voix. */
enum class HapticKind { LEFT, RIGHT, STRAIGHT, ARRIVE, ALERT }

/**
 * Vibrations du guidage, différentes selon la manœuvre : 1 impulsion à gauche, 2 à droite, une très courte
 * tout droit, une longue à l'arrivée, 3 rapides pour une alerte (zone radar, événement).
 */
object Haptics {
    private const val ARRIVE_MS = 400L
    private const val SHORT_MS = 30L

    /** Motif (attente, vibration, attente, vibration…) en millisecondes. */
    fun pattern(kind: HapticKind): LongArray = when (kind) {
        HapticKind.LEFT -> longArrayOf(0, PULSE_MS)
        HapticKind.RIGHT -> longArrayOf(0, PULSE_MS, GAP_MS, PULSE_MS)
        HapticKind.STRAIGHT -> longArrayOf(0, SHORT_MS)
        HapticKind.ARRIVE -> longArrayOf(0, ARRIVE_MS)
        HapticKind.ALERT -> longArrayOf(0, PULSE_MS, GAP_MS, PULSE_MS, GAP_MS, PULSE_MS)
    }

    fun kindFor(type: com.masar.data.routing.ManeuverType): HapticKind = when {
        type == com.masar.data.routing.ManeuverType.DESTINATION -> HapticKind.ARRIVE
        type.name.contains("LEFT") || type == com.masar.data.routing.ManeuverType.UTURN -> HapticKind.LEFT
        type.name.contains("RIGHT") -> HapticKind.RIGHT
        else -> HapticKind.STRAIGHT
    }

    fun vibrate(context: Context, kind: HapticKind) {
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching { vibrator.vibrate(VibrationEffect.createWaveform(pattern(kind), -1)) }
    }

    private fun vibrator(context: Context): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.getSystemService(context, VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        ContextCompat.getSystemService(context, Vibrator::class.java)
    }

    private const val PULSE_MS = 60L
    private const val GAP_MS = 90L
}
