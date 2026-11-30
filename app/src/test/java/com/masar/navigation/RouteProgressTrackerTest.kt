package com.masar.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProgressTrackerTest {

    @Test
    fun `progress at start targets the first turn`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val progress = tracker.update(TestRoutes.fix(0.0, 0.0))
        assertEquals(1, progress.nextManeuverIndex)
        assertEquals(556.0, progress.distanceToNextManeuverMeters, 2.0)
        assertEquals(1001.0, progress.remainingDistanceMeters, 2.0)
        assertEquals(90.0, progress.remainingSeconds, 1.0)
        assertFalse(progress.isOffRoute)
    }

    @Test
    fun `after the turn the destination becomes the next maneuver`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        tracker.update(TestRoutes.fix(0.0, 0.003))
        val progress = tracker.update(TestRoutes.fix(0.0, 0.007))
        assertEquals(2, progress.nextManeuverIndex)
        assertEquals(222.0, progress.distanceToNextManeuverMeters, 2.0)
    }

    @Test
    fun `remaining time decreases along the route`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val early = tracker.update(TestRoutes.fix(0.0, 0.001)).remainingSeconds
        val late = tracker.update(TestRoutes.fix(0.0, 0.004)).remainingSeconds
        assertTrue(late < early)
    }

    @Test
    fun `arrival is detected near the end`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        assertTrue(tracker.update(TestRoutes.fix(0.0, 0.0089)).hasArrived)
    }

    @Test
    fun `reroute is requested after three reliable fixes off route`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        repeat(2) { tracker.update(TestRoutes.fix(0.001, 0.002)) }
        assertFalse(tracker.needsReroute)
        val progress = tracker.update(TestRoutes.fix(0.001, 0.002))
        assertTrue(progress.isOffRoute)
        assertTrue(tracker.needsReroute)
    }

    @Test
    fun `inaccurate fixes do not trigger a reroute`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        repeat(5) { tracker.update(TestRoutes.fix(0.001, 0.002, accuracy = 120f)) }
        assertFalse(tracker.needsReroute)
    }

    @Test
    fun `coming back on route resets the off-route counter`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        repeat(2) { tracker.update(TestRoutes.fix(0.001, 0.002)) }
        tracker.update(TestRoutes.fix(0.0, 0.002))
        tracker.update(TestRoutes.fix(0.001, 0.002))
        assertFalse(tracker.needsReroute)
    }
}

class DeadReckoningTest {

    @Test
    fun `estimated position advances along the route at the last speed`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val start = tracker.update(TestRoutes.fix(0.0, 0.002))
        val estimated = tracker.estimate(start, elapsedSeconds = 10.0, speedMetersPerSecond = 15.0)
        assertEquals(start.distanceAlongMeters + 150.0, estimated.distanceAlongMeters, 0.5)
        assertTrue(estimated.isEstimated)
        assertTrue(estimated.remainingDistanceMeters < start.remainingDistanceMeters)
    }

    @Test
    fun `estimation never goes past the end of the route`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val start = tracker.update(TestRoutes.fix(0.0, 0.008))
        val estimated = tracker.estimate(start, elapsedSeconds = 600.0, speedMetersPerSecond = 30.0)
        assertEquals(TestRoutes.route.geometry.lengthMeters, estimated.distanceAlongMeters, 0.01)
        assertTrue(estimated.hasArrived)
    }

    @Test
    fun `small backward gps jitter does not move the position back`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val ahead = tracker.update(TestRoutes.fix(0.0, 0.003))
        // 5 m en arrière (bruit du GPS) : la position reste où elle était.
        val jitter = tracker.update(TestRoutes.fix(0.0, 0.00295))
        assertEquals(ahead.distanceAlongMeters, jitter.distanceAlongMeters, 0.01)
        // Un vrai recul (demi-tour, 100 m) est suivi.
        val back = tracker.update(TestRoutes.fix(0.0, 0.002))
        assertTrue(back.distanceAlongMeters < ahead.distanceAlongMeters - 50)
    }

    @Test
    fun `on route the arrow follows the road heading, not the noisy gps bearing`() {
        val tracker = RouteProgressTracker(TestRoutes.route)
        val progress = tracker.update(TestRoutes.fix(0.0, 0.001).copy(bearingDegrees = 30f))
        // Le tracé de test va plein est.
        assertEquals(90f, progress.bearingDegrees!!, 1f)
    }
}
