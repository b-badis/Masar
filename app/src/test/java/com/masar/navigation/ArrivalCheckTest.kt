package com.masar.navigation

import com.masar.core.geo.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arrivée détectée même quand on se gare à côté du tracé ou un peu après (lieux inventés, sur l'équateur). */
class ArrivalCheckTest {
    private val m = 1 / 111_320.0

    /** Destination : un immeuble à 80 m au nord de la fin du tracé (le tracé s'arrête sur la route). */
    private val destination = GeoPoint(80 * m, 3_000 * m)

    private fun progress(remaining: Double, offRoute: Boolean = false) = RouteProgress(
        position = GeoPoint(0.0, (3_000 - remaining) * m),
        bearingDegrees = 90f,
        shapeIndex = 0,
        nextManeuverIndex = 1,
        distanceToNextManeuverMeters = remaining,
        remainingDistanceMeters = remaining,
        remainingSeconds = remaining / 10,
        speedKmh = 0,
        isOffRoute = offRoute,
        hasArrived = false,
        distanceAlongMeters = 3_000 - remaining,
    )

    @Suppress("LongParameterList")
    private fun ArrivalCheck.at(
        north: Double,
        east: Double,
        remaining: Double,
        offRoute: Boolean = false,
        speed: Float = 0f,
        nowMs: Long = 0,
        accuracy: Float = 5f,
        finalLeg: Boolean = true,
    ) = update(
        progress(remaining, offRoute),
        GeoPoint(north * m, east * m),
        accuracy,
        speed,
        destination,
        finalLeg,
        nowMs,
    )

    @Test
    fun `parked in the courtyard of the destination, off the route`() {
        val check = ArrivalCheck()
        // Je quitte la route au bout du tracé et j'entre dans la cour : hors tracé, mais arrivé.
        assertTrue(check.at(north = 60.0, east = 3_000.0, remaining = 0.0, offRoute = true, speed = 3f))
    }

    @Test
    fun `reaching the destination itself is an arrival`() {
        assertTrue(ArrivalCheck().at(north = 70.0, east = 2_990.0, remaining = 0.0, speed = 2f))
    }

    @Test
    fun `stopped near the end for 20 s is an arrival, not before`() {
        val check = ArrivalCheck()
        // Garé dans la rue 50 m avant la fin du tracé.
        assertFalse(check.at(0.0, 2_950.0, remaining = 50.0, nowMs = 0))
        assertFalse(check.at(0.0, 2_950.0, remaining = 50.0, nowMs = 15_000))
        assertTrue(check.at(0.0, 2_950.0, remaining = 50.0, nowMs = 21_000))
    }

    @Test
    fun `a red light before the destination is not an arrival`() {
        val check = ArrivalCheck()
        assertFalse(check.at(0.0, 2_700.0, remaining = 300.0, nowMs = 0))
        assertFalse(check.at(0.0, 2_700.0, remaining = 300.0, nowMs = 60_000))
        // Je repars : le compteur d'arrêt repart de zéro.
        assertFalse(check.at(0.0, 2_960.0, remaining = 40.0, speed = 8f, nowMs = 61_000))
        assertFalse(check.at(0.0, 2_960.0, remaining = 40.0, nowMs = 62_000))
    }

    @Test
    fun `leaving the route far from the end is a reroute, not an arrival`() {
        val check = ArrivalCheck()
        assertFalse(check.at(north = 60.0, east = 2_000.0, remaining = 1_000.0, offRoute = true, speed = 10f))
        assertFalse(check.nearDestination(progress(1_000.0, true), GeoPoint(60 * m, 2_000 * m), destination))
        assertTrue(check.nearDestination(progress(0.0, true), GeoPoint(60 * m, 3_000 * m), destination))
    }

    @Test
    fun `intermediate stops and poor accuracy keep the usual rule`() {
        assertFalse(ArrivalCheck().at(70.0, 2_990.0, remaining = 0.0, finalLeg = false))
        assertFalse(ArrivalCheck().at(70.0, 2_990.0, remaining = 0.0, accuracy = 120f))
        // Fin du tracé atteinte : arrivé comme avant, même sur une étape.
        val atEnd = progress(10.0).copy(hasArrived = true)
        assertTrue(ArrivalCheck().update(atEnd, GeoPoint(0.0, 2_990 * m), 5f, 3f, destination, false, 0))
    }
}
