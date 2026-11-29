package com.masar

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat

/** Vibrations du guidage : une impulsion avant une manœuvre, deux pour une alerte (zone radar, événement). */
object Haptics {
    private const val PULSE_MS = 60L
    private const val GAP_MS = 90L

    fun pulse(context: Context, alert: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.getSystemService(context, VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ContextCompat.getSystemService(context, Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        val effect = if (alert) {
            VibrationEffect.createWaveform(longArrayOf(0, PULSE_MS, GAP_MS, PULSE_MS), -1)
        } else {
            VibrationEffect.createOneShot(PULSE_MS, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        runCatching { vibrator.vibrate(effect) }
    }
}
