package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.external.ExternalDestination
import com.masar.data.external.ExternalDestinationParser
import com.masar.data.external.PointShare
import com.masar.data.routing.Lane
import com.masar.data.routing.LaneDirection
import com.masar.data.routing.LaneSpan
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vue d'échangeur et partage d'un point, sur des itinéraires inventés. */
class JunctionPlanTest {

    private val m = 1 / 111_320.0

    /** Voie rapide vers le nord, puis bretelle qui part à 30° du côté [right] après 1 km. */
    private fun exitRoute(type: ManeuverType, right: Boolean, exitNumber: String? = "12", lanes: Int? = 3): Route {
        val straight = (0..10).map { GeoPoint(it * 100 * m, 0.0) }
        val side = if (right) 1 else -1
        val branch = (1..5).map { GeoPoint((1000 + it * 87) * m, side * it * 50 * m) }
        val points = straight + branch
        val base = TestRoutes.route
        return base.copy(
            geometry = RouteGeometry(points),
            maneuvers = listOf(
                base.maneuvers[0].copy(beginShapeIndex = 0),
                base.maneuvers[1].copy(
                    type = type,
                    beginShapeIndex = 10,
                    exitNumber = exitNumber,
                    exitToward = listOfNotNull(exitNumber?.let { "Lyon" }),
                ),
                base.maneuvers[2].copy(beginShapeIndex = points.lastIndex),
            ),
            lanes = lanes?.let { listOf(LaneSpan(0, 10, it)) }.orEmpty(),
            encodedShape = Polyline.encode(points),
        )
    }

    @Test
    fun `motorway exit on the right gives a junction view`() {
        val plan = JunctionPlan.of(exitRoute(ManeuverType.EXIT_RIGHT, right = true), 1)!!
        assertTrue(plan.exitOnRight)
        assertEquals(3, plan.mainLanes)
        assertEquals("12", plan.exitNumber)
        assertTrue("angle ${plan.branchDegrees}", plan.branchDegrees in 20.0..40.0)
    }

    @Test
    fun `fork to the left with lane advice highlights the right lanes`() {
        val lanes = listOf(
            Lane(setOf(LaneDirection.SLIGHT_LEFT), valid = true),
            Lane(setOf(LaneDirection.STRAIGHT), valid = false),
        )
        val route = exitRoute(ManeuverType.SLIGHT_LEFT, right = false, exitNumber = null, lanes = null)
            .copy(laneGuidance = mapOf(1 to lanes))
        val plan = JunctionPlan.of(route, 1)!!
        assertFalse(plan.exitOnRight)
        assertEquals(2, plan.mainLanes)
        assertEquals(setOf(0), plan.recommendedLanes)
    }

    @Test
    fun `ordinary town turns get no junction view`() {
        assertNull(JunctionPlan.of(exitRoute(ManeuverType.RIGHT, right = true), 1))
        // Petite route sans panneau ni voies multiples.
        assertNull(JunctionPlan.of(exitRoute(ManeuverType.SLIGHT_RIGHT, right = true, exitNumber = null, lanes = 1), 1))
    }

    @Test
    fun `signed turn is positive to the right`() {
        assertEquals(30.0, JunctionPlan.signedTurn(350.0, 20.0), 0.001)
        assertEquals(-45.0, JunctionPlan.signedTurn(10.0, 325.0), 0.001)
    }

    @Test
    fun `shared point opens back in masar at the same place`() {
        val point = GeoPoint(36.806_495, 10.181_532)
        val text = PointShare.text("Médina", "Rue Jamaa Ezzitouna, Tunis", point)
        assertEquals("Médina\nRue Jamaa Ezzitouna, Tunis\nhttps://maps.google.com/?q=36.806495,10.181532", text)
        val back = ExternalDestinationParser.fromSharedText(text) as ExternalDestination.Coordinates
        assertEquals(point.latitude, back.point.latitude, 1e-6)
        assertEquals(point.longitude, back.point.longitude, 1e-6)
    }

    @Test
    fun `share skips a missing or repeated address`() {
        val point = GeoPoint(48.85, 2.35)
        assertEquals("https://maps.google.com/?q=48.850000,2.350000", PointShare.text(null, " ", point))
        assertEquals("Gare\nhttps://maps.google.com/?q=48.850000,2.350000", PointShare.text("Gare", "Gare", point))
    }
}
