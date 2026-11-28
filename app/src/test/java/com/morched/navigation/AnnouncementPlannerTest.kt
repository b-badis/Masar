package com.morched.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnouncementPlannerTest {

    private fun progress(distance: Double, speedKmh: Int, index: Int = 1) = RouteProgress(
        position = TestRoutes.points[0],
        bearingDegrees = null,
        shapeIndex = 0,
        nextManeuverIndex = index,
        distanceToNextManeuverMeters = distance,
        remainingDistanceMeters = 1000.0,
        remainingSeconds = 100.0,
        speedKmh = speedKmh,
        isOffRoute = false,
        hasArrived = false,
    )

    private val planner = AnnouncementPlanner(TestRoutes.route.maneuvers, FrenchPhrases)

    @Test
    fun `departure announces the first instruction`() {
        assertEquals("Roulez vers l'est.", planner.departure())
    }

    @Test
    fun `city thresholds announce at 300 m then at the maneuver`() {
        assertNull(planner.next(progress(400.0, 30)))
        assertEquals("Dans 300 mètres, tournez à droite sur la rue Test.", planner.next(progress(290.0, 30)))
        assertNull(planner.next(progress(200.0, 30)))
        assertEquals("Tournez à droite.", planner.next(progress(45.0, 30)))
        assertNull(planner.next(progress(20.0, 30)))
    }

    @Test
    fun `only the closest crossed threshold is spoken`() {
        // Manœuvre découverte à 900 m sur autoroute : pas d'annonce « 2 km », directement celle de 1 km.
        assertEquals("Dans 900 mètres, tournez à droite sur la rue Test.", planner.next(progress(900.0, 110)))
        assertNull(planner.next(progress(800.0, 110)))
        assertEquals("Tournez à droite.", planner.next(progress(380.0, 110)))
    }

    @Test
    fun `highway distances are announced in kilometers`() {
        assertEquals("Dans 1,5 kilomètre, tournez à droite sur la rue Test.", planner.next(progress(1500.0, 110)))
        assertEquals("Dans 1 kilomètre, tournez à droite sur la rue Test.", planner.next(progress(990.0, 110)))
    }

    @Test
    fun `no announcement while off route`() {
        assertNull(planner.next(progress(100.0, 30).copy(isOffRoute = true)))
    }
}
