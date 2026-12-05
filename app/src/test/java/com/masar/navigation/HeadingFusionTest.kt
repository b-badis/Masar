package com.masar.navigation

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gyroscope recalé sur le GPS : scénarios inventés, sans aucune donnée réelle. */
class HeadingFusionTest {

    private fun gap(a: Float?, b: Double): Double = HeadingFusion.angleBetween(a!!.toDouble(), b)

    /** Roule tout droit cap [heading] avec un GPS fiable pendant [seconds] (un tour de capteur à 50 Hz). */
    private fun HeadingFusion.calibrate(fromMs: Long, seconds: Int, heading: Double): Long {
        var t = fromMs
        repeat(seconds * SENSOR_HZ) { i ->
            t += SENSOR_STEP_MS
            onTurn(t, 0.0)
            if (i % SENSOR_HZ == 0) onGps(t, 15f, 4f, heading.toFloat(), 2f)
        }
        return t
    }

    /** Virage régulier de [degrees] en [seconds], sans GPS. */
    private fun HeadingFusion.turn(fromMs: Long, degrees: Double, seconds: Double): Long {
        val steps = (seconds * SENSOR_HZ).toInt()
        var t = fromMs
        repeat(steps) {
            t += SENSOR_STEP_MS
            onTurn(t, degrees / steps)
        }
        return t
    }

    @Test
    fun `mount rotated 30 degrees is calibrated on the gps`() {
        val fusion = HeadingFusion()
        // Le capteur part de 30° (support tourné) : la voiture va plein est (90°) d'après le GPS.
        fusion.onTurn(0, 30.0)
        val t = fusion.calibrate(0, 5, 90.0)
        assertEquals(0.0, gap(fusion.heading(t), 90.0), 0.5)
    }

    @Test
    fun `a 90 degree turn without gps is followed within 5 degrees`() {
        val fusion = HeadingFusion()
        fusion.onTurn(0, 123.0) // origine arbitraire du capteur
        var t = fusion.calibrate(0, 5, 0.0)
        t = fusion.turn(t, 90.0, 4.0)
        assertTrue("cap ${fusion.heading(t)}", gap(fusion.heading(t), 90.0) <= 5.0)
    }

    @Test
    fun `phone moved by hand is ignored`() {
        val fusion = HeadingFusion()
        var t = fusion.calibrate(0, 5, 180.0)
        // Rotation de 120° en 0,5 s, la voiture roule toujours tout droit : pas de cap faux affiché.
        t = fusion.turn(t, 120.0, 0.5)
        assertNull(fusion.heading(t))
        // Le GPS suivant recale aussitôt, avec la nouvelle position du téléphone.
        t = fusion.calibrate(t, 3, 180.0)
        assertEquals(0.0, gap(fusion.heading(t), 180.0), 0.5)
    }

    @Test
    fun `a sharp real turn seen by the gps keeps the calibration`() {
        val fusion = HeadingFusion()
        var t = fusion.calibrate(0, 5, 0.0)
        // Rond-point serré : 70°/s, mais le GPS voit aussi la voiture tourner.
        repeat(SENSOR_HZ) { i ->
            t += SENSOR_STEP_MS
            fusion.onTurn(t, 70.0 / SENSOR_HZ)
            if (i % 10 == 0) fusion.onGps(t, 9f, 4f, (70.0 * i / SENSOR_HZ).toFloat(), 3f)
        }
        assertNotNull(fusion.heading(t))
    }

    @Test
    fun `heading becomes unknown after 60 seconds without calibration`() {
        val fusion = HeadingFusion()
        var t = fusion.calibrate(0, 5, 45.0)
        t = fusion.turn(t, 0.0, 59.0)
        assertNotNull(fusion.heading(t))
        t = fusion.turn(t, 0.0, 2.0)
        assertNull(fusion.heading(t))
    }

    @Test
    fun `without the sensor the behaviour is unchanged`() {
        val fusion = HeadingFusion()
        fusion.onGps(1_000, 15f, 4f, 90f, 2f)
        assertNull(fusion.heading(1_000))
        // Le suivi prend alors le cap du GPS, comme avant.
        val tracker = RouteProgressTracker(TestRoutes.route)
        val fix = TestRoutes.fix(0.0005, 0.004, speedKmh = 10f).copy(bearingDegrees = 30f)
        assertEquals(30f, tracker.update(fix).bearingDegrees)
    }

    @Test
    fun `fused heading points the arrow when the gps heading is missing at low speed`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val fix = TestRoutes.fix(0.0005, 0.004, speedKmh = 5f).copy(bearingDegrees = null, fusedBearingDegrees = 200f)
        assertEquals(200f, tracker.update(fix).bearingDegrees)
    }

    @Test
    fun `yaw delta does not depend on how the phone is mounted`() {
        // Téléphone incliné de 60° vers l'avant (support), puis voiture qui tourne de 20° à droite.
        val tilt = rotationX(Math.toRadians(60.0))
        val before = tilt
        val after = multiply(rotationZ(Math.toRadians(-20.0)), tilt)
        assertEquals(20.0, HeadingFusion.yawDelta(before, after), 0.01)
    }

    @Test
    fun `branch doubt needs 3 seconds of divergence near a branch`() {
        val doubt = BranchDoubt()
        assertTrue(!doubt.update(0, 140f, 90f, nearBranch = true))
        assertTrue(!doubt.update(2_000, 140f, 90f, nearBranch = true))
        assertTrue(doubt.update(3_500, 140f, 90f, nearBranch = true))
        val far = BranchDoubt()
        assertTrue(!far.update(0, 140f, 90f, nearBranch = false))
        assertTrue(!far.update(5_000, 140f, 90f, nearBranch = false))
    }

    private fun rotationX(a: Double) = floatArrayOf(
        1f, 0f, 0f,
        0f, cos(a).toFloat(), -sin(a).toFloat(),
        0f, sin(a).toFloat(), cos(a).toFloat(),
    )

    private fun rotationZ(a: Double) = floatArrayOf(
        cos(a).toFloat(), -sin(a).toFloat(), 0f,
        sin(a).toFloat(), cos(a).toFloat(), 0f,
        0f, 0f, 1f,
    )

    private fun multiply(a: FloatArray, b: FloatArray) = FloatArray(9) { n ->
        val i = n / 3
        val j = n % 3
        (0..2).sumOf { k -> a[i * 3 + k].toDouble() * b[k * 3 + j] }.toFloat()
    }

    private companion object {
        const val SENSOR_HZ = 50
        const val SENSOR_STEP_MS = 20L
    }
}
