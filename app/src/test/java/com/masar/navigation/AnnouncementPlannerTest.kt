package com.masar.navigation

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
        assertEquals("Dans 900 mètres, tournez à droite sur la rue Test.", planner.next(progress(930.0, 110)))
        assertNull(planner.next(progress(800.0, 110)))
        assertEquals("Tournez à droite.", planner.next(progress(380.0, 110)))
    }

    @Test
    fun `highway distances are announced in kilometers`() {
        assertEquals("Dans 1,5 kilomètre, tournez à droite sur la rue Test.", planner.next(progress(1500.0, 110)))
        assertEquals("Dans 1 kilomètre, tournez à droite sur la rue Test.", planner.next(progress(1_020.0, 110)))
    }

    @Test
    fun `distances account for the second the voice takes to start`() {
        // À 70 km/h, on parcourt 19 m avant que la voix ne parle : l’annonce « 300 m » part dès 319 m.
        val fast = AnnouncementPlanner(TestRoutes.route.maneuvers, FrenchPhrases)
        assertEquals("Dans 300 mètres, tournez à droite sur la rue Test.", fast.next(progress(315.0, 70)))
    }

    @Test
    fun `no announcement while off route`() {
        assertNull(planner.next(progress(100.0, 30).copy(isOffRoute = true)))
    }

    @Test
    fun `changing speed near the maneuver never repeats the last announcement`() {
        // Bug corrigé : la dernière annonce dépend de la vitesse (6 s), sa distance change à chaque position.
        assertEquals("Tournez à droite.", planner.next(progress(70.0, 42)))
        listOf(45 to 65.0, 48 to 60.0, 40 to 55.0, 44 to 50.0, 30 to 40.0, 52 to 30.0).forEach { (speed, d) ->
            assertNull("répété à $d m, $speed km/h", planner.next(progress(d, speed)))
        }
    }

    @Test
    fun `speed category change does not repeat the early announcement`() {
        assertEquals("Dans 300 mètres, tournez à droite sur la rue Test.", planner.next(progress(295.0, 55)))
        // On ralentit sous 50 km/h : la table « ville » commence aussi à 300 m, déjà dite.
        assertNull(planner.next(progress(250.0, 40)))
    }

    @Test
    fun `important only mode keeps just the last two announcements`() {
        val quiet = AnnouncementPlanner(TestRoutes.route.maneuvers, FrenchPhrases, importantOnly = { true })
        assertNull("pas d'annonce à 2 km", quiet.next(progress(1_900.0, 110)))
        assertEquals("Dans 950 mètres, tournez à droite sur la rue Test.", quiet.next(progress(980.0, 110)))
        assertEquals("Tournez à droite.", quiet.next(progress(380.0, 110)))
        assertNull(quiet.next(progress(200.0, 110)))
    }
}
