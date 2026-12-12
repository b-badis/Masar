package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La carte ne pivote pas à l'arrêt (itinéraire inventé : 200 m vers l'est, puis 200 m vers le nord). */
class StopHeadingTest {
    private val m = 1 / 111_320.0
    private val points = (0..20).map { GeoPoint(0.0, it * 10 * m) } + (1..20).map { GeoPoint(it * 10 * m, 200 * m) }
    private val route = Route(
        geometry = RouteGeometry(points),
        maneuvers = listOf(
            Maneuver(ManeuverType.DEPART, "", null, null, null, 0.0, 20.0, 0, null),
            Maneuver(ManeuverType.LEFT, "", null, null, null, 0.0, 20.0, 20, null),
            Maneuver(ManeuverType.DESTINATION, "", null, null, null, 0.0, 0.0, points.lastIndex, null),
        ),
        distanceMeters = 400.0,
        durationSeconds = 40.0,
        hasTolls = false,
        hasHighways = false,
        hasFerries = false,
        encodedShape = Polyline.encode(points),
    )

    @Test
    fun `stopped 10 m before a corner, the heading stays put despite GPS noise`() {
        val tracker = RouteProgressTracker(route)
        // Arrivée au feu en roulant vers l'est.
        tracker.update(NavigationFix(GeoPoint(0.0, 170 * m), 4f, 6f, 90f))
        val random = Random(3)
        val shown = (1..60).map {
            val noisy = GeoPoint(random.nextDouble(-3.0, 3.0) * m, (190 + random.nextDouble(-4.0, 4.0)) * m)
            // Le GPS à l'arrêt donne des caps au hasard.
            tracker.update(
                NavigationFix(noisy, 4f, random.nextDouble(0.0, 0.6).toFloat(), random.nextInt(360).toFloat()),
            )
                .bearingDegrees
        }
        assertTrue("caps affichés : ${shown.toSet()}", shown.toSet().size == 1)
    }

    @Test
    fun `the heading follows the road again once moving`() {
        val tracker = RouteProgressTracker(route)
        tracker.update(NavigationFix(GeoPoint(0.0, 190 * m), 4f, 0.2f, null))
        val turned = tracker.update(NavigationFix(GeoPoint(30 * m, 200 * m), 4f, 5f, 0f)).bearingDegrees!!
        assertEquals(0.0, turned.toDouble(), 2.0)
    }
}
