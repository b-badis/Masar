package com.masar.navigation

import com.masar.data.routing.Lane
import com.masar.data.routing.LaneDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaneAdvisorTest {

    private fun lanes(vararg valid: Boolean) = valid.map { Lane(setOf(LaneDirection.STRAIGHT), it) }

    @Test
    fun `rightmost lanes`() =
        assertEquals(LaneAdvice(LaneSide.RIGHT, 2), LaneAdvisor.advise(lanes(false, false, true, true)))

    @Test
    fun `leftmost lane`() = assertEquals(LaneAdvice(LaneSide.LEFT, 1), LaneAdvisor.advise(lanes(true, false, false)))

    @Test
    fun `middle lane`() = assertEquals(LaneAdvice(LaneSide.MIDDLE, 1), LaneAdvisor.advise(lanes(false, true, false)))

    @Test
    fun `nothing to say when all lanes are fine, none are, or they are not contiguous`() {
        assertNull(LaneAdvisor.advise(lanes(true, true)))
        assertNull(LaneAdvisor.advise(lanes(false, false)))
        assertNull(LaneAdvisor.advise(lanes(true, false, true)))
        assertNull(LaneAdvisor.advise(lanes(true)))
        assertNull(LaneAdvisor.advise(null))
    }

    @Test
    fun `french and english phrases`() {
        assertEquals("Prenez les 2 voies de droite.", FrenchPhrases.lanes(LaneAdvice(LaneSide.RIGHT, 2)))
        assertEquals("Prenez la voie de gauche.", FrenchPhrases.lanes(LaneAdvice(LaneSide.LEFT, 1)))
        assertEquals("Use the middle lane.", EnglishPhrases.lanes(LaneAdvice(LaneSide.MIDDLE, 1)))
    }

    @Test
    fun `zone wording`() {
        assertEquals("Zone de vigilance sur 2 kilomètres.", FrenchPhrases.dangerZone(2_000.0))
        assertEquals("Zone de vigilance sur 300 mètres, limitée à 50.", FrenchPhrases.dangerZone(300.0, 50))
        assertEquals("Fin de la zone de vigilance.", FrenchPhrases.dangerZoneEnd())
        assertEquals("Caution zone for 2 kilometers, limit 90.", EnglishPhrases.dangerZone(2_000.0, 90))
    }

    @Test
    fun `lane advice is added to early announcements only`() {
        val route = TestRoutes.route
        val laneMap = mapOf(1 to lanes(false, true, true))
        val planner = AnnouncementPlanner(route.maneuvers, FrenchPhrases, lanesFor = { laneMap[it] })
        fun progress(distance: Double) = RouteProgress(
            position = TestRoutes.points[0], bearingDegrees = null, shapeIndex = 0, nextManeuverIndex = 1,
            distanceToNextManeuverMeters = distance, remainingDistanceMeters = 1000.0, remainingSeconds = 100.0,
            speedKmh = 30, isOffRoute = false, hasArrived = false,
        )
        assertEquals(
            "Dans 300 mètres, tournez à droite sur la rue Test. Prenez les 2 voies de droite.",
            planner.next(progress(290.0)),
        )
        assertEquals("Tournez à droite.", planner.next(progress(40.0)))
    }
}
