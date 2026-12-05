package com.masar.navigation

import com.masar.core.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faux GPS des outils de test, rejoué à travers le filtre et le suivi, comme dans l'appli. */
class TripSimulatorTest {

    private class Run(val fixes: List<SimulatedFix>, val rerouteAt: Int?, val progresses: List<RouteProgress>)

    /** Itinéraire inventé en L : 600 m vers l'est, puis à droite (vers le sud) sur 600 m. */
    private val lRoute = run {
        val m = 1 / 111_320.0
        val points = (0..6).map { GeoPoint(0.0, it * 100 * m) } + (1..6).map { GeoPoint(-it * 100 * m, 600 * m) }
        TestRoutes.route.copy(
            geometry = com.masar.core.geo.RouteGeometry(points),
            maneuvers = listOf(
                TestRoutes.route.maneuvers[0].copy(beginShapeIndex = 0, durationSeconds = 50.0),
                TestRoutes.route.maneuvers[1].copy(beginShapeIndex = 6, durationSeconds = 50.0),
                TestRoutes.route.maneuvers[2].copy(beginShapeIndex = 12),
            ),
            distanceMeters = 1_200.0,
            durationSeconds = 100.0,
            encodedShape = com.masar.core.geo.Polyline.encode(points),
        )
    }

    private fun run(scenario: SimulationScenario, maxSteps: Int = 400): Run {
        val simulator = TripSimulator(scenario)
        val tracker = RouteProgressTracker(lRoute)
        val filter = PositionFilter()
        val fixes = mutableListOf<SimulatedFix>()
        val progresses = mutableListOf<RouteProgress>()
        var rerouteAt: Int? = null
        var step = 0
        while (!simulator.finished && step < maxSteps) {
            val fix = simulator.step(lRoute, 1.0)
            fixes += fix
            step++
            if (!fix.signal) continue
            val raw = NavigationFix(
                fix.position,
                fix.accuracyMeters,
                fix.speedMps.toFloat(),
                fix.bearingDegrees.toFloat(),
                speedAccuracyMps = 0.3f,
                bearingAccuracyDegrees = 3f,
            )
            val f = filter.update(raw, step * 1_000L)
            val progress = tracker.update(
                raw.copy(
                    position = f.position,
                    speedMetersPerSecond = f.speedMps?.toFloat(),
                    bearingDegrees = f.bearingDegrees,
                ),
            )
            progresses += progress
            if (tracker.needsReroute && rerouteAt == null) rerouteAt = step
        }
        return Run(fixes, rerouteAt, progresses)
    }

    @Test
    fun `normal trip follows the route to the end without reroute`() {
        val result = run(SimulationScenario.NORMAL)
        assertNull(result.rerouteAt)
        assertTrue(result.fixes.all { it.signal })
        assertTrue(result.progresses.last().hasArrived)
        // Aucune position à plus de 15 m du tracé (bruit réaliste, pas de saut).
        assertTrue(result.fixes.all { lRoute.geometry.project(it.position).offRouteMeters < 15 })
    }

    @Test
    fun `tunnel scenario cuts the signal for a while`() {
        val result = run(SimulationScenario.TUNNEL)
        val lost = result.fixes.count { !it.signal }
        assertTrue("$lost s sans signal", lost in 20..90)
        assertNull(result.rerouteAt)
    }

    @Test
    fun `missed exit goes straight on and triggers a reroute`() {
        val result = run(SimulationScenario.MISSED_EXIT, maxSteps = 80)
        assertNotNull("pas de recalcul", result.rerouteAt)
    }

    @Test
    fun `traffic jam slows down to walking pace`() {
        val result = run(SimulationScenario.TRAFFIC_JAM)
        assertTrue(result.fixes.any { it.speedMps < 3.0 })
        assertNull(result.rerouteAt)
    }

    @Test
    fun `same seed gives the same trip`() {
        val a = run(SimulationScenario.NORMAL).fixes.map { it.position }
        val b = run(SimulationScenario.NORMAL).fixes.map { it.position }
        assertEquals(a, b)
    }

    @Test
    fun `trip quality counts losses, reroutes and sensors`() {
        val quality = TripQuality()
        quality.start(0, battery = 80)
        val fix = TestRoutes.fix(0.0, 0.001, accuracy = 4f)
        quality.onFix(1_000, fix, gyro = true, carSpeed = false)
        quality.onFix(2_000, fix.copy(position = GeoPoint(0.0, 0.002)), gyro = true, carSpeed = true)
        quality.onFix(12_000, fix.copy(position = GeoPoint(0.0, 0.003)), gyro = false, carSpeed = true)
        quality.onReroute()
        quality.onEstimated()
        val report = quality.report(
            1_800_000,
            0,
            battery = 74,
            charging = false,
            jankPercent = 2.5f,
            simulated = false,
        )!!
        assertEquals(1, report.signalLosses)
        assertEquals(10, report.longestLossSeconds)
        assertEquals(1, report.reroutes)
        assertEquals(66, report.gyroPercent)
        assertEquals(66, report.carSpeedPercent)
        assertEquals(222, report.distanceMeters, 2)
        assertEquals(12f, report.batteryPerHour!!, 0.1f)
        assertFalse(report.simulated)
    }

    @Test
    fun `short trips and charging give no battery figure`() {
        val quality = TripQuality()
        quality.start(0, battery = 50)
        quality.onFix(1_000, TestRoutes.fix(0.0, 0.0), gyro = false, carSpeed = false)
        assertNull(quality.report(30_000, 0, 49, charging = false, jankPercent = null, simulated = false))
        val charging = quality.report(600_000, 0, 55, charging = true, jankPercent = null, simulated = true)!!
        assertNull(charging.batteryPerHour)
        assertTrue(charging.simulated)
    }

    private fun assertEquals(expected: Int, actual: Int, delta: Int) =
        assertTrue("$actual au lieu de $expected", kotlin.math.abs(expected - actual) <= delta)
}
