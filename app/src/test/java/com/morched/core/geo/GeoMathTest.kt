package com.morched.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeoMathTest {

    private val paris = GeoPoint(latitude = 48.8566, longitude = 2.3522)
    private val tunis = GeoPoint(latitude = 36.8065, longitude = 10.1815)

    @Test
    fun `distance from a point to itself is zero`() {
        assertEquals(0.0, GeoMath.distanceMeters(paris, paris), 0.001)
    }

    @Test
    fun `distance Paris - Tunis is about 1480 km`() {
        assertEquals(1_480_000.0, GeoMath.distanceMeters(paris, tunis), 10_000.0)
    }

    @Test
    fun `distance is symmetric`() {
        assertEquals(GeoMath.distanceMeters(paris, tunis), GeoMath.distanceMeters(tunis, paris), 0.001)
    }

    @Test
    fun `invalid coordinates are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { GeoPoint(latitude = 91.0, longitude = 0.0) }
        assertThrows(IllegalArgumentException::class.java) { GeoPoint(latitude = 0.0, longitude = 181.0) }
    }
}
