package com.morched.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteGeometryTest {

    // Ligne droite vers l'est d'environ 2 x 111 m le long de l'équateur.
    private val geometry = RouteGeometry(listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.001), GeoPoint(0.0, 0.002)))

    @Test
    fun `cumulative length is the sum of segments`() {
        assertEquals(222.6, geometry.lengthMeters, 1.0)
    }

    @Test
    fun `position on the line projects with zero offset`() {
        val projection = geometry.project(GeoPoint(0.0, 0.0015))
        assertEquals(1, projection.segmentIndex)
        assertEquals(0.0, projection.offRouteMeters, 0.5)
        assertEquals(167.0, projection.distanceAlongMeters, 1.0)
    }

    @Test
    fun `position beside the line reports the lateral distance`() {
        val projection = geometry.project(GeoPoint(0.0005, 0.0005))
        assertEquals(55.0, projection.offRouteMeters, 2.0)
        assertEquals(55.0, projection.distanceAlongMeters, 2.0)
    }

    @Test
    fun `bearing east is 90 degrees`() {
        assertTrue(GeoMath.bearingDegrees(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)) in 89.9..90.1)
    }
}

class RouteGeometrySamplingTest {

    private val geometry = RouteGeometry(listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.001), GeoPoint(0.0, 0.002)))

    @Test
    fun `point at a distance is interpolated`() {
        assertEquals(0.0015, geometry.pointAt(geometry.lengthMeters * 0.75).longitude, 1e-6)
        assertEquals(0.002, geometry.pointAt(10_000.0).longitude, 1e-9)
        assertEquals(0.0, geometry.pointAt(-5.0).longitude, 1e-9)
    }

    @Test
    fun `sampling covers the requested span`() {
        val samples = geometry.sample(0.0, geometry.lengthMeters, 50.0)
        assertEquals(6, samples.size)
        assertEquals(0.002, samples.last().longitude, 1e-9)
    }
}
