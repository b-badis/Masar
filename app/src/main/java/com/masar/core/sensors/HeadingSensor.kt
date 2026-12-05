package com.masar.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.masar.navigation.HeadingFusion

/**
 * Gyroscope du téléphone pendant le guidage : `TYPE_GAME_ROTATION_VECTOR` (gyroscope et accéléromètre, sans la
 * boussole que perturbe la carrosserie). Chaque mesure donne la rotation de la voiture autour de la verticale,
 * transmise à [HeadingFusion]. Sans ce capteur, rien ne se passe. Les mesures restent sur le téléphone.
 */
class HeadingSensor(context: Context, private val fusion: HeadingFusion) {
    private val manager = context.applicationContext.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private var previous: FloatArray? = null
    private var listening = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val current = FloatArray(MATRIX_SIZE)
            SensorManager.getRotationMatrixFromVector(current, event.values)
            val last = previous
            previous = current
            if (last != null) fusion.onTurn(event.timestamp / NANOS_PER_MS, HeadingFusion.yawDelta(last, current))
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        val s = sensor ?: return
        if (listening) return
        previous = null
        listening = manager?.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME) == true
    }

    fun stop() {
        if (!listening) return
        manager?.unregisterListener(listener)
        listening = false
        previous = null
    }

    private companion object {
        const val MATRIX_SIZE = 9
        const val NANOS_PER_MS = 1_000_000L
    }
}
