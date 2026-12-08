package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recalculs à répétition quand le conducteur suit son propre chemin (itinéraires inventés). */
class RerouteCalmTest {

    @Test
    fun `rerouting is spoken once every 2 minutes`() {
        val calm = RerouteCalm()
        assertTrue(calm.shouldSpeak(0))
        assertFalse(calm.shouldSpeak(7_000))
        assertFalse(calm.shouldSpeak(87_000))
        assertTrue(calm.shouldSpeak(121_000))
        calm.reset()
        assertTrue(calm.shouldSpeak(122_000))
    }

    @Test
    fun `a reroute soon after another one means the driver has a plan`() {
        val calm = RerouteCalm()
        assertFalse(calm.onReroute(0))
        assertTrue(calm.onReroute(7_000))
        assertTrue(calm.onReroute(36_000))
        // Plus de 2 minutes sans recalcul : de nouveau un recalcul « normal ».
        assertFalse(calm.onReroute(300_000))
    }

    /** Ligne droite vers l'est (un point tous les 111 m), premier virage au point [turnAt]. */
    private fun route(duration: Double, turnAt: Int, type: ManeuverType = ManeuverType.LEFT): Route {
        val points = (0..9).map { GeoPoint(0.0, it * 0.001) }
        fun m(type: ManeuverType, index: Int) = Maneuver(type, type.name, null, null, null, 0.0, 0.0, index, null)
        val maneuvers = listOf(m(ManeuverType.DEPART, 0), m(type, turnAt), m(ManeuverType.DESTINATION, 9))
        return Route(RouteGeometry(points), maneuvers, 1_000.0, duration, false, false, false, Polyline.encode(points))
    }

    @Test
    fun `after close reroutes, a route that keeps going is preferred`() {
        val turnNow = route(300.0, turnAt = 1)
        val keepGoing = route(420.0, turnAt = 4)
        assertSame(turnNow, RerouteChoice.pick(listOf(turnNow, keepGoing)))
        assertSame(keepGoing, RerouteChoice.pick(listOf(turnNow, keepGoing), preferAhead = true))
        // Une légère courbe n'est pas un virage à redemander.
        val slight = route(310.0, turnAt = 1, type = ManeuverType.SLIGHT_RIGHT)
        assertSame(slight, RerouteChoice.pick(listOf(slight, keepGoing), preferAhead = true))
        // Continuer coûterait trop cher : on garde le plus rapide.
        val farWay = route(600.0, turnAt = 4)
        assertSame(turnNow, RerouteChoice.pick(listOf(turnNow, farWay), preferAhead = true))
    }

    @Test
    fun `a turn under the wheels right after a reroute is not announced`() {
        val tight = route(300.0, turnAt = 1).let { r ->
            // Virage à 30 m du nouveau départ.
            val points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.00027)) + r.geometry.points.drop(2)
            r.copy(geometry = RouteGeometry(points), encodedShape = Polyline.encode(points))
        }
        assertEquals(listOf(1), RerouteChoice.maneuversWithin(tight, RerouteChoice.TOO_CLOSE_M))
        assertTrue(RerouteChoice.maneuversWithin(route(300.0, turnAt = 4), RerouteChoice.TOO_CLOSE_M).isEmpty())

        fun progress(distance: Double) = RouteProgress(
            GeoPoint(0.0, 0.0), null, 0, 1, distance, 900.0, 90.0, 20, isOffRoute = false, hasArrived = false,
        )
        val muted = AnnouncementPlanner(tight.maneuvers, FrenchPhrases).apply { mute(listOf(1)) }
        assertNull(muted.next(progress(25.0)))
        assertNull(muted.next(progress(5.0)))
        assertNotNull(AnnouncementPlanner(tight.maneuvers, FrenchPhrases).next(progress(25.0)))
    }
}
