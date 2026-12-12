package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.routing.Route
import com.masar.data.routing.SpeedLimitSpan
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DangerZonesTest {

    // ~22 km vers l'est : 0–100 en ville (50), 100–200 sur autoroute (130).
    private val points = (0..200).map { GeoPoint(0.0, it * 0.001) }
    private val route = Route(
        geometry = RouteGeometry(points),
        maneuvers = emptyList(),
        distanceMeters = 22_000.0,
        durationSeconds = 1000.0,
        hasTolls = false,
        hasHighways = true,
        hasFerries = false,
        encodedShape = Polyline.encode(points),
        speedLimits = listOf(SpeedLimitSpan(0, 100, 50), SpeedLimitSpan(100, 200, 130)),
    )

    @Test
    fun `zone length follows the road type`() {
        assertEquals(300.0, DangerZones.zoneLength(50), 0.0)
        assertEquals(2_000.0, DangerZones.zoneLength(80), 0.0)
        assertEquals(4_000.0, DangerZones.zoneLength(130), 0.0)
        assertEquals(2_000.0, DangerZones.zoneLength(null), 0.0)
    }

    @Test
    fun `camera is inside its zone but never at a fixed position`() {
        val camera = GeoPoint(0.0, 0.150) // ~16,7 km, sur autoroute
        val cameraAlong = route.geometry.project(camera).distanceAlongMeters
        val starts = (1..20).map { seed ->
            val zone = DangerZones.build(route, listOf(camera), Random(seed)).single()
            assertEquals(4_000.0, zone.lengthMeters, 1.0)
            assertTrue(cameraAlong in zone)
            zone.startMeters
        }
        // La position du radar dans la zone varie : on ne peut pas en déduire son emplacement.
        assertTrue(starts.distinct().size > 1)
    }

    @Test
    fun `cameras off the route are ignored and overlapping zones merged`() {
        val zones = DangerZones.build(
            route,
            listOf(GeoPoint(0.0, 0.150), GeoPoint(0.0, 0.152), GeoPoint(0.01, 0.05)),
            Random(1),
        )
        assertEquals(1, zones.size)
    }

    @Test
    fun `vigilance shows before, inside, then nothing`() {
        val zones = listOf(DangerZone(5_000.0, 7_000.0, 90))
        assertEquals(null, DangerZones.status(zones, 3_000.0))
        val before = checkNotNull(DangerZones.status(zones, 4_400.0))
        assertEquals(600.0, before.aheadMeters, 0.1)
        assertEquals(2_000.0, before.remainingMeters, 0.1)
        assertEquals(false, before.inside)
        val inside = checkNotNull(DangerZones.status(zones, 6_500.0))
        assertEquals(true, inside.inside)
        assertEquals(500.0, inside.remainingMeters, 0.1)
        assertEquals(0.75f, inside.done, 0.01f)
        assertEquals(90, inside.limitKmh)
        assertEquals(null, DangerZones.status(zones, 7_100.0))
    }
}
