package com.masar.navigation

import com.masar.data.location.GpsPacer
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vitesse du compteur de la voiture (Android Auto) : scénarios inventés. */
class CarSpeedTest {

    /** Tunnel de ~1 km : 25 m/s, freinage jusqu'à 8 m/s (bouchon), puis réaccélération. Vitesse à l'instant t (s). */
    private fun speedAt(t: Double): Double = when {
        t < 15 -> 25.0
        t < 25 -> 25.0 - 1.7 * (t - 15)
        t < 45 -> 8.0
        t < 55 -> 8.0 + 1.7 * (t - 45)
        else -> 25.0
    }

    @Test
    fun `tunnel estimate with variable car speed stays within 20 m over 1 km`() {
        val odometer = CarOdometer()
        var truth = 0.0
        var fromCar = 0.0
        val constant = 25.0 // dernière vitesse GPS avant le tunnel
        val stepMs = 100L
        var t = 0L
        var seconds = 0.0
        while (truth < 1_000) {
            t += stepMs
            seconds = t / 1_000.0
            truth += speedAt(seconds - 0.05) * stepMs / 1_000.0
            // La voiture transmet sa vitesse environ 2 fois par seconde.
            if (t % 500 == 0L) odometer.onSpeed(CarSpeed(speedAt(seconds).toFloat(), t))
            // Tour d'estime toutes les secondes, comme le moteur.
            if (t % 1_000 == 0L) fromCar += odometer.take(t) ?: 0.0
        }
        fromCar += odometer.take(t) ?: 0.0
        val constantEstimate = constant * seconds
        assertTrue("compteur : ${abs(fromCar - truth)} m", abs(fromCar - truth) < 20)
        assertTrue("vitesse constante : ${abs(constantEstimate - truth)} m", abs(constantEstimate - truth) > 100)
    }

    @Test
    fun `stale car speed is ignored`() {
        val speed = CarSpeed(12f, elapsedMs = 10_000)
        assertEquals(12f, CarSpeed.fresh(speed, 11_500))
        assertNull(CarSpeed.fresh(speed, 12_500))
        val odometer = CarOdometer()
        odometer.onSpeed(speed)
        assertNull(odometer.take(13_000))
    }

    @Test
    fun `missing car speed keeps the current behaviour`() {
        assertNull(CarSpeed.fresh(null, 1_000))
        assertNull(CarOdometer().take(1_000))
        assertFalse(CarStillness().update(null, 10_000))
        // GPS au rythme d'avant : normal en roulant, sans passage anticipé « à l'arrêt ».
        assertEquals(500L, GpsPacer(500).intervalFor(0f, 0, carStopped = false))
    }

    @Test
    fun `car stopped for more than 3 seconds slows the gps`() {
        val stillness = CarStillness()
        assertFalse(stillness.update(CarSpeed(0f, 1_000), 1_000))
        assertTrue(stillness.update(CarSpeed(0f, 4_500), 4_500))
        assertFalse(stillness.update(CarSpeed(3f, 5_000), 5_000))
        assertEquals(2_000L, GpsPacer(500).intervalFor(0f, 0, carStopped = true))
    }

    @Test
    fun `car speed steadies the filtered speed`() {
        val filter = PositionFilter()
        val origin = com.masar.core.geo.GeoPoint(0.0, 0.0)
        var gpsWorst = 0.0
        var carWorst = 0.0
        val noisy = listOf(9.0, 11.5, 8.2, 12.0, 9.1, 10.8, 8.6, 11.9, 9.4, 10.3)
        listOf(false, true).forEach { useCar ->
            filter.reset()
            noisy.forEachIndexed { i, s ->
                val fix = NavigationFix(
                    position = com.masar.core.geo.GeoPoint(0.0, 10.0 * i / 111_320.0),
                    accuracyMeters = 5f,
                    speedMetersPerSecond = if (useCar) 10f else s.toFloat(),
                    bearingDegrees = 90f,
                    speedAccuracyMps = if (useCar) kotlin.math.sqrt(CarSpeed.VARIANCE).toFloat() else 1.5f,
                )
                val out = filter.update(fix, i * 1_000L)
                if (i > 3) {
                    val error = abs((out.speedMps ?: 0.0) - 10.0)
                    if (useCar) carWorst = maxOf(carWorst, error) else gpsWorst = maxOf(gpsWorst, error)
                }
            }
        }
        assertTrue("compteur $carWorst, GPS $gpsWorst", carWorst < gpsWorst)
        assertEquals(origin, origin)
    }
}
